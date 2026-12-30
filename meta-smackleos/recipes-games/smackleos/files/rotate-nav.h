/* SPDX-License-Identifier: MIT */
#pragma once
#include "rotate-gamepad.h"

/* plat_key uses IE_SRC_KEYS. The GPIO scanner uses IE_SRC_PAD, so
 * releasing one cannot release the other's button. */
static inline void rg_navigation(const struct rg_pad *p, unsigned *previous, in_state *st)
{
    static const in_button button[RG_BUTTONS] = {
        IN_ACCEPT, IN_Y, IN_SELECT, IN_START, IN_UP, IN_DOWN, IN_LEFT, IN_RIGHT,
        IN_BACK, IN_X, IN_L1, IN_R1, IN_L2, IN_R2, IN_L3, IN_R3
    };
    unsigned change = *previous ^ p->current.nav;
    for (int i = 0; i < RG_BUTTONS; ++i) {
        unsigned b = RG_BIT(i);
        if (change & b) plat_key(st,button[i],(p->current.nav & b) != 0);
        else if ((p->nav_pressed & b) && !(p->current.nav & b)) {
            plat_key(st,button[i],true);
            plat_key(st,button[i],false);
        }
    }
    *previous = p->current.nav;
}
