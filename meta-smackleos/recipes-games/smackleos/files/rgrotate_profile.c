/* SPDX-License-Identifier: GPL-3.0-only */
#include "profile.h"
#include "../sidelights.h"
#include "rotate-battery.h"
#include "rgrotate_thermal.h"
#include "rgrotate_input.h"
#define KEY(b, label, cap) { IN_##b, label, DEV_CAP_##cap, DEV_ICON_NONE, 0 }
static const dev_button buttons[] = {
    KEY(UP,"UP",DPAD), KEY(DOWN,"DOWN",DPAD), KEY(LEFT,"LEFT",DPAD), KEY(RIGHT,"RIGHT",DPAD),
    KEY(ACCEPT,"A",ROUND), KEY(BACK,"B",ROUND), KEY(X,"X",ROUND), KEY(Y,"Y",ROUND),
    KEY(L1,"L1",SHOULDER), KEY(R1,"R1",SHOULDER), KEY(L2,"L2",SHOULDER), KEY(R2,"R2",SHOULDER),
    KEY(SELECT,"SELECT",PILL), KEY(START,"START",PILL), KEY(MENU,"MENU",ROUND), KEY(R3,"FN",ROUND),
    KEY(VOLUP,"VOL+",PILL), KEY(VOLDN,"VOL-",PILL), KEY(POWER,"POWER",PILL),
};
/* Starting points from the pinned ZyperOS core profiles. Use native
 * rendering and explicit pacing. Device measurements are still required. */
static const dev_default defaults[] = {
    /* Match both Sega shelves' X, Y, Z and Mode labels. Per-game overrides
     * remain available for titles that require the older controller. */
    { "coreopt..pokedaisy_panel", "720x720" },
    { "coreopt.SEGACD.picodrive_input1", "6 button pad" },
    { "coreopt.SEGACD.picodrive_input2", "6 button pad" },
    { "coreopt.32X.picodrive_input1", "6 button pad" },
    { "coreopt.32X.picodrive_input2", "6 button pad" },
    { "coreopt.32X.picodrive_drc", "enabled" },
    { "coreopt.N64.mupen64plus-pak1", "rumble" },
    { "coreopt.N64.parallel-n64-pak1", "rumble" },
    { "coreopt.N64.parallel-n64-cpucore", "dynamic_recompiler" },
    { "coreopt.N64.parallel-n64-framerate", "fullspeed" },
    { "coreopt.N64.parallel-n64-screensize", "320x240" },
    { "coreopt.PSP.ppsspp_backend", "opengl" },
    { "coreopt.PSP.ppsspp_cpu_core", "JIT" },
    { "coreopt.PSP.ppsspp_fast_memory", "enabled" },
    { "coreopt.PSP.ppsspp_internal_resolution", "480x272" },
    { "coreopt.PSP.ppsspp_auto_frameskip", "disabled" },
    { "coreopt.PSP.ppsspp_frameskip", "disabled" },
    { "coreopt.PSP.ppsspp_frame_duplication", "disabled" },
    { "coreopt.PSP.ppsspp_gpu_hardware_transform", "enabled" },
    { "coreopt.PSP.ppsspp_software_skinning", "enabled" },
    { "coreopt.PSP.ppsspp_lazy_texture_caching", "enabled" },
    { "coreopt.PSP.ppsspp_spline_quality", "Low" },
    { "coreopt.PSP.ppsspp_skip_gpu_readbacks", "enabled" },
    { "coreopt.PSP.ppsspp_texture_anisotropic_filtering", "disabled" },
    { "coreopt.PSP.ppsspp_texture_scaling_level", "disabled" },
    { "coreopt.DOOM.prboom-rumble", "enabled" },
    /* The DualShock turns analog on L1+R1+SELECT by default, which a game's
     * own buttons can press. There are no sticks here and no L3. */
    { "coreopt.PS1.pcsx_rearmed_analog_combo", "l3+r3" },
    /* 3DO sound on a thread of its own, as on the Pixel 2 */
    { "coreopt..opera_dsp_threaded", "enabled" },
    { NULL, NULL },
};
const device_profile device_profile_rgrotate = {
    .id = "rgrotate", .name = "Anbernic RG Rotate", .short_name = "RG Rotate",
    .kernel = "beebono", .userdata = "rgrotate", .boot_label = "RGROTATE_BT",
    .screen = {.panel_w = 720, .panel_h = 720, .aspect_w = 1, .aspect_h = 1},
    .chords = {.bright = DEV_BRIGHT_MENU_VOL, .menu_on_release = true, .home_chord = true,
               .lr2_taps = true, .battery_chord = true},
    .input = ROTATE_INPUT, .buttons = buttons, .n_buttons = sizeof buttons / sizeof buttons[0],
    .thermal_zones = rotate_zones, .batt_empty_mv = ROTATE_EMPTY_MV,
    .no_charge_limit = true, .side_lights = LIGHTS_ALL,
    .coreopts = defaults, .rumble = true, .gpu_shaders = true, .gpu_frames = true, .card_slots = 1, .wifi = DEV_WIFI_BUILTIN,
    .bluetooth = true, .player2 = true, .link_wifi = true, .link_cable = true,
    .usb_shared_port = true, .usb_port = {.host_demand = true},
};
