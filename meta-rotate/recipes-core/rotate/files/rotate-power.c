/* SPDX-License-Identifier: MIT */
/* Own the swivel and power key independently of the visible application.
 * Do not grab the fd. This controller also carries the two volume keys. */
#define _GNU_SOURCE
#include "rotate-evdev.h"
#include "rotate-sleep.h"
#include "rotate-port-sleep.h"
#include "rotate-sleep-notice.h"
#include "rotate-radio.h"
#include <errno.h>
#include <fcntl.h>
#include <glob.h>
#include <linux/input.h>
#include <poll.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <syslog.h>
#include <time.h>
#include <unistd.h>

#define POWER "/sys/power/"
#define TEST(bits,n) ((bits)[(n)/8] & (1u << ((n)%8)))
#define HOLD_MS 1000

static int read_attr(const char *path, char *buf, size_t size)
{
    int fd = open(path, O_RDONLY | O_CLOEXEC);
    if (fd < 0) return -1;
    ssize_t n;
    do n = read(fd, buf, size - 1); while (n < 0 && errno == EINTR);
    close(fd);
    if (n <= 0) return -1;
    buf[n] = 0;
    return 0;
}

static int write_attr(const char *path, const char *value)
{
    int fd = open(path, O_WRONLY | O_CLOEXEC);
    if (fd < 0) return -1;
    size_t size = strlen(value);
    ssize_t n = write(fd, value, size);
    int err = errno;
    close(fd);
    errno = n < 0 ? err : EIO;
    return n == (ssize_t)size ? 0 : -1;
}

static int controller(void)
{
    glob_t files = {0};
    int input = -1;
    glob("/dev/input/event*", 0, NULL, &files);
    for (size_t i = 0; i < files.gl_pathc; ++i) {
        int fd = open(files.gl_pathv[i], O_RDONLY | O_CLOEXEC | O_NONBLOCK);
        if (fd < 0) continue;
        int clock = CLOCK_MONOTONIC;
        if (rotate_node(fd) == ROTATE_SYSTEM &&
            ioctl(fd, EVIOCSCLOCKID, &clock) == 0) {
            input = fd;
            break;
        }
        close(fd);
    }
    globfree(&files);
    return input;
}

static int closed_lid(int fd)
{
    unsigned char sw[SW_MAX/8+1] = {0};
    if (ioctl(fd, EVIOCGSW(sizeof sw), sw) < 0) return -1;
    return !!TEST(sw, SW_LID);
}

static int64_t millis(clockid_t clock)
{
    struct timespec ts = {0};
    if (clock_gettime(clock, &ts)) return -1;
    return (int64_t)ts.tv_sec * 1000 + ts.tv_nsec / 1000000;
}

/* Only the controller that declined host teardown can identify this
 * particular refusal. A generic EBUSY can also mean a pending wake. */
static int64_t host_refusals(void)
{
    glob_t files = {0};
    char buf[32], *end;
    int64_t result = -1;
    if (!glob("/sys/bus/platform/drivers/musb-sprd/*/host_suspend_refusals",
              0, NULL, &files) && files.gl_pathc == 1 &&
        !read_attr(files.gl_pathv[0], buf, sizeof buf)) {
        unsigned long value = strtoul(buf, &end, 10);
        if (end != buf && !strcmp(end, "\n") && value <= UINT32_MAX)
            result = value;
    }
    globfree(&files);
    return result;
}

static void radios(bool sleep)
{
    if (!sleep && access(ROTATE_RADIO_FILE, F_OK)) return;
    int fd = open("/dev/rfkill", O_RDWR | O_CLOEXEC | O_NONBLOCK);
    if (fd < 0 || !(sleep ? rr_sleep : rr_wake)(fd, ROTATE_RADIO_FILE))
        syslog(LOG_WARNING, "radios not %s: %m", sleep ? "closed for sleep" : "restored");
    if (fd >= 0) close(fd);
}

/* A tester can read the last completed transition without access to input
 * devices, kernel logs or power controls. Never hold a game for telemetry. */
