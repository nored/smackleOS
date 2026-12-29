/* SPDX-License-Identifier: MIT */
#pragma once
/* One physical USB or Bluetooth gamepad. Keep BUS_HOST and virtual
 * controllers in their existing input paths. No grabs or global remaps. */
#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <linux/input.h>
#include <poll.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <sys/stat.h>
#include <sys/sysmacros.h>
#include <string.h>
#include <sys/inotify.h>
#include <sys/ioctl.h>
#include <time.h>
#include <unistd.h>

/* The first 16 bits are a RetroPad in libretro mask order. */
enum rg_button {
    RG_B, RG_Y, RG_SELECT, RG_START, RG_UP, RG_DOWN, RG_LEFT, RG_RIGHT,
    RG_A, RG_X, RG_L, RG_R, RG_L2, RG_R2, RG_L3, RG_R3, RG_BUTTONS
};
#define RG_BIT(i) (1u << (i))
static const unsigned short rg_codes[RG_BUTTONS] = {
    BTN_SOUTH, BTN_WEST, BTN_SELECT, BTN_START, BTN_DPAD_UP, BTN_DPAD_DOWN,
    BTN_DPAD_LEFT, BTN_DPAD_RIGHT, BTN_EAST, BTN_NORTH, BTN_TL, BTN_TR,
    BTN_TL2, BTN_TR2, BTN_THUMBL, BTN_THUMBR
};

struct rg_frame {
    unsigned pad, nav;
    int16_t axis[4], trigger[2];
};
struct rg_pad {
    int fd, watch, resume_wd;
    time_t retry;
    unsigned keys, pressed, nav_pressed;
    struct input_absinfo abs[ABS_CNT];
    struct rg_frame current;
    bool quiet, scan, xpad;
};
#define RG_PAD_INIT { .fd = -1, .watch = -1, .scan = true }

static inline bool rg_has(const unsigned long *v, unsigned n)
{
    const unsigned bits = 8 * sizeof(*v);
    return (v[n/bits] >> (n%bits)) & 1;
}
#define RG_WORDS(n) (((n)+8*sizeof(unsigned long)-1)/(8*sizeof(unsigned long)))

static inline bool rg_accept(unsigned bus, const unsigned long *keys, const unsigned long *axes)
{
    return (bus == BUS_USB || bus == BUS_BLUETOOTH) &&
           rg_has(keys, BTN_SOUTH) && rg_has(keys, BTN_EAST) &&
           ((rg_has(keys, BTN_DPAD_UP) && rg_has(keys, BTN_DPAD_DOWN) &&
             rg_has(keys, BTN_DPAD_LEFT) && rg_has(keys, BTN_DPAD_RIGHT)) ||
            (rg_has(axes, ABS_HAT0X) && rg_has(axes, ABS_HAT0Y)) ||
            (rg_has(axes, ABS_X) && rg_has(axes, ABS_Y)));
}

static inline int16_t rg_axis(const struct input_absinfo *a, bool trigger)
{
    int64_t span = (int64_t)a->maximum - a->minimum;
    if (span <= 0) return 0;
    int64_t offset = (int64_t)a->value - a->minimum;
    if (offset < 0) offset = 0;
    if (offset > span) offset = span;
    int64_t delta = trigger ? offset : 2*offset - span;
    int64_t flat = (int64_t)a->flat * (trigger ? 1 : 2);
    if (flat < span / 8) flat = span / 8;
    if (flat >= span) flat = span / 8;
    if (delta >= -flat && delta <= flat) return 0;
    return (int16_t)((delta + (delta < 0 ? flat : -flat)) * 32767 / (span - flat));
}

static inline unsigned rg_dir(int x, int y, int threshold)
{
    return (x < -threshold ? RG_BIT(RG_LEFT) : x > threshold ? RG_BIT(RG_RIGHT) : 0) |
           (y < -threshold ? RG_BIT(RG_UP) : y > threshold ? RG_BIT(RG_DOWN) : 0);
}

