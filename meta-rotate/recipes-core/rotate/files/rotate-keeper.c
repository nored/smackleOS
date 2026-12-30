// SPDX-License-Identifier: MIT
// Start in the initramfs. Inherit both open watchdogs across the exec on SD.
#define _GNU_SOURCE
#include <errno.h>
#include <fcntl.h>
#include <linux/watchdog.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>

static volatile sig_atomic_t transfer;

// Same contract as smackleOS wdog.c and plastron's hwdog. The launcher
// removes this file on handoff. Ports and startup have no heartbeat.
#define BEAT_PATH "/run/smackleos-heartbeat"
#define BEAT_SECONDS 150
struct heartbeat {
    dev_t device;
    ino_t inode;
    time_t since;
    char value[11];
    int watching;
};

static int stalled(struct heartbeat *state, time_t now, dev_t device,
                   ino_t inode, const char *beat)
{
    if (!beat) {
        state->watching = 0;
        return 0;
    }
    if (!state->watching || state->device != device || state->inode != inode ||
        memcmp(state->value, beat, sizeof(state->value))) {
        state->watching = 1;
        state->device = device;
        state->inode = inode;
        state->since = now;
        memcpy(state->value, beat, sizeof(state->value));
    }
    return now - state->since >= BEAT_SECONDS;
}

static int launcher_stalled(struct heartbeat *state)
{
    struct timespec now;
    struct stat info;
    char beat[12];
    int fd = open(BEAT_PATH, O_RDONLY | O_CLOEXEC | O_NOFOLLOW | O_NONBLOCK);
    int valid = fd >= 0 && !fstat(fd, &info) && S_ISREG(info.st_mode) &&
        info.st_uid == 0 && !(info.st_mode & 0022) &&
        read(fd, beat, sizeof(beat)) == 11 && beat[10] == '\n';
    if (fd >= 0)
        close(fd);
    for (int i = 0; valid && i < 10; ++i)
        valid = beat[i] >= '0' && beat[i] <= '9';
    // CLOCK_MONOTONIC excludes sleep. A missing, truncated, or unreadable
    // heartbeat gives no evidence that the launcher is stuck.
    if (!valid || clock_gettime(CLOCK_MONOTONIC, &now))
        return stalled(state, 0, 0, 0, NULL);
    return stalled(state, now.tv_sec, info.st_dev, info.st_ino, beat);
}

static void report_stall(void)
{
    int fd = open("/dev/kmsg", O_WRONLY | O_CLOEXEC | O_NONBLOCK);
    if (fd >= 0) {
        dprintf(fd, "<3>rotate-keeper: launcher heartbeat unchanged for %ds, watchdog expiry pending\n", BEAT_SECONDS);
        close(fd);
    }
    // Log blocked tasks to pstore. Hold both descriptors open and let
    // the hardware time out, even if the kernel diagnostic itself stalls.
    fd = open("/proc/sysrq-trigger", O_WRONLY | O_CLOEXEC);
    if (fd >= 0) {
        ssize_t result = write(fd, "w", 1);
        (void)result;
        close(fd);
    }
    for (;;)
        pause();
}

// The G4 test is entirely synthetic. It cannot reach a watchdog device.
static int check_heartbeat(void)
{
    struct heartbeat h = {0};
    const char *a = "0000000001\n", *b = "0000000002\n";
    return stalled(&h, 0, 0, 0, NULL) ||
           stalled(&h, 1000, 1, 2, a) ||
           stalled(&h, 1149, 1, 2, a) ||
           stalled(&h, 1150, 1, 2, b) ||
           stalled(&h, 1299, 1, 2, b) ||
           !stalled(&h, 1300, 1, 2, b) ||
           stalled(&h, 1301, 0, 0, NULL) ||
           stalled(&h, 3600, 1, 2, b) ||
           stalled(&h, 3750, 1, 3, b) ||
           !stalled(&h, 3900, 1, 3, b);
}

static void pivot(int sig)
{
    (void)sig;
    transfer = 1;
}

static void die(const char *what)
{
    perror(what);
    _exit(1);
}

