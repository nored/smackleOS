/* SPDX-License-Identifier: GPL-3.0-only */
#define PKDEV_LEVELS_H "device/rgrotate_levels.h"
#define PKDEV_JACK 0
#include "device/rotate-battery.h"
#define PKDEV_ROTATE_BATTERY 1
#include "pkdev_pixel2.c"
bool pkdev_battery(int *pct, bool *charging) { return rotate_battery(pct, charging); }
int pkdev_battery_mv(void) { return rotate_battery_mv(); }
