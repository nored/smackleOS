/* SPDX-License-Identifier: MIT */
/* Test the Linux socket and lock path without device access or a power action.
 * The only files are in a private, freshly created working directory. */
#define _GNU_SOURCE
#define ROTATE_SLEEP_FIXTURE
#include "rotate-sleep.h"
#include "rotate-port-sleep.h"
#include "rotate-sleep-notice.h"
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <sys/wait.h>

enum scenario { OK, REFUSAL, LOST, TIMEOUT };

static bool client(enum scenario mode, const struct rs_endpoint *ep)
{
    struct rs_guard guard = {-1, false};
    bool ok = rs_prepare_at(&guard, ep);
    if (!ok) return (mode == REFUSAL && errno == EIO) ||
                    (mode == TIMEOUT && errno == ETIMEDOUT);
    if (!guard.connected) { close(guard.fd); return false; }
    if (mode == LOST) {
        /* Let the mock game know the R was received before it drops us. */
        if (send(guard.fd, "X", 1, MSG_NOSIGNAL) != 1) return false;
        struct pollfd p = {guard.fd, POLLIN, 0};
        if (poll(&p, 1, 2000) != 1) return false;
    }
    bool pass = (mode == OK && rs_held(&guard)) || (mode == LOST && !rs_held(&guard));
    close(guard.fd);
    return pass;
}

static bool exercise_at(enum scenario mode, const struct rs_endpoint *ep)
{
    struct rs_game game;
    if (!rs_start_at(&game, ep)) return false;
    pid_t pid = fork();
    if (pid == 0) {
        close(game.lock);
        close(game.listener);
        _exit(client(mode, ep) ? 0 : 1);
    }
    if (pid < 0) { rs_end_at(&game, ep); return false; }
    bool ok = false;
    struct pollfd p = {game.listener, POLLIN, 0};
    int peer = poll(&p, 1, 2000) == 1 ? rs_peer(game.listener) : -1;
    if (peer >= 0) {
        if (mode == TIMEOUT) {
            /* Deliberately leave this socket open without acknowledging. */
            struct pollfd idle = {peer, POLLIN, 0};
            ok = poll(&idle, 1, ROTATE_READY_MS + 1500) == 1;
            close(peer);
        } else {
            rs_park(peer, mode != REFUSAL);
            ok = true;
        }
    }
    int status;
    bool ended = waitpid(pid, &status, 0) == pid && WIFEXITED(status) && WEXITSTATUS(status) == 0;
    rs_end_at(&game, ep);
    return ok && ended;
}

static bool exercise(enum scenario mode) { return exercise_at(mode, &rs_diatom); }

static bool media_check(void)
{
    struct rs_game late;
    struct rs_guard game, media;
    if (!rs_prepare(&game) || game.connected) return false;
    bool ok = rs_prepare_at(&media, &rs_media) && !media.connected;
    if (ok) {
        ok = !rs_start_at(&late, &rs_media);
        close(media.fd);
    }
    ok = ok && exercise_at(OK, &rs_media) && exercise_at(REFUSAL, &rs_media) &&
         exercise_at(LOST, &rs_media) && rs_held(&game);
    close(game.fd);
    return ok;
}

static bool idle(void)
{
    struct rs_guard guard;
    if (!rs_prepare(&guard)) return false;
    int second = rs_lock();
    bool ok = !guard.connected && rs_held(&guard) && second >= 0 &&
              flock(second, LOCK_EX | LOCK_NB) < 0 && errno == EWOULDBLOCK;
    close(guard.fd);
    if (second >= 0) {
        if (flock(second, LOCK_EX | LOCK_NB)) ok = false;
        close(second);
    }
    return ok;
}

static bool notices(void)
{
    long long now = rotate_notice_ms();
    if (now < 0 || rotate_sleep_take()) return false;
    for (const char *c = "UGDSWM"; *c; ++c) {
        struct stat st;
        if (!rotate_sleep_post(*c, now) || stat(ROTATE_NOTICE, &st) ||
            (st.st_mode & 0777) != 0600 || rotate_sleep_take() != *c ||
            rotate_sleep_take()) return false;
    }
    return rotate_sleep_post('U', now) && rotate_sleep_post('G', now) &&
           rotate_sleep_take() == 'G' && rotate_sleep_post('?', now) && !rotate_sleep_take() &&
           rotate_sleep_post('W', now + 60000) && !rotate_sleep_take() &&
           rotate_sleep_post('S', now - ROTATE_NOTICE_AGE_MS - 1) && !rotate_sleep_take();
}

