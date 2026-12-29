/* SPDX-License-Identifier: MIT */
/* G4. Exercise the installed module's negotiation without starting it.
 * Then exercise the worker with only a private ALSA null sink and
 * deterministic failures. No system asound.conf or host audio device. */
#include <alsa/asoundlib.h>
#include "rotate-dac.h"

#define CHECK(x) do { if (!(x)) { fprintf(stderr, "port check line %d: %s\n", __LINE__, #x); exit(1); } } while (0)
static const char *deny;
static int opens;
static unsigned long sent;
static int fake_open(snd_pcm_t **out, const char *name, snd_pcm_stream_t stream,
                     int mode, snd_config_t *root)
{
    ++opens;
    if (deny && !strcmp(deny, name)) return -ENODEV;
    return snd_pcm_open_lconf(out, "silent", stream, mode, root);
}

static snd_pcm_sframes_t short_write(snd_pcm_t *out, const void *buf, snd_pcm_uframes_t count)
{
    if (count > 97) count = 97;
    const uint16_t *samples = buf;
    for (unsigned long i = 0; i < count; ++i) {
        CHECK(samples[2*i] == (uint16_t)(sent + i));
        CHECK(samples[2*i+1] == (uint16_t)~(sent + i));
    }
    snd_pcm_sframes_t wrote = snd_pcm_writei(out, buf, count);
    if (wrote > 0) sent += wrote;
    return wrote;
}

#define snd_pcm_open_lconf fake_open
#define snd_pcm_writei short_write
#define rotate_dac_current(name) true
#define rotate_dac_find(buf) ((buf)[0] = 0)
#include "rotate-port-audio.c"
#undef rotate_dac_find
#undef rotate_dac_current
#undef snd_pcm_writei
#undef snd_pcm_open_lconf

static void routes(snd_config_t *root)
{
    const char first[] = "usb:0,2,317400905", second[] = "usb:0,2,317400906";
    struct player p = { .root = root };
    CHECK(headset_name("bt_A0_01_02_A3_04_F5"));
    CHECK(!headset_name("bt_A0_01_02_A3_04_F5:bad"));
    CHECK(!headset_name("bt_A0_01_02_A3_04_XX"));
    strcpy(p.headset, "plug:bt_A0_01_02_A3_04_F5");
    CHECK(!select_output(&p, 0, 0, "") && p.out && p.bluetooth && opens == 1);
    CHECK(!select_output(&p, 500, 0, first) && p.out && !p.bluetooth && opens == 2);
    CHECK(!select_output(&p, 1000, 0, second) && p.out && opens == 3);
    CHECK(select_output(&p, 1050, 1, second) && opens == 4);
    deny = p.headset;
    CHECK(!select_output(&p, 1100, 1, "") && p.out && !p.bluetooth && opens == 6);
    CHECK(!select_output(&p, 6099, 1, "") && opens == 6);
    CHECK(!select_output(&p, 6100, 1, "") && opens == 7 && p.out);
    deny = NULL;
    CHECK(!select_output(&p, 11100, 1, "") && p.bluetooth && opens == 8);
    output_failed(&p);
    CHECK(p.out && !p.bluetooth && p.retry && opens == 9);
    release_output(&p);
}

static void stream_test(snd_config_t *root, snd_pcm_access_t access)
{
    snd_pcm_t *pcm;
    CHECK(_snd_pcm_rotateport_open(&pcm, "check", root, NULL, SND_PCM_STREAM_CAPTURE, 0) < 0);
    CHECK(!_snd_pcm_rotateport_open(&pcm, "check", root, NULL, SND_PCM_STREAM_PLAYBACK, 0));
    CHECK(!snd_pcm_set_params(pcm, SND_PCM_FORMAT_S16_LE, access, 2, RATE, 0, 40000));
    CHECK(!snd_pcm_start(pcm));
    CHECK(!snd_pcm_pause(pcm, 1) && !snd_pcm_pause(pcm, 0));
    sent = 0;
    for (int k = 0; k < 64; ++k) {
        stereo buf[271];
        for (int i = 0; i < 271; ++i) {
            buf[i].l = k * 271 + i;
            buf[i].r = ~buf[i].l;
        }
        snd_pcm_sframes_t n = access == SND_PCM_ACCESS_RW_INTERLEAVED ?
            snd_pcm_writei(pcm, buf, 271) : snd_pcm_mmap_writei(pcm, buf, 271);
        CHECK(n == 271);
    }
    CHECK(!snd_pcm_drain(pcm));
    CHECK(sent == 64 * 271);
    CHECK(!snd_pcm_prepare(pcm));
    CHECK(!snd_pcm_drop(pcm));
    CHECK(!snd_pcm_close(pcm));
}

int main(int argc, char **argv)
{
    CHECK(argc == 2);
    CHECK(!unsetenv("ROTATE_PORT_HEADSET"));
    snd_config_t *root, *lib;
    CHECK(!snd_config_load_string(&root,
        "pcm_type.rotateport.lib \"unused\" \n"
        "pcm.silent { type null }\n"
        "pcm.rotateport { type rotateport }\n"
        "pcm.game { type plug slave.pcm \"rotateport\" }\n", 0));
    CHECK(!snd_config_search(root, "pcm_type.rotateport.lib", &lib));
    CHECK(!snd_config_set_string(lib, argv[1]));
    for (int channels = 1; channels <= 2; ++channels) {
        snd_pcm_t *pcm;
        CHECK(!snd_pcm_open_lconf(&pcm, "game", SND_PCM_STREAM_PLAYBACK, SND_PCM_NONBLOCK, root));
        CHECK(!snd_pcm_set_params(pcm, SND_PCM_FORMAT_S16_LE, SND_PCM_ACCESS_RW_INTERLEAVED,
                                  channels, channels == 1 ? 22050 : 44100, 1, 96000));
        CHECK(!snd_pcm_close(pcm));
    }
    routes(root);
    stream_test(root, SND_PCM_ACCESS_RW_INTERLEAVED);
    stream_test(root, SND_PCM_ACCESS_MMAP_INTERLEAVED);
    snd_config_delete(root);
    puts("PASS continuous port audio");
    return 0;
}
