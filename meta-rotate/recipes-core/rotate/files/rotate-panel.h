/* SPDX-License-Identifier: MIT */
#pragma once
#include <stdlib.h>
#include <stdio.h>
#include <string.h>

#define ROTATE_EDGE 720
#define ROTATE_TOP 4095

/* rotate-session supplies the verified primary index to SDL, Diatom
 * and portkeys. Never turn arbitrary environment text into a path. */
static inline int rotate_card_index(void)
{
    const char *s = getenv("SDL_KMSDRM_DEVICE_INDEX");
    if (!s || !*s || strlen(s) > 2 || strspn(s, "0123456789") != strlen(s)) return -1;
    return atoi(s);
}
static inline const char *rotate_card_path(void)
{
    static char path[32];
    int i = rotate_card_index();
    if (i < 0) return "";
    if (!path[0]) snprintf(path, sizeof path, "/dev/dri/card%d", i);
    return path;
}

/* Mesa may expose a software GLES implementation even through KMSDRM. */
static inline int rotate_g52(const unsigned char *renderer)
{
    const char *s = (const char *)renderer;
    return s && strstr(s, "Mali") && strstr(s, "G52") && strstr(s, "Panfrost");
}
