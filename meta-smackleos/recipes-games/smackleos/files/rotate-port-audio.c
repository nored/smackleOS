/* SPDX-License-Identifier: MIT */
/* Keep an ALSA default client alive across output changes. Only the worker
 * owns the downstream PCM. Never call back into the client's PCM from it. */
#include <alsa/asoundlib.h>
#include <alsa/pcm_external.h>
#include <pthread.h>
#include <sys/eventfd.h>
#include <time.h>
#include "rotate-dac.h"

enum { RATE = 48000, BLOCK = 480, MAX_FRAMES = 32768 };
typedef snd_pcm_uframes_t frames;
typedef struct { int16_t l, r; } stereo;
_Static_assert(sizeof(stereo) == 4, "packed S16_LE stereo");

struct player {
    snd_pcm_ioplug_t io;
    snd_config_t *root;
    pthread_mutex_t lock;
    pthread_cond_t ready;
    pthread_t thread;
    bool started, quit, running, draining, signaled;
    stereo *ring;
    frames size, head, used, pos, boundary, minimum;
    /* Immutable after open, or private to the output thread. */
    char headset[ROTATE_DAC_NAME], selected[ROTATE_DAC_NAME];
    uint64_t scan, retry, wake;
    snd_pcm_t *out;
    bool bluetooth;
};

static const char speaker[] = "plug:rotatevol";

static bool headset_name(const char *s)
{
    if (!s || strlen(s) != 20 || strncmp(s, "bt_", 3)) return false;
    for (unsigned i = 3; i < 20; ++i)
        if (i % 3 == 2 ? s[i] != '_' : !strchr("0123456789ABCDEF", s[i])) return false;
    return true;
}

static uint64_t millis(void)
{
    struct timespec t;
    clock_gettime(CLOCK_BOOTTIME, &t);
    return (uint64_t)t.tv_sec * 1000 + t.tv_nsec / 1000000;
}

static uint64_t resume_stamp(void)
{
    struct stat st;
    return stat("/run/rotate-resume", &st) ? 0 :
           (uint64_t)st.st_ctim.tv_sec * 1000000000 + st.st_ctim.tv_nsec;
}

static void release_output(struct player *p)
{
    if (!p->out) return;
    snd_pcm_drop(p->out);
    snd_pcm_close(p->out);
    p->out = NULL;
}

static bool open_output(struct player *p, const char *name)
{
    snd_pcm_sw_params_t *sw;
    snd_pcm_sw_params_alloca(&sw);
    snd_pcm_t *out;
    if (!rotate_dac_current(name) ||
        snd_pcm_open_lconf(&out, name, SND_PCM_STREAM_PLAYBACK, SND_PCM_NONBLOCK, p->root) < 0)
        return false;
    if (snd_pcm_set_params(out, SND_PCM_FORMAT_S16_LE, SND_PCM_ACCESS_RW_INTERLEAVED,
                           2, RATE, 1, 40000) < 0 ||
        snd_pcm_sw_params_current(out, sw) < 0 ||
        snd_pcm_sw_params_set_start_threshold(out, sw, 1) < 0 ||
        snd_pcm_sw_params(out, sw) < 0 || !rotate_dac_current(name)) {
        snd_pcm_close(out);
        return false;
    }
    p->bluetooth = name == p->headset;
    p->out = out;
    return true;
}

/* Return true on wake, when the pre-suspend backlog is obsolete. */
static bool select_output(struct player *p, uint64_t now, uint64_t stamp, const char *usb)
{
    const char *want = *usb ? usb : *p->headset ? p->headset : speaker;
    bool woke = p->wake != stamp;
    p->wake = stamp;
    if (!woke && !strcmp(want, p->selected) && (!p->retry || now < p->retry))
        return false;
    /* Keep a working speaker mix during retries of an absent headset. */
    snd_pcm_t *fallback = NULL;
    if (!woke && p->retry && !strcmp(p->selected, want) && strcmp(want, speaker)) {
        fallback = p->out;
        p->out = NULL;
    }
    release_output(p);
    strcpy(p->selected, want);
    p->retry = 0;
    if (!open_output(p, want)) {
        p->retry = now + 5000;
        if (fallback) p->out = fallback;
        else if (strcmp(want, speaker)) open_output(p, speaker);
    } else if (fallback) {
        snd_pcm_drop(fallback);
        snd_pcm_close(fallback);
    }
    return woke;
}

