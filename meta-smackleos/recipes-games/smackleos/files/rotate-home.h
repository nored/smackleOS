/* SPDX-License-Identifier: GPL-3.0-only */
#pragma once
#include "pkkeys.h"
#include "zychord.h"

/* While portkeys has EVIOCGRAB, smacklehome cannot observe the physical keys.
 * Use pkkeys' ordered MENU state (including the selected stand-in) and
 * the same ten-second rescue rule as smacklehome. Track the physical pad even
 * before grabbing it so the two observers never split a hold. */
typedef struct {
    zyrescue rescue;
    bool blocked;
} rotate_home;

static inline void rotate_home_reset(rotate_home *h, bool blocked)
{
    zyrescue_init(&h->rescue);
    h->blocked = blocked;
}

static inline void rotate_home_event(rotate_home *h, const dev_input *input,
                                     int code, int value, long now)
{
    if (value != 0 && value != 1) return;
    zyrescue_key(&h->rescue, dev_button_of_code(input, code), value != 0, now);
    if (!h->rescue.held) h->blocked = false;
}

static inline bool rotate_home_idle(const rotate_home *h, const pkkeys *keys)
{
    return !h->blocked && !h->rescue.held && !keys->nwaiting &&
           !keys->menu_held && !keys->start_held && !keys->sel_wait;
}

/* Return milliseconds until Home, -1 if disarmed. Do not fire over a
 * queued release. The caller polls again immediately for deferred keys. */
static inline int rotate_home_wait(const rotate_home *h, const pkkeys *keys, int64_t event_ms)
{
    if (h->blocked || keys->nwaiting) return -1;
    int held = pkkeys_home_hold(keys, event_ms);
    return held < 0 ? -1 : HOME_HOLD_MS - held;
}
