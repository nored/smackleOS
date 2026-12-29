/* SPDX-License-Identifier: MIT */
#pragma once
/* Keep standalones intact while the power service syncs and suspends.
 * Membership follows fork and exec. Freezing never undoes a menu SIGSTOP. */
#include "rotate-sleep.h"
#include <signal.h>
#include <string.h>
#include <sys/wait.h>

#ifdef ROTATE_SLEEP_FIXTURE
#define RP_EVENTS "port.events"
#define RP_FREEZE "port.freeze"
#define RP_TRIES 150
#else
#define RP_EVENTS "/sys/fs/cgroup/rotate-port/cgroup.events"
#define RP_FREEZE "/sys/fs/cgroup/rotate-port/cgroup.freeze"
#define RP_TRIES 300
#endif

struct rp_guard { int fd; pid_t child; };

static inline bool rp_read(const char *file, const char *expected)
{
    char buf[128];
    int fd = open(file, O_RDONLY | O_CLOEXEC | O_NOFOLLOW);
    if (fd < 0) return false;
    ssize_t n;
    do n = read(fd, buf, sizeof buf); while (n < 0 && errno == EINTR);
    close(fd);
    return n == (ssize_t)strlen(expected) && !memcmp(buf, expected, (size_t)n);
}

static inline bool rp_set(char value)
{
    int fd = open(RP_FREEZE, O_WRONLY | O_CLOEXEC | O_NOFOLLOW);
    if (fd < 0) return false;
    ssize_t n;
    do n = write(fd, &value, 1); while (n < 0 && errno == EINTR);
    close(fd);
    return n == 1;
}

static inline bool rp_released(void)
{
    return rp_read(RP_FREEZE, "0\n") &&
           (rp_read(RP_EVENTS, "populated 1\nfrozen 0\n") ||
            rp_read(RP_EVENTS, "populated 0\nfrozen 0\n"));
}

static inline bool rp_thaw(void)
{
    for (int i = 0; i < 15; i++) {
        if (rp_set('0') && rp_released()) return true;
        usleep(10000);
    }
    return false;
}

static inline bool rp_frozen(void)
{
    return rp_read(RP_EVENTS, "populated 1\nfrozen 1\n") && rp_read(RP_FREEZE, "1\n");
}

/* The child stays outside the game cgroup. An EOF, cancellation, service
 * crash or excessive awake time drops the freeze. Keep the inherited
 * launch lock until the thaw write has completed. */
static inline void rp_worker(int fd)
{
    bool frozen = false;
    if (rp_set('1')) {
        for (int i = 0; i < RP_TRIES; i++) {
            if (rp_frozen()) { frozen = true; break; }
            struct pollfd p = {fd, POLLIN, 0};
            if (poll(&p, 1, 5) != 0) break;
        }
    }
    rs_park(fd, frozen);
    _exit(rp_thaw() ? 0 : 1);
}

static inline bool rp_held(const struct rp_guard *guard)
{
    if (guard->fd < 0) return true;
    struct pollfd p = {guard->fd, POLLIN, 0};
    return poll(&p, 1, 0) == 0 && rp_frozen();
}

/* Call before dropping the launch lock on every exit path, even if
 * preparation failed after fork. The parent can also recover a lost worker. */
static inline bool rp_release(struct rp_guard *guard)
{
    if (guard->child <= 0) return true;
    close(guard->fd);
    int status;
    pid_t pid;
    do pid = waitpid(guard->child, &status, 0); while (pid < 0 && errno == EINTR);
    bool ok = pid == guard->child && WIFEXITED(status) && WEXITSTATUS(status) == 0;
    *guard = (struct rp_guard){-1, 0};
    return (ok && rp_released()) || rp_thaw();
}

static inline bool rp_prepare(struct rp_guard *guard, bool diatom)
{
    if (!rp_read(RP_FREEZE, "0\n")) return false;
    if (rp_read(RP_EVENTS, "populated 0\nfrozen 0\n")) return true;
    if (diatom || !rp_read(RP_EVENTS, "populated 1\nfrozen 0\n")) return false;
    int channel[2];
    if (socketpair(AF_UNIX, SOCK_SEQPACKET | SOCK_CLOEXEC, 0, channel)) return false;
    pid_t pid = fork();
    if (!pid) {
        close(channel[0]);
        rp_worker(channel[1]);
    }
    close(channel[1]);
    if (pid < 0) { close(channel[0]); return false; }
    *guard = (struct rp_guard){channel[0], pid};
    struct pollfd p = {guard->fd, POLLIN, 0};
    char status = 0;
    return poll(&p, 1, ROTATE_READY_MS) == 1 && p.revents == POLLIN &&
           recv(guard->fd, &status, 1, MSG_TRUNC) == 1 && status == 'R' && rp_held(guard);
}
