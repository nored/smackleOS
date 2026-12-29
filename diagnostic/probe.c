// SPDX-License-Identifier: MIT
// RAM-only PID 1. No command interpreter, network, storage mounts or login.
#define _GNU_SOURCE
#include <fcntl.h>
#include <glob.h>
#include <linux/watchdog.h>
#include <signal.h>
#include <stdio.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/mount.h>
#include <sys/wait.h>
#include <termios.h>
#include <unistd.h>
#include "rotate-evdev.h"

// Snapshot native GPIO keys only. Never open a keyboard for event capture.
static void buttons(FILE *out)
{
    unsigned seen = 0;
    glob_t paths = {0};
    glob("/dev/input/event*", 0, NULL, &paths);
    for (size_t i = 0; i < paths.gl_pathc; ++i) {
        int fd = open(paths.gl_pathv[i], O_RDONLY | O_NONBLOCK);
        if (fd < 0) continue;
        int type = rotate_node(fd);
        unsigned char key[KEY_MAX/8+1] = {0}, sw[SW_MAX/8+1] = {0};
        if (type >= 0 && ioctl(fd, EVIOCGKEY(sizeof key), key) >= 0) {
            fprintf(out, "buttons %s", type == ROTATE_PAD ? "pad" : "system");
            for (int k = 0; k <= KEY_MAX; k++)
                if (ROTATE_HAS(key,k)) fprintf(out, " %d", k);
            if (type == ROTATE_SYSTEM && ioctl(fd, EVIOCGSW(sizeof sw), sw) >= 0)
                fprintf(out, " lid=%d", !!ROTATE_HAS(sw,SW_LID));
            fputc('\n', out);
            seen |= 1U << type;
        }
        close(fd);
    }
    globfree(&paths);
    if (!(seen & (1U << ROTATE_PAD))) fputs("buttons pad unavailable\n",out);
    if (!(seen & (1U << ROTATE_SYSTEM))) fputs("buttons system unavailable\n",out);
}

static void report(FILE *out, const char *key, const char *pattern)
{
    glob_t paths = {0};
    unsigned ok = 0;
    glob(pattern, GLOB_NOSORT, NULL, &paths);
    for (size_t i = 0; i < paths.gl_pathc; ++i) {
        char buf[192];
        int fd = open(paths.gl_pathv[i], O_RDONLY | O_NONBLOCK);
        if (fd < 0) continue;
        ssize_t n = read(fd, buf, sizeof(buf)-1);
        close(fd);
        if (n <= 0) continue;
        buf[n] = 0;
        buf[strcspn(buf, "\r\n")] = 0;
        for (char *p = buf; *p; ++p)
            if ((unsigned char)*p < 32 || (unsigned char)*p > 126) *p = '?';
        fprintf(out, "%s %s %s\n", key, paths.gl_pathv[i], buf);
        ++ok;
    }
    globfree(&paths);
    if (!ok) fprintf(out, "%s unavailable\n", key);
}

