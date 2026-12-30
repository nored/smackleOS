/* SPDX-License-Identifier: MIT */
/* Inspect the installed core's own option table. No ROM, BIOS or video. */
#include <dlfcn.h>
#include <stdio.h>
#include <string.h>
#include <libretro.h>

static int seen;
static const struct retro_core_options_v2 *options;

static bool environment(unsigned cmd, void *data)
{
    if (!data) return false;
    switch (cmd) {
    case RETRO_ENVIRONMENT_GET_CORE_OPTIONS_VERSION:
        *(unsigned *)data = 2;
        return true;
    case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_V2_INTL:
        options = ((const struct retro_core_options_v2_intl *)data)->us;
        ++seen;
        return true;
    case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_V2:
        options = data;
        ++seen;
        return true;
    default:
        return false;
    }
}

static int offered(const char *key, const char *value, int require_default)
{
    unsigned matches = 0;
    for (const struct retro_core_option_v2_definition *p = options->definitions; p->key; ++p) {
        if (strcmp(p->key, key)) continue;
        if (require_default && (!p->default_value || strcmp(p->default_value, value))) return 0;
        for (size_t i = 0; i < RETRO_NUM_CORE_OPTION_VALUES_MAX && p->values[i].value; ++i)
            if (!strcmp(p->values[i].value, value)) ++matches;
    }
    return matches == 1;
}

static int accepts(const char *list, const char *ext)
{
    while (list && *list) {
        size_t n = strcspn(list, "|");
        if (strlen(ext) == n && !memcmp(list, ext, n)) return 1;
        list += n;
        if (*list) ++list;
    }
    return 0;
}

int main(int argc, char **argv)
{
    if (argc != 2) return 2;
    void *handle = dlopen(argv[1], RTLD_NOW | RTLD_LOCAL);
    if (!handle) return 1;
    void (*set_env)(retro_environment_t) = dlsym(handle, "retro_set_environment");
    void (*get_info)(struct retro_system_info *) = dlsym(handle, "retro_get_system_info");
    struct retro_system_info info = {0};
    if (!set_env || !get_info) return 1;
    get_info(&info);
    if (!info.library_name || strcmp(info.library_name, "PicoDrive") ||
        !info.library_version || strcmp(info.library_version, "2.05-1890c29") ||
        !info.need_fullpath) return 1;
    const char *extensions[] = {"cue", "chd", "iso", "m3u", "32x", NULL};
    for (unsigned i = 0; extensions[i]; ++i)
        if (!accepts(info.valid_extensions, extensions[i])) return 1;
    set_env(environment);
    if (seen != 1 || !options || !options->definitions ||
        !offered("picodrive_drc", "enabled", 1) ||
        !offered("picodrive_input1", "6 button pad", 0) ||
        !offered("picodrive_input2", "6 button pad", 0) ||
        !offered("picodrive_frameskip", "auto", 0) ||
        !offered("picodrive_aspect", "CRT", 0)) return 1;
    puts("PASS PicoDrive 32X and Sega CD options");
    return 0;
}
