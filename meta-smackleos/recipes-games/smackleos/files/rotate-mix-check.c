// SPDX-License-Identifier: GPL-3.0-only
// Only the explicit --cycle diagnostic writes to hardware, using zeros.
#include <alsa/asoundlib.h>
#include <errno.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>
#include "eqdsp.h"

static int seed(void)
{
    eq_share share = { .magic = EQ_SHARE_MAGIC, .seq = 2 };
    FILE *f = fopen("eq", "wb");
    if (!f) return 1;
    int bad = fwrite(&share, sizeof share, 1, f) != 1;
    return fclose(f) || bad;
}

static int selected(const char *target)
{
    snd_config_t *entry;
    const char *name;
    if (snd_config_update() < 0 ||
        snd_config_search(snd_config, "pcm.default.slave.pcm", &entry) < 0 ||
        snd_config_get_string(entry, &name) < 0 || strcmp(name, target)) {
        fprintf(stderr, "rotate-mix: expected default slave %s\n", target);
        return 1;
    }
    return 0;
}

static int hw_params(void)
{
    FILE *f = fopen("/proc/asound/sprdphonesc2730/pcm3p/sub0/hw_params", "r");
    if (!f) return 1;
    char line[160];
    int mask = 0;
    while (fgets(line, sizeof line, f)) {
        if (!strcmp(line, "format: S16_LE\n")) mask |= 1;
        if (!strcmp(line, "channels: 2\n")) mask |= 2;
        if (!strncmp(line, "rate: 48000 ", strlen("rate: 48000 "))) mask |= 4;
        if (!strcmp(line, "period_size: 480\n")) mask |= 8;
        if (!strcmp(line, "buffer_size: 1920\n")) mask |= 16;
    }
    fclose(f);
    if (mask != 31) fprintf(stderr, "rotate-mix: FAST parameters differ (mask %d)\n", mask);
    return mask != 31;
}

/* Run with the launcher idle and no open dmix clients. Keep one PCM open
 * across drop/prepare, so a close cannot hide a spent DMA descriptor.
 */
static int cycle(snd_pcm_t *pcm)
{
    enum { PERIOD = 480, BUFFER = 4 * PERIOD };
    static const int16_t silence[BUFFER * 2];
    snd_pcm_hw_params_t *hw;
    snd_pcm_sw_params_t *sw;
    snd_pcm_uframes_t boundary;
    snd_pcm_sframes_t n;
    int r;
    snd_pcm_hw_params_alloca(&hw);
    snd_pcm_sw_params_alloca(&sw);
#define CHECK(op) do { if ((r = (op)) < 0) return r; } while (0)
    CHECK(snd_pcm_hw_params_any(pcm, hw));
    CHECK(snd_pcm_hw_params_set_access(pcm, hw, SND_PCM_ACCESS_RW_INTERLEAVED));
    CHECK(snd_pcm_hw_params_set_format(pcm, hw, SND_PCM_FORMAT_S16_LE));
    CHECK(snd_pcm_hw_params_set_channels(pcm, hw, 2));
    CHECK(snd_pcm_hw_params_set_rate(pcm, hw, 48000, 0));
    CHECK(snd_pcm_hw_params_set_period_size(pcm, hw, PERIOD, 0));
    CHECK(snd_pcm_hw_params_set_buffer_size(pcm, hw, BUFFER));
    CHECK(snd_pcm_hw_params(pcm, hw));
    if (!snd_pcm_hw_params_can_pause(hw) || hw_params()) return -EINVAL;
    CHECK(snd_pcm_sw_params_current(pcm, sw));
    CHECK(snd_pcm_sw_params_get_boundary(sw, &boundary));
    CHECK(snd_pcm_sw_params_set_start_threshold(pcm, sw, boundary));
    CHECK(snd_pcm_sw_params_set_avail_min(pcm, sw, PERIOD));
    CHECK(snd_pcm_sw_params(pcm, sw));
    for (int i = 0; i < 8; ++i) {
        CHECK(snd_pcm_prepare(pcm));
        n = snd_pcm_writei(pcm, silence, BUFFER);
        if (n != BUFFER) return n < 0 ? (int)n : -EIO;
        CHECK(snd_pcm_start(pcm));
        CHECK(snd_pcm_wait(pcm, 500));
        if (!r) return -ETIMEDOUT;
        CHECK(snd_pcm_pause(pcm, 1));
        n = snd_pcm_avail(pcm);
        if (n < PERIOD || n >= BUFFER) return n < 0 ? (int)n : -EIO;
        usleep(65000);
        if (snd_pcm_state(pcm) != SND_PCM_STATE_PAUSED || snd_pcm_avail(pcm) != n)
            return -EIO;
        CHECK(snd_pcm_pause(pcm, 0));
        if (snd_pcm_writei(pcm, silence, n) != n) return -EIO;
        CHECK(snd_pcm_wait(pcm, 500));
        if (!r) return -ETIMEDOUT;
        if (snd_pcm_avail(pcm) < PERIOD || snd_pcm_state(pcm) != SND_PCM_STATE_RUNNING)
            return -EIO;
        CHECK(snd_pcm_drop(pcm));
    }
#undef CHECK
    return 0;
}

static int check_cycles(void)
{
    snd_pcm_t *pcm;
    int r = snd_pcm_open(&pcm, "hw:sprdphonesc2730,3", SND_PCM_STREAM_PLAYBACK,
                         SND_PCM_NONBLOCK);
    if (r >= 0) {
        r = cycle(pcm);
        int closed = snd_pcm_close(pcm);
        if (!r) r = closed;
    }
    if (r < 0) fprintf(stderr, "rotate-mix: FAST cycle failed (%s)\n", snd_strerror(r));
    return r < 0;
}

int main(int argc, char **argv)
{
    if (argc != 2) return 2;
    if (!strcmp(argv[1], "--cycle")) return check_cycles();
    if (!strcmp(argv[1], "--seed")) return seed();
    if (!strcmp(argv[1], "--plain")) return selected("rotatevol");
    if (!strcmp(argv[1], "--port")) return selected("smackleos_eq");
    if (strcmp(argv[1], "--device")) return 2;
    if (selected("smackleos_eq")) return 1;
    snd_pcm_t *menu = NULL, *port = NULL;
    int r = snd_pcm_open(&menu, "plug:rotatevol", SND_PCM_STREAM_PLAYBACK, SND_PCM_NONBLOCK);
    if (r >= 0)
        r = snd_pcm_set_params(menu, SND_PCM_FORMAT_S16_LE, SND_PCM_ACCESS_RW_INTERLEAVED,
                               2, 48000, 1, 40000);
    if (r >= 0)
        r = snd_pcm_open(&port, "default", SND_PCM_STREAM_PLAYBACK, SND_PCM_NONBLOCK);
    if (r >= 0)
        r = snd_pcm_set_params(port, SND_PCM_FORMAT_S16_LE, SND_PCM_ACCESS_RW_INTERLEAVED,
                               1, 22050, 1, 40000);
    if (r < 0) fprintf(stderr, "rotate-mix: concurrent open failed (%s)\n", snd_strerror(r));
    int failed = r < 0 || hw_params();
    if (port) snd_pcm_close(port);
    if (menu) snd_pcm_close(menu);
    return failed;
}