/* Publish complete reports. Never combine a new X with last report's Y. */
static inline void rg_report(struct rg_pad *p)
{
    const int sticks[] = {ABS_X, ABS_Y, ABS_RX, ABS_RY};
    struct rg_frame f = {0};
    for (int i = 0; i < 4; ++i) f.axis[i] = rg_axis(&p->abs[sticks[i]], false);
    f.pad = p->keys | rg_dir(p->abs[ABS_HAT0X].value, p->abs[ABS_HAT0Y].value, 0);
    for (int i = 0; i < 2; ++i) {
        const struct input_absinfo *a = &p->abs[i ? ABS_RZ : ABS_Z];
        if (a->minimum < 0 || a->maximum <= a->minimum) a = &p->abs[i ? ABS_GAS : ABS_BRAKE];
        f.trigger[i] = rg_axis(a,true);
        if (p->keys & RG_BIT(RG_L2+i)) f.trigger[i] = 32767;
        if (f.trigger[i] >= 16384) f.pad |= RG_BIT(RG_L2+i);
    }
    f.nav = f.pad | rg_dir(f.axis[0], f.axis[1], 16383);
    if (p->quiet) {
        if (!f.pad && !f.axis[0] && !f.axis[1] && !f.axis[2] && !f.axis[3] &&
            !f.trigger[0] && !f.trigger[1]) p->quiet = false;
        p->current = (struct rg_frame){0};
        return;
    }
    p->pressed |= f.pad & ~p->current.pad;
    p->nav_pressed |= f.nav & ~p->current.nav;
    p->current = f;
}

/* Linux xpad reports the west/north pair as BTN_X/BTN_Y. Those
 * aliases are BTN_NORTH/BTN_WEST. Match the bound driver, not a name
 * or vendor ID shared between wired and Bluetooth implementations. */
static inline bool rg_xpad(int fd)
{
    struct stat st;
    char path[96], target[256];
    if (fstat(fd,&st) || !S_ISCHR(st.st_mode)) return false;
    snprintf(path,sizeof path,"/sys/dev/char/%u:%u/device/device/driver",
             major(st.st_rdev),minor(st.st_rdev));
    ssize_t n = readlink(path,target,sizeof target);
    return n >= 5 && n < (ssize_t)sizeof target && !memcmp(target+n-5,"/xpad",5);
}

static inline unsigned rg_code(const struct rg_pad *p, int i)
{
    if (p->xpad && i == RG_Y) return BTN_X;
    if (p->xpad && i == RG_X) return BTN_Y;
    return rg_codes[i];
}

static inline bool rg_event(struct rg_pad *p, const struct input_event *e)
{
    if (e->type == EV_SYN) {
        /* Reopen on loss. Discard the whole partial queue and take a new
         * hardware snapshot rather than replaying pre-overflow edges. */
        if (e->code == SYN_DROPPED) return false;
        if (e->code == SYN_REPORT) rg_report(p);
    } else if (e->type == EV_ABS && e->code < ABS_CNT) {
        p->abs[e->code].value = e->value;
    } else if (e->type == EV_KEY && (e->value == 1 || e->value == 0)) {
        for (int i = 0; i < RG_BUTTONS; ++i)
            if (e->code == rg_code(p,i)) {
                if (e->value) p->keys |= RG_BIT(i);
                else p->keys &= ~RG_BIT(i);
                break;
            }
    }
    return true;
}

static inline bool rg_open(struct rg_pad *p, int fd)
{
    struct input_id id;
    unsigned long buttons[RG_WORDS(KEY_CNT)] = {0}, axes[RG_WORDS(ABS_CNT)] = {0};
    const int wanted[] = {ABS_X, ABS_Y, ABS_RX, ABS_RY, ABS_HAT0X, ABS_HAT0Y,
                          ABS_Z, ABS_RZ, ABS_BRAKE, ABS_GAS};
    if (ioctl(fd, EVIOCGID, &id) < 0 || (id.bustype != BUS_USB && id.bustype != BUS_BLUETOOTH) ||
        ioctl(fd, EVIOCGBIT(EV_KEY,sizeof buttons), buttons) < 0 ||
        ioctl(fd, EVIOCGBIT(EV_ABS,sizeof axes), axes) < 0 ||
        !rg_accept(id.bustype,buttons,axes)) return false;
    memset(p->abs,0,sizeof p->abs);
    for (size_t i = 0; i < sizeof wanted / sizeof *wanted; ++i)
        if (rg_has(axes,wanted[i]) && ioctl(fd, EVIOCGABS(wanted[i]), &p->abs[wanted[i]]) < 0)
            return false;
    memset(buttons,0,sizeof buttons);
    if (ioctl(fd, EVIOCGKEY(sizeof buttons),buttons) < 0) return false;
    p->xpad = id.bustype == BUS_USB && rg_xpad(fd);
    p->keys = 0;
    for (int i = 0; i < RG_BUTTONS; ++i)
        if (rg_has(buttons,rg_code(p,i))) p->keys |= RG_BIT(i);
    p->fd = fd;
    p->quiet = true;
    rg_report(p);
    return true;
}

