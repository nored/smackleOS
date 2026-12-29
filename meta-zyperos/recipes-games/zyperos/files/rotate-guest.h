/* SPDX-License-Identifier: MIT */
#pragma once
#include "rotate-gamepad.h"
#include "diatom_port.h"
#include "libretro.h"

/* Match the launcher tags, including systems which share a core with a
 * single-player handheld. Player 0 always keeps the onboard controls. */
static inline bool rg_multiplayer(const char *tag, int ports)
{
    static const char *const systems[] = {
        "A2600", "COLECO", "A5200", "VECTREX", "SG1000", "NES", "MSX2",
        "A7800", "SMS", "MD", "PCE", "NEOGEO", "SFC", "SEGACD", "3DO",
        "32X", "SATURN", "PS1", "NEOCD", "TIC80", "ARCADE", "MAME",
        "N64", "DC", "NAOMI", "AW"
    };
    if (ports == 1) return false;
    for (size_t i = 0; tag && i < sizeof systems / sizeof *systems; ++i)
        if (!strcmp(tag,systems[i])) return true;
    return false;
}

static inline bool rg_available(bool network, bool same)
{
    return !network && !same;
}

static inline unsigned rg_canonical(unsigned mask)
{
    static const unsigned map[RG_BUTTONS] = {
        DIATOM_BTN_B, DIATOM_BTN_Y, DIATOM_BTN_SELECT, DIATOM_BTN_START,
        DIATOM_BTN_UP, DIATOM_BTN_DOWN, DIATOM_BTN_LEFT, DIATOM_BTN_RIGHT,
        DIATOM_BTN_A, DIATOM_BTN_X, DIATOM_BTN_L1, DIATOM_BTN_R1,
        DIATOM_BTN_L2, DIATOM_BTN_R2, DIATOM_BTN_L3, DIATOM_BTN_R3
    };
    unsigned out = 0;
    for (int i = 0; i < RG_BUTTONS; ++i)
        if (mask & RG_BIT(i)) out |= DIATOM_BIT(map[i]);
    return out;
}

static inline int16_t rg_analog(const struct rg_frame *f, unsigned index, unsigned id)
{
    if (index == RETRO_DEVICE_INDEX_ANALOG_BUTTON) {
        if (id == RG_L2 || id == RG_R2) return f->trigger[id-RG_L2];
        return id < RG_BUTTONS && (f->pad & RG_BIT(id)) ? 32767 : 0;
    }
    return index <= RETRO_DEVICE_INDEX_ANALOG_RIGHT && id <= RETRO_DEVICE_ID_ANALOG_Y
        ? f->axis[index*2+id] : 0;
}

static inline int16_t rg_player_two(const struct rg_pad *pad, unsigned device,
                                    unsigned index, unsigned id, bool digital)
{
    if (device == RETRO_DEVICE_ANALOG) return rg_analog(&pad->current,index,id);
    if (device != RETRO_DEVICE_JOYPAD || index) return 0;
    unsigned mask = digital ? pad->current.nav | pad->nav_pressed : pad->current.pad | pad->pressed;
    if (id == RETRO_DEVICE_ID_JOYPAD_MASK) return (int16_t)mask;
    return id < RG_BUTTONS && ((mask >> id) & 1u);
}
