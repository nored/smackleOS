/* SPDX-License-Identifier: MIT */
#pragma once
/* Each owner excludes new launches through thaw, or acknowledges a
 * checkpoint over its own socket. Service exit releases both owners. */
#include <errno.h>
#include <fcntl.h>
#include <poll.h>
#include <stdbool.h>
#include <stddef.h>
#include <sys/file.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/un.h>
#include <unistd.h>

#ifdef ROTATE_SLEEP_FIXTURE
#define ROTATE_MEDIA_LOCK "./media.lock"
#define ROTATE_MEDIA_SOCKET "./media.sock"
#define ROTATE_GAME_LOCK "./test.lock"
#define ROTATE_GAME_SOCKET "./test.sock"
#define ROTATE_PEER_UID geteuid()
#else
#define ROTATE_MEDIA_LOCK "/run/rotate-media.lock"
#define ROTATE_MEDIA_SOCKET "/run/rotate-media-sleep.sock"
#define ROTATE_PEER_UID 0
#define ROTATE_GAME_LOCK "/run/rotate-diatom.lock"
#define ROTATE_GAME_SOCKET "/run/rotate-diatom-sleep.sock"
#endif
/* Diatom writes its automatic state in this time, up to tens of MiB. */
#define ROTATE_READY_MS 10000
#define ROTATE_PARK_MS 12000

struct rs_endpoint { const char *lock; struct sockaddr_un addr; };
static const struct rs_endpoint rs_diatom = {
    ROTATE_GAME_LOCK, { .sun_family = AF_UNIX, .sun_path = ROTATE_GAME_SOCKET }
};
static const struct rs_endpoint rs_media = {
    ROTATE_MEDIA_LOCK, { .sun_family = AF_UNIX, .sun_path = ROTATE_MEDIA_SOCKET }
};

static inline int rs_lock_at(const struct rs_endpoint *ep)
{
    return open(ep->lock, O_CREAT | O_RDWR | O_CLOEXEC | O_NOFOLLOW, 0600);
}

static inline int rs_socket(void)
{
    return socket(AF_UNIX, SOCK_SEQPACKET | SOCK_CLOEXEC | SOCK_NONBLOCK, 0);
}

static inline bool rs_valid_peer(int fd)
{
    struct ucred cred;
    socklen_t len = sizeof cred;
    return getsockopt(fd, SOL_SOCKET, SO_PEERCRED, &cred, &len) == 0 &&
           len == sizeof cred && cred.uid == ROTATE_PEER_UID;
}

static inline int rs_lock(void) { return rs_lock_at(&rs_diatom); }

struct rs_game { int lock, listener; };

static inline bool rs_start_at(struct rs_game *game, const struct rs_endpoint *ep)
{
    int fd = rs_lock_at(ep);
    if (fd < 0) return false;
    if (flock(fd, ep == &rs_media ? LOCK_EX | LOCK_NB : LOCK_EX)) { close(fd); return false; }
    int server = rs_socket();
    if (server < 0) { close(fd); return false; }
    unlink(ep->addr.sun_path);
    if (bind(server, (const struct sockaddr *)&ep->addr, sizeof ep->addr) ||
        chmod(ep->addr.sun_path, 0600) || listen(server, 1)) {
        close(server);
        unlink(ep->addr.sun_path);
        close(fd);
        return false;
    }
    game->lock = fd;
    game->listener = server;
    return true;
}

static inline void rs_end_at(struct rs_game *game, const struct rs_endpoint *ep)
{
    close(game->listener);
    unlink(ep->addr.sun_path);
    close(game->lock);
    game->listener = game->lock = -1;
}

static inline int rs_peer(int listener)
{
    int fd = accept4(listener, NULL, NULL, SOCK_CLOEXEC | SOCK_NONBLOCK);
    if (fd >= 0 && !rs_valid_peer(fd)) { close(fd); return -1; }
    return fd;
}

static inline void rs_park(int fd, bool ready)
{
    if (send(fd, ready ? "R" : "F", 1, MSG_NOSIGNAL) == 1 && ready) {
        struct pollfd p = {fd, POLLIN, 0};
        /* poll uses monotonic time, excluding actual time asleep. Close
         * on error, signal or timeout. The daemon checks for disconnect. */
        (void)poll(&p, 1, ROTATE_PARK_MS);
    }
    close(fd);
}

struct rs_guard { int fd; bool connected; };

static inline bool rs_prepare_at(struct rs_guard *guard, const struct rs_endpoint *ep)
{
    int fd = rs_lock_at(ep);
    if (fd < 0) return false;
    if (!flock(fd, LOCK_EX | LOCK_NB)) {
        *guard = (struct rs_guard){fd, false};
        return true;
    }
    int error = errno;
    close(fd);
    if (error != EWOULDBLOCK) { errno = error; return false; }
    fd = rs_socket();
    if (fd < 0) return false;
    if (connect(fd, (const struct sockaddr *)&ep->addr, sizeof ep->addr)) {
        error = errno;
        close(fd);
        errno = error;
        return false;
    }
    struct pollfd p = {fd, POLLIN, 0};
    char status = 0;
    int n = rs_valid_peer(fd) ? poll(&p, 1, ROTATE_READY_MS) : -1;
    if (n != 1 || !(p.revents & POLLIN) || recv(fd, &status, 1, MSG_TRUNC) != 1 ||
        status != 'R' || p.revents != POLLIN) {
        close(fd);
        errno = n == 0 ? ETIMEDOUT : status == 'F' ? EIO : ECONNABORTED;
        return false;
    }
    *guard = (struct rs_guard){fd, true};
    return true;
}

static inline bool rs_held(const struct rs_guard *guard)
{
    struct pollfd p = {guard->fd, POLLIN, 0};
    return !guard->connected || poll(&p, 1, 0) == 0;
}

static inline bool rs_start(struct rs_game *game) { return rs_start_at(game, &rs_diatom); }
static inline void rs_end(struct rs_game *game) { rs_end_at(game, &rs_diatom); }
static inline bool rs_prepare(struct rs_guard *guard) { return rs_prepare_at(guard, &rs_diatom); }
