/* SPDX-License-Identifier: MIT */
/* Close the radios for system sleep. An associated Wi-Fi chip keeps the
 * combo chip and the SoC oscillator awake. rfkill closes the interfaces
 * synchronously, and wpa_supplicant and bluetoothd bring them back.
 * Only radios that were on are touched, so a menu choice survives. */
#ifndef ROTATE_RADIO_H
#define ROTATE_RADIO_H
#include <errno.h>
#include <fcntl.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <unistd.h>

#define ROTATE_RADIO_FILE "/run/rotate-radios"
#define ROTATE_RADIO_MAX 8

/* The 8-byte linux/rfkill.h event. */
struct rr_event { uint32_t idx; uint8_t type, op, soft, hard; };
enum { RR_WLAN = 1, RR_BLUETOOTH = 2, RR_ADD = 0, RR_CHANGE = 2 };

static bool rr_set(int fd, uint32_t idx, bool block)
{
    struct rr_event ev = {.idx = idx, .op = RR_CHANGE, .soft = block};
    ssize_t n;
    do n = write(fd, &ev, sizeof ev); while (n < 0 && errno == EINTR);
    return n == (ssize_t)sizeof ev;
}

/* A new nonblocking descriptor first reports every registered switch. */
static int rr_active(int fd, uint32_t *idx)
{
    struct rr_event ev;
    int count = 0;
    while (read(fd, &ev, sizeof ev) == (ssize_t)sizeof ev)
        if (ev.op == RR_ADD && !ev.soft && !ev.hard && count < ROTATE_RADIO_MAX &&
            (ev.type == RR_WLAN || ev.type == RR_BLUETOOTH))
            idx[count++] = ev.idx;
    return count;
}

/* The list is written first. A restarted service then still knows which
 * radios to bring back. */
static bool rr_sleep(int fd, const char *path)
{
    uint32_t idx[ROTATE_RADIO_MAX];
    int count = rr_active(fd, idx);
    if (!count) return true;
    int out = open(path, O_CREAT | O_EXCL | O_WRONLY | O_CLOEXEC | O_NOFOLLOW, 0600);
    if (out < 0) return false;
    ssize_t size = count * (ssize_t)sizeof *idx;
    bool good = write(out, idx, (size_t)size) == size;
    if (close(out) || !good) {
        unlink(path);
        return false;
    }
    for (int i = 0; i < count; ++i) good = rr_set(fd, idx[i], true) && good;
    return good;
}

static bool rr_wake(int fd, const char *path)
{
    uint32_t idx[ROTATE_RADIO_MAX];
    int in = open(path, O_RDONLY | O_CLOEXEC | O_NOFOLLOW);
    if (in < 0) return errno == ENOENT;
    ssize_t n = read(in, idx, sizeof idx);
    close(in);
    bool good = n > 0 && n % (ssize_t)sizeof *idx == 0;
    for (ssize_t i = 0; good && i < n / (ssize_t)sizeof *idx; ++i)
        /* A radio can disappear across sleep. */
        if (!rr_set(fd, idx[i], false) && errno != ENODEV) good = false;
    if (unlink(path)) good = false;
    return good;
}
#endif
