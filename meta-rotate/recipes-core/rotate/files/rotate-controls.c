/* SPDX-License-Identifier: MIT */
/* Inspect only the two board controllers. Never grab an input device or
 * print arbitrary keystrokes, device paths, identifiers or serial numbers. */
#include "rotate-evdev.h"
#include <errno.h>
#include <fcntl.h>
#include <glob.h>
#include <linux/input.h>
#include <poll.h>
#include <stdio.h>
#include <string.h>
#include <sys/ioctl.h>
#include <time.h>
#include <unistd.h>

enum { PAD = ROTATE_PAD, SYSTEM = ROTATE_SYSTEM };
struct control {
    const char *name;
    int node, type, code;
    unsigned releases;
    int held;
};
#define KEY(node, code) {#code, node, EV_KEY, code, 0, 0}
static struct control controls[] = {
    KEY(PAD, BTN_DPAD_UP), KEY(PAD, BTN_DPAD_DOWN),
    KEY(PAD, BTN_DPAD_LEFT), KEY(PAD, BTN_DPAD_RIGHT),
    KEY(PAD, BTN_SOUTH), KEY(PAD, BTN_EAST), KEY(PAD, BTN_NORTH), KEY(PAD, BTN_WEST),
    KEY(PAD, BTN_TL), KEY(PAD, BTN_TR), KEY(PAD, BTN_TL2), KEY(PAD, BTN_TR2),
    KEY(PAD, BTN_START), KEY(PAD, BTN_SELECT), KEY(PAD, BTN_MODE), KEY(PAD, BTN_THUMBR),
    KEY(SYSTEM, KEY_VOLUMEUP), KEY(SYSTEM, KEY_VOLUMEDOWN), KEY(SYSTEM, KEY_POWER),
    {"SW_LID", SYSTEM, EV_SW, SW_LID, 0, 0}
};
#define COUNT (sizeof controls / sizeof *controls)
#define HAS(bits,code) ((bits)[(code)/8] & (1u << ((code)%8)))

static int discover(struct pollfd nodes[2])
{
    int error = 0;
    glob_t files = {0};
    glob("/dev/input/event*", 0, NULL, &files);
    for (size_t i = 0; i < files.gl_pathc; ++i) {
        int fd = open(files.gl_pathv[i], O_RDONLY | O_NONBLOCK | O_CLOEXEC);
        if (fd < 0) continue;
        int node = rotate_node(fd);
        int clock = CLOCK_BOOTTIME;
        if (node < 0) { close(fd); continue; }
        if (nodes[node].fd >= 0) {
            fprintf(stderr, "Ambiguous controller. Disconnect external controllers.\n");
            close(fd);
            error = 1;
            continue;
        }
        if (ioctl(fd, EVIOCSCLOCKID, &clock) < 0) error = 1;
        nodes[node].fd = fd;
    }
    globfree(&files);
    if (nodes[0].fd < 0 || nodes[1].fd < 0) {
        fprintf(stderr, "Board pad or system controller unavailable. Check evdev access.\n");
        return 1;
    }
    return error;
}

static long now_ms(void)
{
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return ts.tv_sec * 1000L + ts.tv_nsec / 1000000;
}

static int neutral(struct pollfd nodes[2])
{
    unsigned char keys[2][KEY_MAX/8+1] = {{0}}, sw[SW_MAX/8+1] = {0};
    for (int i = 0; i < 2; i++)
        if (ioctl(nodes[i].fd, EVIOCGKEY(sizeof keys[i]), keys[i]) < 0) return 0;
    if (ioctl(nodes[SYSTEM].fd, EVIOCGSW(sizeof sw), sw) < 0) return 0;
    for (size_t i = 0; i < COUNT; i++) {
        struct control *c = controls + i;
        if (HAS((c->type == EV_KEY ? keys[c->node] : sw), c->code)) {
            fprintf(stderr, "Expected released or open: %s\n", c->name);
            return 0;
        }
    }
    return 1;
}

static long counter(const char *path)
{
    FILE *f = fopen(path, "r");
    long n;
    if (!f) return -1;
    if (fscanf(f, "%ld", &n) != 1) n = -1;
    fclose(f);
    return n;
}

/* Log only allowlisted controls. The kernel counters and the two clocks
 * provide a cross-check on suspend residency, including failed attempts. */