static inline void rg_drop(struct rg_pad *p)
{
    if (p->fd >= 0) close(p->fd);
    int watch = p->watch, resume = p->resume_wd;
    *p = (struct rg_pad)RG_PAD_INIT;
    p->watch = watch;
    p->resume_wd = resume;
}

static inline void rg_end(struct rg_pad *p)
{
    rg_drop(p);
    if (p->watch >= 0) close(p->watch);
    p->watch = -1;
}

static inline void rg_watch(struct rg_pad *p)
{
    p->watch = inotify_init1(IN_NONBLOCK | IN_CLOEXEC);
    if (p->watch >= 0 && inotify_add_watch(p->watch,"/dev/input",
        IN_CREATE | IN_MOVED_TO | IN_DELETE | IN_MOVED_FROM | IN_ATTRIB) < 0) {
        close(p->watch);
        p->watch = -1;
    } else if (p->watch >= 0) {
        p->resume_wd = inotify_add_watch(p->watch,"/run",IN_MOVED_TO);
    }
}

static inline void rg_scan(struct rg_pad *p)
{
    DIR *dir = opendir("/dev/input");
    if (!dir) return;
    struct dirent *entry;
    while ((entry = readdir(dir))) {
        const char *name = entry->d_name;
        if (strncmp(name,"event",5) || !name[5] ||
            strspn(name+5,"0123456789") != strlen(name+5)) continue;
        int fd = openat(dirfd(dir),name,O_RDONLY | O_NONBLOCK | O_CLOEXEC | O_NOFOLLOW);
        if (fd < 0) continue;
        if (rg_open(p,fd)) break;
        close(fd);
    }
    closedir(dir);
}

static inline void rg_poll(struct rg_pad *p)
{
    p->pressed = p->nav_pressed = 0;
    if (p->watch < 0) {
        struct timespec now;
        if (!clock_gettime(CLOCK_MONOTONIC,&now) && now.tv_sec >= p->retry) {
            p->retry = now.tv_sec + 2;
            rg_watch(p);
            p->scan = true;
        }
    }
    if (p->watch >= 0) {
        struct pollfd notify = {p->watch,POLLIN,0};
        if (poll(&notify,1,0) > 0) {
            union { struct inotify_event event; char bytes[4096]; } data;
            ssize_t n = read(p->watch,data.bytes,sizeof data.bytes);
            for (ssize_t off = 0; off + (ssize_t)sizeof data.event <= n;) {
                const struct inotify_event *e = (const void *)(data.bytes + off);
                if (e->mask & IN_IGNORED) {
                    close(p->watch);
                    p->watch = -1;
                    p->retry = 0;
                    rg_drop(p);
                    break;
                }
                if ((e->mask & IN_Q_OVERFLOW) ||
                    (e->wd == p->resume_wd && e->len && !strcmp(e->name,"rotate-resume"))) {
                    rg_drop(p);
                    return;
                } else if (e->wd != p->resume_wd) p->scan = true;
                off += (ssize_t)sizeof data.event + e->len;
            }
        }
    }
    if (p->scan && p->fd < 0) rg_scan(p);
    p->scan = false;
    if (p->fd < 0) return;
    /* Bound work even with a noisy device. The next frame drains more. */
    for (int pass = 0; pass < 8; ++pass) {
        struct input_event ev[32];
        ssize_t n = read(p->fd,ev,sizeof ev);
        if (n < 0 && (errno == EAGAIN || errno == EINTR)) break;
        if (n <= 0 || n % sizeof *ev) { rg_drop(p); break; }
        for (size_t i = 0; i < (size_t)n / sizeof *ev; ++i)
            if (!rg_event(p,&ev[i])) { rg_drop(p); return; }
        if (n < (ssize_t)sizeof ev) break;
    }
}