static void publish_resume(bool lid, int game, int64_t checkpoint, int64_t sync_ms,
                           int64_t entered, int64_t returned, int64_t asleep)
{
    char tmp[] = "/run/.rotate-resume-XXXXXX";
    int fd = mkstemp(tmp);
    if (fd < 0) return;
    int n = dprintf(fd, "%s %d %lld %lld %lld %lld %lld\n",
                    lid ? "swivel" : "power", game, (long long)checkpoint,
                    (long long)sync_ms, (long long)entered, (long long)returned,
                    (long long)asleep);
    bool good = n > 0 && !fchmod(fd, 0644);
    if (close(fd) || !good || rename(tmp, "/run/rotate-resume")) unlink(tmp);
}

/* Return only after a successful kernel suspend/resume cycle or an
 * explicit refusal. Opening the lid during sync cancels a close request. */
enum result { REFUSED, PENDING, RESUMED };
static enum result suspend_device(int fd, bool lid)
{
    char mode[128], count[48];
    struct rs_guard guard = {-1, false};
    struct rs_guard media = {-1, false};
    struct rp_guard port = {-1, 0};
    enum result outcome = REFUSED;
    char reason = 'S';
    int64_t usb_before = -1;
    unlink(ROTATE_NOTICE);
    /* Keep USB power stable during the recovery SD's local eMMC backup.
     * Shutdown and emergency power paths remain independent. */
    int recovery = open("/run/rotate-recovery.lock", O_CREAT | O_RDONLY | O_CLOEXEC | O_NOFOLLOW, 0600);
    if (recovery < 0 || flock(recovery, LOCK_EX | LOCK_NB)) {
        syslog(LOG_WARNING, "suspend deferred by recovery lock: %m");
        goto release;
    }
    if (read_attr(POWER "mem_sleep", mode, sizeof mode) || !strstr(mode, "deep")) {
        syslog(LOG_ERR, "deep suspend unavailable");
        reason = 'D';
        goto release;
    }
    if (!strstr(mode, "[deep]") && write_attr(POWER "mem_sleep", "deep")) goto fail;
    int64_t prepare_at = millis(CLOCK_MONOTONIC);
    if (!rs_prepare(&guard)) {
        syslog(LOG_ERR, "suspend refused by game checkpoint: %m");
        reason = 'G';
        goto release;
    }
    if (!rp_prepare(&port, guard.connected)) {
        syslog(LOG_ERR, "suspend refused by standalone freezer");
        reason = 'G';
        goto release;
    }
    /* Start the port worker first so it never inherits the media lease. */
    if (!rs_prepare_at(&media, &rs_media)) {
        syslog(LOG_ERR, "suspend refused by media checkpoint: %m");
        reason = 'M';
        goto release;
    }
    int owner = guard.connected ? 1 : port.child > 0 ? 2 : 0;
    /* Closing the radios can itself count as a wake event. Read the count
     * after it. The input and lid checks below cover everything earlier. */
    radios(true);
    if (read_attr(POWER "wakeup_count", count, sizeof count)) goto fail;
    int64_t sync_at = millis(CLOCK_MONOTONIC);
    sync();
    struct pollfd p = {fd, POLLIN, 0};
    int pending = poll(&p, 1, 0);
    if (pending > 0 && (p.revents & POLLIN)) {
        outcome = PENDING;
        goto release;
    }
    int closed = lid ? closed_lid(fd) : 1;
    if (closed != 1 || pending != 0) {
        syslog(LOG_INFO, "suspend cancelled by input");
        if (!pending && closed == 0) reason = 0;
        goto release;
    }
    if (!rp_held(&port)) {
        syslog(LOG_WARNING, "suspend cancelled by lost standalone freeze");
        reason = 'G';
        goto release;
    }
    if (!rs_held(&media)) {
        syslog(LOG_WARNING, "suspend cancelled by lost media checkpoint");
        reason = 'M';
        goto release;
    }
    if (!rs_held(&guard)) {
        syslog(LOG_WARNING, "suspend cancelled by lost game checkpoint");
        reason = 'G';
        goto release;
    }
    if (access("/run/rotate-session.stop", F_OK) == 0 || access("/run/rotate-shutdown", F_OK) == 0) {
        reason = 0;
        goto release;
    }
    int64_t ready_at = millis(CLOCK_MONOTONIC);
    syslog(LOG_INFO, "suspend %s, owner=%d, checkpoint_ms=%lld, sync_ms=%lld",
           lid ? "swivel" : "power", owner,
           (long long)(sync_at - prepare_at), (long long)(ready_at - sync_at));
    unlink("/run/rotate-resume");
    if (write_attr(POWER "wakeup_count", count)) goto fail;
    usb_before = host_refusals();
    int64_t entered = millis(CLOCK_BOOTTIME);
    int64_t active = millis(CLOCK_MONOTONIC);
    if (write_attr(POWER "state", "mem")) goto fail;
    int64_t returned = millis(CLOCK_BOOTTIME);
    int64_t asleep = returned - entered - (millis(CLOCK_MONOTONIC) - active);
    if (!rp_release(&port)) {
        syslog(LOG_CRIT, "standalone thaw failed");
        reason = 'G';
        outcome = RESUMED;
        goto release;
    }
    if (guard.fd >= 0) {
        close(guard.fd);
        guard.fd = -1;
    }
    close(media.fd);
    media.fd = -1;
    publish_resume(lid, owner, sync_at - prepare_at, ready_at - sync_at,
                   entered, returned, asleep);
    syslog(asleep > 0 ? LOG_INFO : LOG_WARNING, "resume, suspended %lld ms", (long long)asleep);
    outcome = RESUMED;
    /* A pending IRQ can interrupt low power entry. Preserve
     * wake-key handling and telemetry even when no sleep was measurable. */
    reason = asleep < 2 ? 'W' : 0;
    goto release;
fail:
    syslog(LOG_ERR, "suspend refused: %m");
release:
    if (!rp_release(&port)) syslog(LOG_CRIT, "standalone thaw failed on cancellation");
    if (guard.fd >= 0) close(guard.fd);
    if (media.fd >= 0) close(media.fd);
    radios(false);
    if (recovery >= 0) close(recovery);
    if (outcome == REFUSED && usb_before >= 0 &&
        host_refusals() == (int64_t)(uint32_t)(usb_before + 1)) reason = 'U';
    if (outcome != PENDING && reason && access("/run/rotate-session.stop", F_OK) &&
        access("/run/rotate-shutdown", F_OK) && !rotate_sleep_post(reason, rotate_notice_ms()))
        syslog(LOG_WARNING, "could not publish sleep notice");
    return outcome;
}

