/* SPDX-License-Identifier: MPL-2.0 */
/* Share the KMS/GBM renderer and evdev stack, leave DVFS to UMS512. */
#define RK_PORT "rgrotate"
#include "../../src/device/rgrotate_input.h"
#define RK_KEYS ROTATE_KEYS
#define RK_STICKS 0
#define RK_JACK 0
#define RK_DMC 0
#define RK_KERNEL_DVFS 1
#define RK_POWER { .n = 0 }
#define RK_BRIGHT_LADDER ROTATE_LADDER
#include "../../src/device/rotate-gain.h"
#define RK_GAIN_CTL ROTATE_GAIN_NAME
#define RK_GAIN_RAW_MAX ROTATE_GAIN_MAX
#define RK_LEVELS 1
#define SPK_ATT_TOP 0
#define SPK_ATT_BOTTOM ROTATE_GAIN_MAX
#define HP_ATT_TOP 0
#define HP_ATT_BOTTOM ROTATE_GAIN_MAX
#include "../../src/device/rgrotate_thermal.h"
#define RK_HUD_ZONE_A "cputop0-thermal"
#define RK_HUD_ZONE_B "gpu-thermal"
#define RK_HUD_BATTERY "/sys/class/power_supply/sc27xx-fgu/capacity"
#include "../../src/device/rotate-panel.h"
#include "pixel2.c"
_Static_assert(GAIN_LEVELS == ROTATE_VOLUME_STEPS,"Diatom volume scale");
