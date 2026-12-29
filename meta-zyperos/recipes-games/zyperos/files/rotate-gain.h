/* SPDX-License-Identifier: MIT */
#pragma once
#define ROTATE_GAIN_NAME "Rotate Playback Volume"
#define ROTATE_GAIN_MAX 255
#define ROTATE_VOLUME_STEPS 20

/* Match the rounding of Diatom's ladder_window_raw, which steps down
 * from the top of the control. ALSA softvol has 256 positions. */
static inline int rotate_gain(int level)
{
    if (level <= 0) return 0;
    if (level >= ROTATE_VOLUME_STEPS) return ROTATE_GAIN_MAX;
    int attenuation = ((ROTATE_VOLUME_STEPS-level)*ROTATE_GAIN_MAX +
                       ROTATE_VOLUME_STEPS/2) / ROTATE_VOLUME_STEPS;
    return ROTATE_GAIN_MAX - attenuation;
}
