/* SPDX-License-Identifier: MIT */
#pragma once
#include <dirent.h>
#include <fcntl.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>

/* USB audio is not necessarily card 1, device 0. Only select a playback
 * character device on a USB audio card. Never use text supplied by a USB
 * device as a PCM name, ALSA configuration or shell input. */
struct rotate_dac {
    unsigned card, device, key;
};
#define ROTATE_DAC_NAME 32

static inline bool rotate_pcm_numbers(const char *node, unsigned *card, unsigned *device)
{
    char canonical[32];
    if (sscanf(node,"pcmC%2uD%2up",card,device) != 2 || *card >= 32 || *device >= 32)
        return false;
    snprintf(canonical,sizeof canonical,"pcmC%uD%up",*card,*device);
    return !strcmp(node,canonical);
}

static inline void rotate_dac_offer(struct rotate_dac *best, unsigned card, unsigned device,
                                    bool usb, const struct stat *st)
{
    if (!usb || !S_ISCHR(st->st_mode)) return;
    if (best->key && (best->card < card || (best->card == card && best->device <= device)))
        return;
    /* All processes opening this devtmpfs incarnation use one dmix.
     * Newly enumerated devices must not join an old disconnected mix.
     * Leave headroom for ALSA's card/device offset and the playback UID. */
    uint32_t generation = (uint32_t)st->st_ino * 2654435761u;
    generation ^= (uint32_t)st->st_ctim.tv_sec * 65537u;
    generation ^= (uint32_t)st->st_ctim.tv_nsec;
    best->card = card;
    best->device = device;
    best->key = 0x10000000u | (generation & 0x0fffffffu);
}

static inline bool rotate_dac_name(const struct rotate_dac *dac, char out[ROTATE_DAC_NAME])
{
    out[0] = '\0';
    if (!dac->key) return false;
    int n = snprintf(out,ROTATE_DAC_NAME,"usb:%u,%u,%u",dac->card,dac->device,dac->key);
    return n > 0 && n < ROTATE_DAC_NAME;
}

static inline bool rotate_dac_find(char out[ROTATE_DAC_NAME])
{
    struct rotate_dac best = {0,0,0};
    DIR *dir = opendir("/dev/snd");
    if (dir) {
        struct dirent *entry;
        while ((entry = readdir(dir))) {
            unsigned c, d;
            struct stat st;
            char id[64];
            if (!rotate_pcm_numbers(entry->d_name,&c,&d)) continue;
            snprintf(id,sizeof id,"/proc/asound/card%u/usbid",c);
            if (access(id,F_OK)) continue;
            snprintf(id,sizeof id,"/dev/snd/controlC%u",c);
            if (access(id,R_OK) || fstatat(dirfd(dir),entry->d_name,&st,AT_SYMLINK_NOFOLLOW)) continue;
            rotate_dac_offer(&best,c,d,true,&st);
        }
        closedir(dir);
    }
    return rotate_dac_name(&best,out);
}

/* A paused process may still remember a previous USB incarnation. */
static inline bool rotate_dac_current(const char *name)
{
    char actual[ROTATE_DAC_NAME];
    return !name || strncmp(name,"usb:",4) ||
           (rotate_dac_find(actual) && !strcmp(name,actual));
}