static void publish(const char *name)
{
    int fd = open(name, O_CREAT | O_EXCL | O_WRONLY | O_CLOEXEC, 0644);
    if (fd < 0 || dprintf(fd, "%ld\n", (long)getpid()) < 0 || close(fd))
        die("rotate-keeper: publish");
}

static void feed(int fd)
{
    int ret;
    do {
        ret = ioctl(fd, WDIOC_KEEPALIVE, 0);
    } while (ret < 0 && errno == EINTR);
    if (ret < 0)
        die("rotate-keeper: keepalive");
}

static int identify(int fd)
{
    struct watchdog_info info = {0};
    int timeout = 0;
    if (ioctl(fd, WDIOC_GETSUPPORT, &info) || ioctl(fd, WDIOC_GETTIMEOUT, &timeout))
        die("rotate-keeper: watchdog information");
    info.identity[sizeof(info.identity) - 1] = 0;
    int mask = 0;
    if (!strcmp((const char *)info.identity, "Spreadtrum Watchdog Timer"))
        mask = 1;
    if (!strcmp((const char *)info.identity, "Spreadtrum SC27xx PMIC Watchdog"))
        mask = 2;
    if (!mask || timeout < 6) {
        fprintf(stderr, "rotate-keeper: unexpected device or timeout\n");
        _exit(1);
    }
    fprintf(stderr, "rotate-keeper: watchdog type %d timeout %ds\n", mask, timeout);
    return mask;
}

int main(int argc, char **argv)
{
    int wd[2] = {-1, -1}, mask = 0;
    if (argc == 2 && !strcmp(argv[1], "--check-heartbeat"))
        return check_heartbeat();
    if (argc == 2 && !strcmp(argv[1], "--early")) {
        struct sigaction action = {.sa_handler = pivot};
        sigemptyset(&action.sa_mask);
        if (sigaction(SIGUSR1, &action, NULL))
            die("rotate-keeper: sigaction");
        // Both drivers are built in. Pet the first while the other probes.
        for (int attempt = 0; mask != 3; ++attempt) {
            for (int i = 0; i < 2; i++) {
                if (wd[i] < 0) {
                    const char *path = i ? "/dev/watchdog1" : "/dev/watchdog0";
                    wd[i] = open(path, O_WRONLY);
                    if (wd[i] < 0) {
                        if (errno == ENOENT || errno == ENODEV)
                            continue;
                        die("rotate-keeper: open");
                    }
                    mask |= identify(wd[i]);
                }
                feed(wd[i]);
            }
            if (mask == 3)
                break;
            if (attempt >= 199) {
                fprintf(stderr, "rotate-keeper: missing AP or PMIC watchdog\n");
                return 1;
            }
            usleep(100000);
        }
        publish("/dev/.rotate-early.pid");
        while (!transfer) {
            feed(wd[0]);
            feed(wd[1]);
            if (!transfer)
                usleep(100000);
        }
        char a[16], b[16];
        snprintf(a, sizeof(a), "%d", wd[0]);
        snprintf(b, sizeof(b), "%d", wd[1]);
        feed(wd[0]);
        feed(wd[1]);
        if (chdir("/newroot") || chroot(".") || chdir("/"))
            die("rotate-keeper: chroot");
        execl("/usr/sbin/rotate-keeper", "rotate-keeper", "--inherit", a, b, (char *)NULL);
        die("rotate-keeper: exec");
    }
    if (argc != 4 || strcmp(argv[1], "--inherit") || getuid() != 0)
        return 2;
    for (int i = 0; i < 2; ++i) {
        char *end;
        long fd = strtol(argv[i + 2], &end, 10);
        if (*end || fd < 3 || fd > 65535)
            return 2;
        wd[i] = (int)fd;
        mask |= identify(wd[i]);
        feed(wd[i]);
    }
    if (mask != 3)
        return 1;
    publish("/dev/.rotate-keeper.pid");
    struct heartbeat health = {0};
    // No shell forks, SD writes or wake timers. The kernel stops both
    // counters in suspend and restarts them before userspace thaws.
    for (;;) {
        sleep(2);
        if (launcher_stalled(&health))
            report_stall();
        feed(wd[0]);
        feed(wd[1]);
    }
}