/* Only files in the private fixture directory. A separate child
 * acknowledges a freeze after observing the worker's request. */
static bool attribute(const char *file, const char *value)
{
    FILE *f = fopen("attribute.new", "w");
    if (!f) return false;
    bool ok = fputs(value, f) >= 0;
    return !fclose(f) && ok && !rename("attribute.new", file);
}

static bool standalone(bool lost)
{
    struct rp_guard guard = {-1, 0};
    if (!attribute(RP_FREEZE, "0\n") || !attribute(RP_EVENTS, "populated 0\nfrozen 0\n") ||
        !rp_prepare(&guard, false) || guard.child ||
        !attribute(RP_EVENTS, "populated 1\nfrozen 0\n") || rp_prepare(&guard, true)) return false;
    pid_t pid = fork();
    if (pid < 0) return false;
    if (!pid) {
        for (int i = 0; i < 1000; ++i) {
            if (rp_read(RP_FREEZE, "1\n"))
                _exit(attribute(RP_EVENTS, "populated 1\nfrozen 1\n") ? 0 : 1);
            usleep(1000);
        }
        _exit(1);
    }
    bool ready = rp_prepare(&guard, false) && guard.child > 0 && rp_held(&guard);
    int status;
    bool ack = waitpid(pid, &status, 0) == pid && WIFEXITED(status) && !WEXITSTATUS(status);
    if (ready && lost) {
        /* Only the private fixture worker, never a PID from a file. */
        ready = kill(guard.child, SIGKILL) == 0;
        struct pollfd poller = {guard.fd, POLLIN, 0};
        ready = ready && poll(&poller, 1, 1000) == 1 && !rp_held(&guard);
    }
    /* Model the kernel's thaw acknowledgement separately from the
     * request bit. Do not retain a copy of the service end of the socket. */
    pid_t thaw = fork();
    if (!thaw) {
        if (guard.fd >= 0) close(guard.fd);
        for (int i = 0; i < 1000; ++i) {
            if (rp_read(RP_FREEZE, "0\n"))
                _exit(attribute(RP_EVENTS, "populated 1\nfrozen 0\n") ? 0 : 1);
            usleep(1000);
        }
        _exit(1);
    }
    bool thawed = rp_release(&guard);
    if (thaw < 0 || waitpid(thaw, &status, 0) != thaw ||
        !WIFEXITED(status) || WEXITSTATUS(status)) return false;
    return ready && ack && thawed && rp_read(RP_FREEZE, "0\n");
}

static bool standalone_timeout(void)
{
    struct rp_guard guard = {-1, 0};
    if (!attribute(RP_EVENTS, "populated 1\nfrozen 0\n")) return false;
    bool refused = !rp_prepare(&guard, false) && guard.child > 0;
    return rp_release(&guard) && refused && rp_read(RP_FREEZE, "0\n");
}

int main(void)
{
    if (!geteuid()) return 2;
    char dir[] = "/tmp/rotate-sleep.XXXXXX";
    if (!mkdtemp(dir) || chdir(dir)) return 2;
    alarm(20);
    bool ok = notices() && idle() && exercise(OK) && exercise(REFUSAL) &&
              exercise(LOST) && exercise(TIMEOUT) && idle() &&
              media_check() && standalone(false) && standalone(true) && standalone_timeout();
    alarm(0);
    unlink(RP_EVENTS);
    unlink(RP_FREEZE);
    unlink("attribute.new");
    unlink(ROTATE_NOTICE);
    unlink(ROTATE_MEDIA_SOCKET);
    unlink(ROTATE_MEDIA_LOCK);
    unlink(ROTATE_GAME_SOCKET);
    unlink(ROTATE_GAME_LOCK);
    if (chdir("/") || rmdir(dir)) return 2;
    puts(ok ? "PASS game sleep handshake" : "FAIL game sleep handshake");
    return ok ? 0 : 1;
}
