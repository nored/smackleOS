/* SPDX-License-Identifier: MIT */
/* Run once per library in a fresh process. Match diatom/src/core.c bind_core. */
#include <dlfcn.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <libretro.h>

/* Diatom passes intact archives to arcade cores. Check the
 * formats handed to each core and the path/buffer ABI. */
static int content_info(void *handle, const char *path)
{
    static const struct {
        const char *file, *name, *version, *exts;
        bool fullpath, archive;
    } specs[] = {
        { "fbneo_libretro.so", "FinalBurn Neo", "v1.0.0.03 261103 GITda14132", "zip|7z", true, true },
        { "mame2003_plus_libretro.so", "MAME 2003-Plus", " 91f2f15", "zip", true, true },
        { "bluemsx_libretro.so", "blueMSX", "git e3086eb", "rom|mx1|mx2|dsk|cas", true, false },
        { "opera_libretro.so", "Opera", "1.0.0 370d9a2", "iso|chd|cue", true, false },
        { "gw_libretro.so", "Game & Watch", "1.6.3", "mgw", false, false },
        { "snes9x2010_libretro.so", "Snes9x 2010", "1.52.4 fe690dd", "sfc|smc", false, false },
        { "genesis_plus_gx_libretro.so", "Genesis Plus GX", "v1.7.4 b9c2316", "sg|sms|md|gen|bin|smd|gg", true, false },
    };
    const char *file = strrchr(path, '/');
    file = file ? file + 1 : path;
    for (size_t i = 0; i < sizeof specs / sizeof *specs; ++i) {
        if (strcmp(file, specs[i].file)) continue;
        struct retro_system_info info = {0};
        void (*get_info)(struct retro_system_info *) = dlsym(handle, "retro_get_system_info");
        if (!get_info) return 0;
        get_info(&info);
        if (!info.library_name || strcmp(info.library_name, specs[i].name) ||
            !info.library_version || strcmp(info.library_version, specs[i].version) ||
            info.need_fullpath != specs[i].fullpath || info.block_extract != specs[i].archive ||
            !info.valid_extensions) return 0;
        for (const char *ext = specs[i].exts; *ext; ) {
            size_t len = strcspn(ext, "|");
            const char *p = info.valid_extensions;
            while (*p) {
                size_t n = strcspn(p, "|");
                if (n == len && !memcmp(p, ext, n)) break;
                p += n;
                if (*p) ++p;
            }
            if (!*p) return 0;
            ext += len;
            if (*ext) ++ext;
        }
    }
    return 1;
}

int main(int argc, char **argv)
{
    static const char *const required[] = {
        "retro_set_environment", "retro_set_video_refresh", "retro_set_audio_sample",
        "retro_set_audio_sample_batch", "retro_set_input_poll", "retro_set_input_state",
        "retro_set_controller_port_device", "retro_init", "retro_deinit",
        "retro_get_system_info", "retro_get_system_av_info", "retro_load_game",
        "retro_unload_game", "retro_run", "retro_reset", "retro_serialize_size",
        "retro_serialize", "retro_unserialize", "retro_get_memory_data", "retro_get_memory_size"
    };
    if (argc != 2) return 2;
    void *handle = dlopen(argv[1], RTLD_NOW | RTLD_LOCAL);
    if (!handle) {
        fprintf(stderr, "%s: %s\n", argv[1], dlerror());
        return EXIT_FAILURE;
    }
    for (size_t i = 0; i < sizeof required / sizeof *required; i++) {
        if (!dlsym(handle, required[i])) {
            fprintf(stderr, "%s: missing %s\n", argv[1], required[i]);
            return EXIT_FAILURE;
        }
    }
    unsigned (*version)(void) = dlsym(handle, "retro_api_version");
    if (!version || version() != 1) {
        fprintf(stderr, "%s: incompatible libretro API\n", argv[1]);
        return EXIT_FAILURE;
    }
    if (!content_info(handle, argv[1])) {
        fprintf(stderr, "%s: unexpected core identity, format or content loading mode\n", argv[1]);
        return EXIT_FAILURE;
    }
    printf("%s: libretro API 1, all mandatory exports available\n", argv[1]);
    return EXIT_SUCCESS;
}