/* Let smackleOS own its normal save and shutdown sequence. */
static void request_shutdown(void)
{
    int file = open("/run/rotate-shutdown", O_CREAT | O_WRONLY | O_CLOEXEC, 0600);
    if (file < 0) syslog(LOG_ERR, "shutdown request: %m");
    else close(file);
}

static void monitor(int fd)
{
    struct pollfd p = {fd, POLLIN, 0};
    int64_t down = -1, ignore_until = -1;
    bool testing = false, dropped = false, tap = false;
    /* Closed means locked. Whatever ended the sleep, go back to it until the
     * lid opens. Back off so a stuck wake source cannot keep the CPU busy. */
    bool close_request = closed_lid(fd) == 1;
    int64_t retry = -1, backoff = 0;
    for (;;) {
        /* The switch may already be closed when this service starts. */
        int64_t left = retry - millis(CLOCK_MONOTONIC);
        int64_t due = down >= 0 ? down + HOLD_MS - millis(CLOCK_MONOTONIC) : -1;
        int rc = poll(&p, 1, down >= 0 ? due > 0 ? (int)due : 0
                                       : !close_request ? -1 : left > 0 ? (int)left : 0);
        if (rc < 0 && errno == EINTR) continue;
        if (rc < 0 || p.revents & (POLLERR | POLLHUP | POLLNVAL)) return;
        struct input_event ev;
        while (read(fd, &ev, sizeof ev) == sizeof ev) {
            if (ev.type == EV_SYN && ev.code == SYN_DROPPED) {
                dropped = true;
                down = -1;
                close_request = tap = false;
            }
            if (dropped) {
                if (ev.type == EV_SYN && ev.code == SYN_REPORT) {
                    dropped = false;
                    int lid = closed_lid(fd);
                    if (lid == 0) retry = -1, backoff = 0;
                    close_request = lid == 1;
                }
                continue;
            }
            int64_t when = (int64_t)ev.input_event_sec * 1000 + ev.input_event_usec / 1000;
            if (ev.type == EV_SW && ev.code == SW_LID) {
                /* Only a change is reported, also one made during sleep.
                 * Act on a new close at once, even right after an open. */
                retry = -1;
                if (!ev.value) backoff = 0;
                close_request = ev.value == 1;
            }
            if (ev.type != EV_KEY || ev.code != KEY_POWER || ev.value == 2) continue;
            if (ev.value) {
                /* Pressed in a pocket. */
                if (closed_lid(fd) == 1) {
                    down = ignore_until = -1;
                    continue;
                }
                /* A hold on the charging screen starts the handheld.
                 * Suppress this whole press even if the screen exits
                 * before release. A crashed owner drops its file lock. */
                if (rotate_lock_active(ROTATE_CHARGE_FILE)) {
                    down = ignore_until = -1;
                    continue;
                }
                /* The press that woke the handheld is no tap. Held on, it is
                 * a hold like any other: the bar on the screen fills for it. */
                testing = rotate_test_active() || when <= ignore_until;
                down = when;
                ignore_until = -1; /* only the first press can be the wake key */
            } else if (down >= 0) {
                if (when - down >= HOLD_MS || (!testing && access("/run/rotate-tap-off", F_OK) == 0)) {
                    request_shutdown();
                    tap = close_request = false;
                } else tap = !testing;
                down = -1;
            }
        }
        /* Act while the key is still down. Waiting for the release looks
         * dead, and the PMIC cuts the power of a long hold without a save.
         * The release that follows finds no press and does nothing. */
        if (!dropped && down >= 0 && millis(CLOCK_MONOTONIC) - down >= HOLD_MS) {
            request_shutdown();
            down = -1;
            tap = close_request = false;
        }
        if (dropped || down >= 0) continue;
        if (!close_request && !tap) continue;
        if (!tap && retry > millis(CLOCK_MONOTONIC)) continue;
        int64_t before = millis(CLOCK_BOOTTIME) - millis(CLOCK_MONOTONIC);
        enum result outcome = access("/run/rotate-shutdown", F_OK) == 0
            ? REFUSED : suspend_device(fd, !tap);
        /* Process any input that arrived during sync before deciding
         * again. A volume event alone cannot cancel a swivel close. */
        if (outcome == PENDING) continue;
        if (outcome == RESUMED) {
            /* The wake key can be delivered after thaw. Letting go of it
             * is no tap, and a release without its press is nothing. */
            ignore_until = millis(CLOCK_MONOTONIC) + 250;
            down = -1;
        }
        tap = false;
        close_request = closed_lid(fd) == 1;
        if (close_request) {
            int64_t slept = millis(CLOCK_BOOTTIME) - millis(CLOCK_MONOTONIC) - before;
            if (slept > 60000) backoff = 0;
            backoff = backoff ? backoff * 2 : 500;
            if (backoff > 60000) backoff = 60000;
            retry = millis(CLOCK_MONOTONIC) + backoff;
        }
    }
}

int main(void)
{
    openlog("rotate-power", LOG_PID, LOG_DAEMON);
    radios(false);
    for (;;) {
        int fd = controller();
        if (fd >= 0) {
            syslog(LOG_INFO, "watching swivel and power");
            monitor(fd);
            close(fd);
        }
        sleep(1);
    }
}