static void reply(FILE *out, const char *cmd)
{
    fputs("RGSD/1\n", out);
    if (!strcmp(cmd, "status")) {
        report(out,"kernel","/proc/sys/kernel/osrelease");
        report(out,"board","/sys/firmware/devicetree/base/model");
        report(out,"uptime","/proc/uptime");
        report(out,"media","/sys/class/block/mmcblk[0-9]/device/type");
        report(out,"emmc-dt","/sys/firmware/devicetree/base/soc/apb@70000000/mmc@1400000/status");
        report(out,"usb","/sys/class/udc/*/state");
        report(out,"watchdog","/sys/class/watchdog/*/state");
        report(out,"cpu","/sys/devices/system/cpu/online");
        report(out,"governor","/sys/devices/system/cpu/cpufreq/policy*/scaling_governor");
        report(out,"gpu","/sys/class/devfreq/*/cur_freq");
        report(out,"panel","/sys/class/drm/card*-DSI-*/status");
        report(out,"backlight","/sys/class/backlight/*/actual_brightness");
        report(out,"sound","/sys/class/sound/card*/id");
        report(out,"input","/sys/class/input/event*/device/name");
        report(out,"wifi","/sys/class/net/wlan*/operstate");
        report(out,"sleep","/sys/power/mem_sleep");
        report(out,"pm-dt","/sys/firmware/devicetree/base/soc/pmsys@800000/status");
        report(out,"battery","/sys/class/power_supply/*/capacity");
        report(out,"charge","/sys/class/power_supply/*/status");
        report(out,"thermal","/sys/class/thermal/thermal_zone*/temp");
    } else if (!strcmp(cmd, "buttons")) {
        buttons(out);
    } else if (strcmp(cmd, "ping")) {
        fputs("error unsupported\n", out);
    }
    fputs("END\n", out);
    fflush(out);
}

static int virtual_board(void)
{
    const char expected[] = "linux,dummy-virt";
    char name[sizeof(expected)+1];
    int fd = open("/sys/firmware/devicetree/base/compatible", O_RDONLY);
    if (fd < 0) return 0;
    ssize_t n = read(fd, name, sizeof(name));
    close(fd);
    return n == sizeof(expected) && !memcmp(name, expected, sizeof(expected));
}

static void serve(int vm)
{
    int fd = open(vm ? "/dev/ttyAMA0" : "/dev/ttyGS0", O_RDWR | O_NOCTTY | O_NONBLOCK);
    struct termios t;
    if (fd < 0 || tcgetattr(fd, &t)) _exit(1);
    cfmakeraw(&t);
    t.c_cflag |= CLOCAL | CREAD;
    if (tcsetattr(fd, TCSANOW, &t) || fcntl(fd, F_SETFL, 0)) _exit(1);
    FILE *out = fdopen(fd, "w");
    if (!out) _exit(1);
    if (vm) dprintf(fd, "RGSD VM READY\n");
    char c, line[16];
    size_t n = 0;
    while (read(fd, &c, 1) == 1) {
        if (c == '\n') {
            if (n && n < sizeof(line)) {
                line[n] = 0;
                alarm(8);
                reply(out, line);
                alarm(0);
                if (ferror(out)) break;
            }
            n = 0;
        } else if (n < sizeof(line)) {
            if (c < 'a' || c > 'z') n = sizeof(line);
            else line[n++] = c;
        }
    }
    _exit(0);
}

int main(int argc, char **argv)
{
    if (getpid() != 1) {
        if (argc != 2) return 2;
        reply(stdout, argv[1]);
        return 0;
    }
    if (mount("proc","/proc","proc",0,NULL) ||
        mount("sysfs","/sys","sysfs",0,NULL) ||
        mount("devtmpfs","/dev","devtmpfs",0,NULL)) return 1;
    int log = open("/dev/console", O_WRONLY | O_NOCTTY);
    if (log >= 0) dprintf(log, "\nRGSD/1   Linux in RAM   USB diagnostics\n");
    int wd[2] = {-1,-1};
    int vm = virtual_board();
    pid_t serial = -1;
    for (;;) {
        for (int i = 0; i < 2; i++) {
            if (wd[i] < 0) wd[i] = open(i ? "/dev/watchdog1" : "/dev/watchdog0", O_WRONLY);
            if (wd[i] >= 0 && ioctl(wd[i], WDIOC_KEEPALIVE, 0) < 0 && log >= 0)
                dprintf(log,"watchdog%d feed failed\n",i);
        }
        if (serial < 0 || waitpid(serial, NULL, WNOHANG) == serial) {
            serial = fork();
            if (!serial) {
                for (int i = 0; i < 2; i++) if (wd[i] >= 0) close(wd[i]);
                serve(vm);
            }
        }
        sleep(1);
    }
}