static void output_failed(struct player *p)
{
    release_output(p);
    p->retry = millis() + 5000;
    p->scan = 0;
    if (strcmp(p->selected, speaker)) open_output(p, speaker);
}

/* Never fill the USB mix's entire 16384-frame buffer. Bound retries on a
 * device which remains present but has stopped advancing after suspend. */
static frames play(struct player *p, const stereo *block, frames n)
{
    for (int i = 0; p->out && i < 12; ++i) {
        snd_pcm_sframes_t delay = 0;
        if (!p->bluetooth && snd_pcm_delay(p->out, &delay) >= 0 && delay > 3 * BLOCK) {
            usleep(5000);
            continue;
        }
        snd_pcm_sframes_t wrote = snd_pcm_writei(p->out, block, n);
        if (wrote > 0) return (frames)wrote;
        if (wrote == -EINTR) continue;
        if (wrote == -EPIPE && snd_pcm_prepare(p->out) >= 0) continue;
        if (wrote == -EAGAIN && snd_pcm_wait(p->out, 10) >= 0) continue;
        break;
    }
    if (p->out) output_failed(p);
    /* Both outputs can disappear. Keep client timing until the next scan. */
    usleep(n * 1000000 / RATE);
    return n;
}

/* Level-triggered readiness for snd_pcm_wait and SDL's nonblocking path.
 * All ring and readiness changes are serialized by lock. */
static void notify_space(struct player *p)
{
    bool ready = p->size && p->size - p->used >= p->minimum;
    if (ready == p->signaled) return;
    eventfd_t value;
    int r;
    do {
        r = ready ? eventfd_write(p->io.poll_fd, 1) : eventfd_read(p->io.poll_fd, &value);
    } while (r < 0 && errno == EINTR);
    if (!r) p->signaled = ready;
}

static void *pump(void *arg)
{
    struct player *p = arg;
    pthread_mutex_lock(&p->lock);
    while (!p->quit) {
        if (!p->running || (!p->used && !p->draining)) {
            pthread_cond_wait(&p->ready, &p->lock);
            continue;
        }
        frames n = p->used;
        if (n > BLOCK) n = BLOCK;
        if (n > p->size - p->head) n = p->size - p->head;
        const stereo *block = p->ring + p->head;
        pthread_mutex_unlock(&p->lock);
        if (!n) {
            if (p->out) {
                uint64_t end = millis() + 250;
                while (snd_pcm_drain(p->out) == -EAGAIN && millis() < end) usleep(5000);
                release_output(p);
            }
            pthread_mutex_lock(&p->lock);
            p->draining = p->running = false;
            pthread_cond_broadcast(&p->ready);
            continue;
        }
        bool stale = false;
        uint64_t now = millis();
        if (now >= p->scan) {
            char usb[ROTATE_DAC_NAME];
            rotate_dac_find(usb);
            stale = select_output(p, now, resume_stamp(), usb);
            p->scan = now + 500;
        }
        frames done = stale ? 0 : play(p, block, n);
        pthread_mutex_lock(&p->lock);
        if (stale) done = p->used;
        p->head = (p->head + done) % p->size;
        p->used -= done;
        p->pos = (p->pos + done) % p->boundary;
        notify_space(p);
    }
    pthread_mutex_unlock(&p->lock);
    release_output(p);
    return NULL;
}

static int start(snd_pcm_ioplug_t *io)
{
    struct player *p = io->private_data;
    pthread_mutex_lock(&p->lock);
    p->running = true;
    pthread_cond_signal(&p->ready);
    pthread_mutex_unlock(&p->lock);
    return 0;
}

static int stop(snd_pcm_ioplug_t *io)
{
    struct player *p = io->private_data;
    if (p->started) {
        pthread_mutex_lock(&p->lock);
        p->quit = true;
        pthread_cond_broadcast(&p->ready);
        pthread_mutex_unlock(&p->lock);
        pthread_join(p->thread, NULL);
        p->started = false;
    }
    return 0;
}

