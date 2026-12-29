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
#define ROTATE_LOGO_POSES
#include "rotate-logo.h"

/* The head's moves, a line a picture: the pose, cells above its place, and
 * how many ticks of 60 ms it stays. */
#define POSE(p) p, sizeof(p)
static const struct {
    const unsigned char *pose;
    unsigned int size;
    int up, ticks;
} move[] = {
    {POSE(rotate_head), 0, 8},
    {POSE(rotate_head_blink), 0, 2},
    {POSE(rotate_head), 0, 5},
    /* an ear */
    {POSE(rotate_head_ears_1), 0, 1}, {POSE(rotate_head_ears_2), 0, 2}, {POSE(rotate_head_ears_1), 0, 1},
    {POSE(rotate_head), 0, 4},
    /* a hop */
    {POSE(rotate_head), -1, 1}, {POSE(rotate_head), 3, 1}, {POSE(rotate_head), 5, 2}, {POSE(rotate_head), 3, 1},
    {POSE(rotate_head_blink), -1, 2}, {POSE(rotate_head), 0, 3},
    /* a pant */
    {POSE(rotate_head_happy), 0, 3}, {POSE(rotate_head_happy), 1, 3},
    {POSE(rotate_head_happy), 0, 3}, {POSE(rotate_head_happy), 1, 3},
    {POSE(rotate_head_happy), 0, 3}, {POSE(rotate_head_happy), 1, 3},
};
enum { MOVES = sizeof(move) / sizeof(move[0]), TICK_MS = 60, HOP = 5 * rotate_head_cell,
       HEAD_W = rotate_head_w * rotate_head_cell, HEAD_H = 41 * rotate_head_cell + HOP };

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
    int fb = -1, tick, at = 0, left;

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
    left = move[0].ticks;
    for (tick = 0; tick < 45000 / TICK_MS && !text; tick++) {
        /* The session leaves this mark right before it starts the launcher. */
        if (!fstatat(dev, ".rotate-splash-stop", &seen, AT_SYMLINK_NOFOLLOW)) return 0;
        if (left-- == 0) {
            /* Drawn apart and copied, so no half picture shows. */
            static unsigned int head[HEAD_H * HEAD_W];

            at = (at + 1) % MOVES;
            left = move[at].ticks - 1;
            memset(head, 0, sizeof(head));
            rotate_logo_cells(head, HEAD_W, move[at].pose, move[at].size, 0, HOP - move[at].up * rotate_head_cell,
                              rotate_head_w, rotate_head_cell);
            for (int y = 0; y < HEAD_H; y++)
                memcpy(pix + (rotate_head_y - HOP + y) * stride + rotate_head_x, head + y * HEAD_W, HEAD_W * sizeof(*head));
        }
        nap(TICK_MS);
    }
    ioctl(tty, KDSETMODE, KD_TEXT);
    return 0;
}
