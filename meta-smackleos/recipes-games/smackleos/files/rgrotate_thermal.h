/* SPDX-License-Identifier: MIT */
#pragma once
#include <stddef.h>
/* The UMS512 CPU clusters, individual cores and GPU. Other devices may
 * have registered their own sensors ahead of these. */
#define ROTATE_ZONE_SCAN 32
static const char *const rotate_zones[] = {
    "cputop0-thermal", "cputop1-thermal", "gpu-thermal",
    "ank0-thermal", "ank1-thermal", "ank2-thermal", "ank3-thermal",
    "ank4-thermal", "ank5-thermal", "prometheus6-thermal", "prometheus7-thermal",
    NULL
};