static int prepare(snd_pcm_ioplug_t *io)
{
    struct player *p = io->private_data;
    stop(io);
    if (!p->ring || !p->boundary) return -EINVAL;
    p->quit = p->running = p->draining = false;
    p->used = p->head = p->pos = p->scan = p->retry = 0;
    p->selected[0] = 0;
    p->wake = resume_stamp();
    notify_space(p);
    int err = pthread_create(&p->thread, NULL, pump, p);
    if (err) return -err;
    p->started = true;
    return 0;
}

static int drain(snd_pcm_ioplug_t *io)
{
    struct player *p = io->private_data;
    pthread_mutex_lock(&p->lock);
    if (!p->draining && (p->running || p->used)) {
        p->running = p->draining = true;
        pthread_cond_signal(&p->ready);
    }
    while (p->draining && !io->nonblock && !p->quit)
        pthread_cond_wait(&p->ready, &p->lock);
    int err = p->draining ? -EAGAIN : 0;
    pthread_mutex_unlock(&p->lock);
    return err;
}

static int pause_output(snd_pcm_ioplug_t *io, int enable)
{
    struct player *p = io->private_data;
    pthread_mutex_lock(&p->lock);
    p->running = !enable;
    pthread_cond_signal(&p->ready);
    pthread_mutex_unlock(&p->lock);
    return 0;
}

static int configure(snd_pcm_ioplug_t *io, snd_pcm_hw_params_t *params)
{
    (void)params;
    struct player *p = io->private_data;
    stop(io);
    if (!io->buffer_size || io->buffer_size > MAX_FRAMES) return -EINVAL;
    free(p->ring);
    p->size = io->buffer_size;
    p->ring = calloc(p->size, sizeof(stereo));
    return p->ring ? 0 : -ENOMEM;
}

static int thresholds(snd_pcm_ioplug_t *io, snd_pcm_sw_params_t *sw)
{
    struct player *p = io->private_data;
    frames boundary, minimum;
    if (snd_pcm_sw_params_get_boundary(sw, &boundary) < 0 || boundary < p->size ||
        snd_pcm_sw_params_get_avail_min(sw, &minimum) < 0) return -EINVAL;
    pthread_mutex_lock(&p->lock);
    p->boundary = boundary;
    p->minimum = minimum ? minimum : 1;
    notify_space(p);
    pthread_mutex_unlock(&p->lock);
    return 0;
}

static snd_pcm_sframes_t position(snd_pcm_ioplug_t *io)
{
    struct player *p = io->private_data;
    pthread_mutex_lock(&p->lock);
    frames pos = p->pos;
    pthread_mutex_unlock(&p->lock);
    return pos;
}

static snd_pcm_sframes_t enqueue(snd_pcm_ioplug_t *io, const snd_pcm_channel_area_t *area,
                                 frames offset, frames count)
{
    struct player *p = io->private_data;
    if (area[0].step != 32 || area[0].first % 8) return -EINVAL;
    const char *src = (const char *)area[0].addr + area[0].first / 8 + offset * sizeof(stereo);
    pthread_mutex_lock(&p->lock);
    if (count > p->size - p->used) count = p->size - p->used;
    frames tail = (p->head + p->used) % p->size;
    frames first = count < p->size - tail ? count : p->size - tail;
    memcpy(p->ring + tail, src, first * sizeof(stereo));
    memcpy(p->ring, src + first * sizeof(stereo), (count - first) * sizeof(stereo));
    p->used += count;
    notify_space(p);
    pthread_cond_signal(&p->ready);
    pthread_mutex_unlock(&p->lock);
    return count ? (snd_pcm_sframes_t)count : -EAGAIN;
}

static int events(snd_pcm_ioplug_t *io, struct pollfd *fd, unsigned nfds, unsigned short *revents)
{
    (void)io;
    if (nfds != 1) return -EINVAL;
    *revents = fd->revents & (POLLERR | POLLHUP | POLLNVAL);
    if (fd->revents & POLLIN) *revents |= POLLOUT;
    return 0;
}