static int sample(const char *name, int value, long long event_us)
{
    struct timespec boot;
    clock_gettime(CLOCK_BOOTTIME, &boot);
    long long read_us = (long long)boot.tv_sec * 1000000 + boot.tv_nsec / 1000;
    long long slept_ms = read_us / 1000 - now_ms();
    long ok = counter("/sys/power/suspend_stats/success");
    long fail = counter("/sys/power/suspend_stats/fail");
    if (ok < 0 || fail < 0) return -1;
    if (printf("%lld,%s,%d,%lld,%lld,%ld,%ld\n",event_us,name,value,read_us,slept_ms,ok,fail) < 0)
        return -1;
    return fflush(stdout);
}

int main(int argc, char **argv)
{
    struct pollfd nodes[] = {{-1, POLLIN, 0}, {-1, POLLIN, 0}};
    int accept = argc == 2 && !strcmp(argv[1], "--accept");
    int chords = argc == 2 && !strcmp(argv[1], "--chords");
    if (argc != 1 && !accept && !chords && (argc != 2 || strcmp(argv[1], "--exercise"))) return 2;
    if (discover(nodes)) return 1;
    fprintf(stderr, "19 board keys and SW_LID advertised\n");
    if (argc == 1) return 0;
    if (!neutral(nodes) || rotate_test_active() || access("/run/rotate-tap-off", F_OK) == 0) {
        fprintf(stderr, "Exit the UI button test, release keys, open swivel and select Hold for shutdown.\n");
        return 1;
    }
    puts("event_us,control,value,read_us,slept_ms,success,fail");
    if (sample("BEGIN",0,0)) return 1;
    const unsigned goal = accept ? 20 : 1;
    unsigned edges = 0;
    size_t index = 0;
    if (accept) fprintf(stderr, "20 cycles per control. Start with %s\n", controls[0].name);
    else if (chords) fprintf(stderr, "Follow the chord sequence in controls.md\n");
    else fprintf(stderr, "Tap each key. Wake with power, close and reopen the swivel. Avoid holds.\n");
    long deadline = now_ms() + 120000;
    struct rotate_reader reader = {0};
    int complete = 0;
    while (!complete) {
        long left = deadline - now_ms();
        if (left <= 0) break;
        int result = poll(nodes, 2, (int)left);
        if (result < 0 && errno == EINTR) continue;
        if (result <= 0) break;
        for (int n = 0; n < 2; ++n)
            if (nodes[n].revents & (POLLERR | POLLHUP | POLLNVAL)) return 1;
        struct input_event ev;
        int n;
        while ((n = rotate_next(&reader,nodes[0].fd,nodes[1].fd,&ev)) >= 0) {
            if (ev.type == EV_SYN && ev.code == SYN_DROPPED) {
                fprintf(stderr, "Dropped input records. Repeat this run.\n");
                return 1;
            }
            if (ev.type != EV_KEY && ev.type != EV_SW) continue;
            for (size_t i = 0; i < COUNT; ++i) {
                struct control *c = controls + i;
                if (c->node != n || c->type != ev.type || c->code != ev.code) continue;
                long long us = (long long)ev.input_event_sec * 1000000 + ev.input_event_usec;
                if (sample(c->name,ev.value,us)) return 1;
                if ((ev.value != 0 && ev.value != 1) || c->held == ev.value ||
                    (accept && i != index)) {
                    fprintf(stderr, "Unexpected edge at %s\n", c->name);
                    return 1;
                }
                c->held = ev.value;
                if (!ev.value) c->releases++;
                edges++;
                deadline = now_ms() + 120000;
                if (accept && c->releases == goal && ++index < COUNT)
                    fprintf(stderr, "Next: %s\n",controls[index].name);
            }
        }
        complete = chords ? edges >= 44 : 1;
        for (size_t i = 0; i < COUNT; ++i)
            if ((!chords && controls[i].releases < goal) || controls[i].held) complete = 0;
    }
    if (!complete || (chords && edges != 44) || !neutral(nodes)) return 1;
    /* Give the kernel time to publish the final suspend result after
     * thaw. Fail on bounce or another press during this interval. */
    if (poll(nodes,2,500) != 0 || !neutral(nodes)) return 1;
    if (accept) {
        char mode[128];
        FILE *f = fopen("/sys/power/mem_sleep", "r");
        if (!f || !fgets(mode,sizeof mode,f) || !strstr(mode,"[deep]")) return 1;
        fclose(f);
    }
    if (sample("END",0,0)) return 1;
    return 0;
}
