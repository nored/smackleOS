/* SPDX-License-Identifier: GPL-3.0-only */
#pragma once
#include <stdbool.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>
#include <fcntl.h>
#include "device/rotate-evdev.h"

/* SDL_HINT_JOYSTICK_DEVICE accepts a colon-separated priority list. Only
 * the handheld's exact EV_KEY set on BUS_HOST may occupy the first slot.
 * Never derive this from the event number, enumeration order or label. */
struct rotate_order {
    char local[32];
    unsigned count;
};

static inline bool rotate_event_path(const char *path)
{
    static const char prefix[] = "/dev/input/event";
    if (!path || strncmp(path, prefix, sizeof prefix - 1)) return false;
    const char *suffix = path + sizeof prefix - 1;
    size_t n = strspn(suffix, "0123456789");
    return n && n <= 10 && !suffix[n] && (n == 1 || *suffix != '0');
}

static inline void rotate_order_offer(struct rotate_order *order, int kind, const char *path)
{
    if (kind != ROTATE_PAD || !rotate_event_path(path)) return;
    if (!order->count++) memcpy(order->local, path, strlen(path) + 1);
}

static inline int rotate_order_line(const struct rotate_order *order, const char *proxy,
                                    char line[64])
{
    line[0] = '\0';
    if (order->count != 1) return 0;
    bool pair = rotate_event_path(proxy) && strcmp(order->local, proxy);
    snprintf(line, 64, "%s%s%s", order->local, pair ? ":" : "", pair ? proxy : "");
    return pair ? 2 : 1;
}

/* The session's private directory was created by launch.sh before fork.
 * A late helper never grabs the real controls unless the parent accepted
 * both paths. No persistent state, device identities or event contents. */
static inline bool rotate_order_publish(int dir, const struct rotate_order *order,
                                        const char *proxy)
{
    if (dir < 0) return false;
    char line[64];
    int count = rotate_order_line(order, proxy, line);
    int fd = openat(dir, "pending", O_WRONLY | O_CREAT | O_EXCL | O_CLOEXEC, 0600);
    if (fd < 0) return false;
    size_t n = strlen(line);
    line[n++] = '\n';
    bool ok = write(fd, line, n) == (ssize_t)n;
    if (close(fd) < 0) ok = false;
    if (!ok || renameat(dir, "pending", dir, "ready")) {
        unlinkat(dir, "pending", 0);
        return false;
    }
    return count == 2;
}

static inline bool rotate_pair_accepted(int dir)
{
    return dir >= 0 && faccessat(dir, "paired", F_OK, 0) == 0;
}