static int destroy(snd_pcm_ioplug_t *io)
{
    struct player *p = io->private_data;
    stop(io);
    close(io->poll_fd);
    snd_config_delete(p->root);
    pthread_cond_destroy(&p->ready);
    pthread_mutex_destroy(&p->lock);
    free(p->ring);
    free(p);
    return 0;
}

static const snd_pcm_ioplug_callback_t callbacks = {
    .start = start, .stop = stop, .pointer = position, .transfer = enqueue,
    .hw_params = configure, .sw_params = thresholds, .hw_free = stop, .prepare = prepare,
    .pause = pause_output, .drain = drain, .poll_revents = events, .close = destroy
};

SND_PCM_PLUGIN_DEFINE_FUNC(rotateport)
{
    (void)conf;
    if (stream != SND_PCM_STREAM_PLAYBACK) return -EINVAL;
    struct player *p = calloc(1, sizeof(*p));
    if (!p) return -ENOMEM;
    int err = snd_config_copy(&p->root, root);
    if (err < 0) { free(p); return err; }
    const char *bt = getenv("ROTATE_PORT_HEADSET");
    if (headset_name(bt)) snprintf(p->headset, sizeof p->headset, "plug:%s", bt);
    snd_pcm_ioplug_t *io = &p->io;
    io->version = SND_PCM_IOPLUG_VERSION;
    io->name = "Rotate game playback";
    io->private_data = p;
    io->callback = &callbacks;
    io->flags = SND_PCM_IOPLUG_FLAG_BOUNDARY_WA | SND_PCM_IOPLUG_FLAG_MONOTONIC;
    io->nonblock = !!(mode & SND_PCM_NONBLOCK);
    io->poll_events = POLLIN;
    io->poll_fd = eventfd(0, EFD_NONBLOCK | EFD_CLOEXEC);
    if (io->poll_fd < 0) { err = -errno; goto failed; }
    if ((err = -pthread_mutex_init(&p->lock, NULL))) goto close_fd;
    if ((err = -pthread_cond_init(&p->ready, NULL))) goto unlock;
    if ((err = snd_pcm_ioplug_create(io, name, stream, mode)) < 0) {
        destroy(io);
        return err;
    }
    static const unsigned access_modes[] = {SND_PCM_ACCESS_RW_INTERLEAVED, SND_PCM_ACCESS_MMAP_INTERLEAVED};
    static const unsigned formats[] = {SND_PCM_FORMAT_S16_LE};
    if ((err = snd_pcm_ioplug_set_param_list(io, SND_PCM_IOPLUG_HW_ACCESS, 2, access_modes)) < 0 ||
        (err = snd_pcm_ioplug_set_param_list(io, SND_PCM_IOPLUG_HW_FORMAT, 1, formats)) < 0 ||
        (err = snd_pcm_ioplug_set_param_minmax(io, SND_PCM_IOPLUG_HW_CHANNELS, 2, 2)) < 0 ||
        (err = snd_pcm_ioplug_set_param_minmax(io, SND_PCM_IOPLUG_HW_RATE, RATE, RATE)) < 0 ||
        (err = snd_pcm_ioplug_set_param_minmax(io, SND_PCM_IOPLUG_HW_PERIOD_BYTES, 64, MAX_FRAMES * 2)) < 0 ||
        (err = snd_pcm_ioplug_set_param_minmax(io, SND_PCM_IOPLUG_HW_PERIODS, 2, 128)) < 0 ||
        (err = snd_pcm_ioplug_set_param_minmax(io, SND_PCM_IOPLUG_HW_BUFFER_BYTES, 128, MAX_FRAMES * 4)) < 0) {
        snd_pcm_ioplug_delete(io);
        return err;
    }
    *pcmp = io->pcm;
    return 0;
unlock:
    pthread_mutex_destroy(&p->lock);
close_fd:
    close(io->poll_fd);
failed:
    snd_config_delete(p->root);
    free(p);
    return err;
}

SND_PCM_PLUGIN_SYMBOL(rotateport)
