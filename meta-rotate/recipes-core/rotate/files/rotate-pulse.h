/* SPDX-License-Identifier: MIT */
#pragma once
/* Include in one C unit per standalone engine. The vibrator is separate
 * from the gamepad. Upload one bounded effect per owner, updated in place. */
#include <glob.h>
#include <pthread.h>
#include "rotate-evdev.h"

static int motor = -1, effect = -1;

static int find_motor(void)
{
    glob_t paths = {0};
    int selected = -1;
    if (glob("/dev/input/event*", 0, NULL, &paths) == 0) {
        for (size_t i = 0; i < paths.gl_pathc; i++) {
            int fd = open(paths.gl_pathv[i], O_RDWR | O_NONBLOCK | O_CLOEXEC | O_NOFOLLOW);
            if (fd < 0) continue;
            if (!rotate_motor(fd)) { close(fd); continue; }
            if (selected >= 0) {
                close(selected);
                close(fd);
                selected = -1;
                break;
            }
            selected = fd;
        }
    }
    globfree(&paths);
    return selected;
}

static int play(int value)
{
    struct input_event ev = { .type = EV_FF, .code = effect, .value = value };
    return write(motor, &ev, sizeof ev) == sizeof ev;
}

static void rotate_pulse_close(void)
{
    if (motor >= 0) {
        if (effect >= 0) play(0);
        close(motor); /* input core flushes effects owned by this file */
    }
    motor = effect = -1;
}

static void rotate_pulse_start(int msec)
{
    if (msec <= 0 || msec > 2000) return;
    if (motor < 0) motor = find_motor();
    if (motor < 0) return;
    struct ff_effect pulse = {
        .type = FF_RUMBLE, .id = effect, .replay.length = msec,
        .u.rumble = { .strong_magnitude = 0xffff, .weak_magnitude = 0xffff }
    };
    if (ioctl(motor, EVIOCSFF, &pulse) == -1) {
        rotate_pulse_close();
        return;
    }
    effect = pulse.id;
    if (!play(1)) rotate_pulse_close();
}

static inline void rotate_pulse(unsigned int msec)
{
    static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
    pthread_mutex_lock(&lock);
    if (!msec) rotate_pulse_close();
    else rotate_pulse_start(msec > 2000 ? 2000 : (int)msec);
    pthread_mutex_unlock(&lock);
}
