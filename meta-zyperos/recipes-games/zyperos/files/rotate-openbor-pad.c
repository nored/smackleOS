/* SPDX-License-Identifier: MIT */
/* Keep Linux input macros out of the engine's keyboard namespace. */
#include "rotate-pulse.h"

int rotate_openbor_pad(const char *path)
{
    if (!path) return 0;
    int fd = open(path, O_RDONLY | O_NONBLOCK | O_CLOEXEC | O_NOFOLLOW);
    if (fd < 0) return 0;
    int onboard = rotate_node(fd) == ROTATE_PAD;
    close(fd);
    return onboard;
}

void rotate_openbor_stop(void) { rotate_pulse(0); }
void rotate_openbor_pulse(int msec) { rotate_pulse(msec > 0 ? (unsigned)msec : 0); }
