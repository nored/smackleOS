// SPDX-License-Identifier: MIT
#include "rotate-pulse.h"

/* SDL's Linux evdev backend enumerates key bits from BTN_JOYSTICK up,
 * then lower codes. Only accept the exact 16-button board layout. */
int flycast_rotate_pad(const char *path, int buttons)
{
    if (!path || buttons != 16)
        return 0;
    int fd = open(path, O_RDONLY | O_NONBLOCK | O_CLOEXEC | O_NOFOLLOW);
    if (fd < 0)
        return 0;
    int match = rotate_node(fd) == ROTATE_PAD;
    close(fd);
    return match;
}

void flycast_rotate_pulse(unsigned int msec) { rotate_pulse(msec); }
