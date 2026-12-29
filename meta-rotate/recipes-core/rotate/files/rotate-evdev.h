/* SPDX-License-Identifier: MIT */
#pragma once
#include <errno.h>
#include <fcntl.h>
#include <sys/file.h>
#include <linux/input.h>
#include <string.h>
#include <sys/inotify.h>
#include <sys/ioctl.h>
#include <time.h>
#include <unistd.h>

/* gpio_keys advertises BUS_HOST. Match both complete DTS capability sets.
 * USB, Bluetooth and the port overlay's virtual pad are separate players. */
enum { ROTATE_PAD, ROTATE_SYSTEM };
#define ROTATE_HAS(bits, code) ((bits)[(code)/8] & (1u << ((code)%8)))
static inline int rotate_node(int fd)
{
    static const unsigned pad[] = {
        BTN_DPAD_UP, BTN_DPAD_DOWN, BTN_DPAD_LEFT, BTN_DPAD_RIGHT,
        BTN_SOUTH, BTN_EAST, BTN_NORTH, BTN_WEST, BTN_TL, BTN_TR, BTN_TL2,
        BTN_TR2, BTN_START, BTN_SELECT, BTN_MODE, BTN_THUMBR
    };
    struct input_id id;
    unsigned char keys[KEY_MAX/8+1] = {0}, sw[SW_MAX/8+1] = {0};
    if (ioctl(fd, EVIOCGID, &id) < 0 || id.bustype != BUS_HOST ||
        ioctl(fd, EVIOCGBIT(EV_KEY, sizeof keys), keys) < 0) return -1;
    if (ROTATE_HAS(keys, KEY_POWER) && ROTATE_HAS(keys, KEY_VOLUMEUP) &&
        ROTATE_HAS(keys, KEY_VOLUMEDOWN) &&
        ioctl(fd, EVIOCGBIT(EV_SW, sizeof sw), sw) >= 0 && ROTATE_HAS(sw, SW_LID))
        return ROTATE_SYSTEM;
    for (unsigned i = 0; i < sizeof pad / sizeof *pad; i++)
        if (!ROTATE_HAS(keys, pad[i])) return -1;
    return ROTATE_PAD;
}

static inline int rotate_motor(int fd)
{
    char name[64] = {0};
    unsigned char ff[FF_MAX/8+1] = {0};
    return ioctl(fd, EVIOCGNAME(sizeof name), name) >= 0 &&
           !strcmp(name, "sc27xx:vibrator") &&
           ioctl(fd, EVIOCGBIT(EV_FF, sizeof ff), ff) >= 0 &&
           ROTATE_HAS(ff, FF_RUMBLE);
}

static inline int rotate_clock(int fd)
{
    int clock = CLOCK_MONOTONIC;
    return ioctl(fd, EVIOCSCLOCKID, &clock);
}

/* Both nodes use the same monotonic clock. Drain a batch at a time,
 * merging by timestamp so a short MENU+volume chord survives one late frame.
 * Break ties in favour of the pad. Only resume after a full SYN_REPORT
 * following SYN_DROPPED. The caller owns recovery of its held state. */
struct rotate_batch {
    struct input_event data[32];
    unsigned at, size;
};
struct rotate_reader {
    struct rotate_batch batch[2];
    int dropped[2];
};
static inline struct input_event *rotate_peek(struct rotate_batch *b, int fd)
{
    if (fd < 0) return NULL;
    if (b->at == b->size) {
        ssize_t n;
        do n = read(fd, b->data, sizeof b->data); while (n < 0 && errno == EINTR);
        if (n <= 0) return NULL;
        b->size = (unsigned)n / sizeof b->data[0];
        b->at = 0;
    }
    return &b->data[b->at];
}
static inline int rotate_next(struct rotate_reader *r, int pad, int system, struct input_event *ev)
{
    for (;;) {
        struct input_event *a = rotate_peek(&r->batch[0], pad);
        struct input_event *b = rotate_peek(&r->batch[1], system);
        if (!a && !b) return -1;
        int n = !a || (b && (b->input_event_sec < a->input_event_sec ||
            (b->input_event_sec == a->input_event_sec && b->input_event_usec < a->input_event_usec)));
        *ev = n ? *b : *a;
        r->batch[n].at++;
        if (ev->type == EV_SYN && ev->code == SYN_DROPPED) r->dropped[n] = 1;
        if (!r->dropped[n]) return n;
        if (ev->type == EV_SYN && ev->code == SYN_REPORT) {
            r->dropped[n] = 0;
            ev->code = SYN_DROPPED;
            return n;
        }
    }
}

/* The service can create the shutdown marker after the consumer has
 * already read KEY_POWER up. Wake poll for shutdown creation and atomic sleep notices. */
static inline int rotate_watch(void)
{
    int fd = inotify_init1(IN_NONBLOCK | IN_CLOEXEC);
    if (fd >= 0 && inotify_add_watch(fd, "/run", IN_CREATE | IN_MOVED_TO) < 0) {
        close(fd);
        return -1;
    }
    return fd;
}
static inline void rotate_drain_watch(int fd)
{
    char buf[4096];
    if (fd >= 0) while (read(fd, buf, sizeof buf) > 0) {}
}

/* A process lock disappears on exit, even if Developer Tools crashes.
 * No evdev grab, so the daemon can still detect a long shutdown hold. */
#define ROTATE_TEST_FILE "/run/rotate-button-test"
static inline int rotate_begin_lock(const char *path)
{
    int fd = open(path, O_CREAT | O_RDWR | O_NOFOLLOW | O_CLOEXEC, 0600);
    if (fd >= 0 && flock(fd, LOCK_EX | LOCK_NB) < 0) {
        close(fd);
        return -1;
    }
    return fd;
}
static inline int rotate_lock_active(const char *path)
{
    int fd = open(path, O_RDONLY | O_NOFOLLOW | O_CLOEXEC);
    if (fd < 0) return 0;
    int active = flock(fd, LOCK_SH | LOCK_NB) < 0 && errno == EWOULDBLOCK;
    close(fd);
    return active;
}

static inline int rotate_test_begin(void) { return rotate_begin_lock(ROTATE_TEST_FILE); }
static inline int rotate_test_active(void) { return rotate_lock_active(ROTATE_TEST_FILE); }
#define ROTATE_CHARGE_FILE "/run/rotate-charge-screen"
