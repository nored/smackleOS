/* SPDX-License-Identifier: MIT */
/* The boot picture, from /init until the launcher draws. It starts in the
 * initramfs and survives switch_root, so it keeps /dev open instead of using
 * paths. Text consoles stay in graphics mode afterwards. SIGTERM or no
 * launcher after 45 seconds brings the text back. */
#define _GNU_SOURCE
#include <errno.h>
#include <fcntl.h>
#include <linux/fb.h>
#include <linux/kd.h>
#include <signal.h>
#include <stdio.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>
#include "rotate-logo.h"

static volatile sig_atomic_t text;
static void on_term(int sig) { (void)sig; text = 1; }

static void nap(long ms)
{
    struct timespec t = {0, ms * 1000000L};
    nanosleep(&t, NULL);
}

int main(void)
{
    struct fb_var_screeninfo var;
    struct fb_fix_screeninfo fix;
    struct sigaction act = {.sa_handler = on_term};
    struct stat seen;
    int fb = -1, frame, dot;

    sigaction(SIGTERM, &act, NULL);
    int dev = open("/dev", O_PATH | O_DIRECTORY | O_CLOEXEC);
    int tty = open("/dev/tty0", O_RDWR | O_NOCTTY | O_CLOEXEC);
    if (dev < 0 || tty < 0) { perror("rotate-splash"); return 1; }
    for (int i = 0; i < 100 && fb < 0 && !text; i++) {
        fb = openat(dev, "fb0", O_RDWR | O_CLOEXEC);
        if (fb < 0) nap(20);
    }
    if (fb < 0 || ioctl(fb, FBIOGET_VSCREENINFO, &var) || ioctl(fb, FBIOGET_FSCREENINFO, &fix) ||
        var.xres != ROTATE_LOGO_EDGE || var.yres != ROTATE_LOGO_EDGE || var.bits_per_pixel != 32) {
        fprintf(stderr, "rotate-splash: no 720x720 display\n");
        return 1;
    }
    size_t size = (size_t)fix.line_length * var.yres;
    unsigned int *pix = mmap(NULL, size, PROT_READ | PROT_WRITE, MAP_SHARED, fb, 0);
    if (pix == MAP_FAILED || ioctl(tty, KDSETMODE, KD_GRAPHICS)) { perror("rotate-splash"); return 1; }
    int stride = fix.line_length / 4;
    memset(pix, 0, size);
    rotate_logo(pix, stride);
    for (frame = 0; frame < 45000 / 80 && !text; frame++) {
        /* The session leaves this mark right before it starts the launcher. */
        if (!fstatat(dev, ".rotate-splash-stop", &seen, AT_SYMLINK_NOFOLLOW)) return 0;
        for (dot = 0; dot < ROTATE_LOGO_DOTS; dot++) {
            int age = (frame + ROTATE_LOGO_DOTS - dot) % ROTATE_LOGO_DOTS;
            /* Only the head, its tail and the dot the tail just left change. */
            if (age <= 5) rotate_logo_dot(pix, stride, dot, age >= 5 ? 70 : 255 - 45 * age);
        }
        nap(80);
    }
    ioctl(tty, KDSETMODE, KD_TEXT);
    return 0;
}
