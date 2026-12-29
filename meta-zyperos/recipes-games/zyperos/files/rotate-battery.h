/* SPDX-License-Identifier: GPL-3.0-only */
#pragma once
#include <errno.h>
#include <limits.h>
#include <stdbool.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define ROTATE_FGU "/sys/class/power_supply/sc27xx-fgu"
#define ROTATE_CHARGER "/sys/class/power_supply/aw32257-0"
/* Software save threshold from the board's voltage-min-design-microvolt.
 * Nothing in userspace changes the PMIC's charge or shutdown limits. */
#define ROTATE_EMPTY_MV 3410

static inline bool rotate_gauge_int(const char *path, int *out)
{
    FILE *f = fopen(path, "re");
    if (!f) return false;
    char buf[40], *end;
    bool ok = fgets(buf, sizeof buf, f) != NULL;
    fclose(f);
    if (!ok) return false;
    errno = 0;
    long v = strtol(buf, &end, 10);
    if (errno || end == buf || (*end && strcmp(end, "\n")) ||
        v < INT_MIN || v > INT_MAX) return false;
    *out = (int)v;
    return true;
}

/* Full counts as connected. AW32257 reports online even on a fault,
 * which the FGU forwards as Unknown. A fault cannot hold off shutdown. */
static inline bool rotate_cable(bool *online, bool *full)
{
    int v;
    bool known = rotate_gauge_int(ROTATE_CHARGER "/online", &v) && (v == 0 || v == 1);
    *online = known && v == 1;
    if (full) *full = false;
    if (known && !*online) return true;
    FILE *f = fopen(ROTATE_FGU "/status", "re");
    if (!f) {
        *online = false;
        return false;
    }
    char text[32] = {0};
    if (fgets(text, sizeof text, f)) text[strcspn(text, "\n")] = 0;
    fclose(f);
    bool done = !strcmp(text, "Full");
    if (full) *full = done;
    *online = done || !strcmp(text, "Charging");
    return *online || !strcmp(text, "Not charging") || !strcmp(text, "Discharging") ||
           !strcmp(text, "Unknown");
}

static inline bool rotate_pack_current(int *ua)
{
    return rotate_gauge_int(ROTATE_FGU "/current_avg", ua) ||
           rotate_gauge_int(ROTATE_FGU "/current_now", ua);
}

static inline bool rotate_battery(int *pct, bool *online)
{
    int v;
    if (online) *online = false;
    bool cable = online && rotate_cable(online, NULL);
    if (!pct) return cable;
    if (!rotate_gauge_int(ROTATE_FGU "/capacity", &v) || v < 0 || v > 100)
        return false;
    *pct = v;
    /* Combined samples drive the five-second low-battery rule. An
     * underpowered source can be attached while the pack drains. */
    if (online && *online && rotate_pack_current(&v) && v < 0)
        *online = false;
    return true;
}

static inline int rotate_battery_mv(void)
{
    int uv;
    if (!rotate_gauge_int(ROTATE_FGU "/voltage_avg", &uv) &&
        !rotate_gauge_int(ROTATE_FGU "/voltage_now", &uv)) return 0;
    return uv > 0 ? uv / 1000 : 0;
}
