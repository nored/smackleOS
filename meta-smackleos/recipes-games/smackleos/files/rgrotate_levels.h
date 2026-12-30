/* SPDX-License-Identifier: GPL-3.0-only */
#pragma once
#include "rgrotate_input.h"
#include "rotate-gain.h"
#define VOL_MAX ROTATE_VOLUME_STEPS
#define BRIGHT_MAX 11
#define BACKLIGHT "/sys/class/backlight/backlight/brightness"
#define GAIN_CTL ROTATE_GAIN_NAME
static const unsigned short bright_ladder[] = ROTATE_LADDER;
static inline int px2_gain_raw(int level, int jack)
{
    (void)jack;
    return rotate_gain(level);
}
