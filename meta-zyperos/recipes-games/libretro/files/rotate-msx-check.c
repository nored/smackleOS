/* SPDX-License-Identifier: MIT */
/* Private G4 fixture. The image task supplies a fresh scratch directory per test. */
#include <dlfcn.h>
#include <stdarg.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "libretro.h"

#define CHECK(x) do { if (!(x)) { fprintf(stderr, "blueMSX failed at %d: %s\n", __LINE__, #x); exit(1); } } while (0)
#define BIND(name) __typeof__(&retro_##name) name = dlsym(handle, "retro_" #name); CHECK(name)

static const char *expected;
static unsigned selected, missing, frames, polls;

static void logger(enum retro_log_level level, const char *fmt, ...)
{
    char line[512];
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(line, sizeof line, fmt, ap);
    va_end(ap);
    if (level == RETRO_LOG_ERROR && strstr(line, "Missing machine firmware in Bios/Machines for MSX2+."))
        ++missing;
    if (strstr(line, "falling back to")) {
        CHECK(expected && strstr(line, expected));
        ++selected;
    }
}

static bool environment(unsigned cmd, void *arg)
{
    switch (cmd) {
    case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY:
    case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY:
        *(const char **)arg = ".";
        return true;
    case RETRO_ENVIRONMENT_GET_LOG_INTERFACE:
        ((struct retro_log_callback *)arg)->log = logger;
        return true;
    case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT:
        return *(enum retro_pixel_format *)arg == RETRO_PIXEL_FORMAT_RGB565;
    case RETRO_ENVIRONMENT_GET_VARIABLE: {
        struct retro_variable *var = arg;
        if (!strcmp(var->key, "bluemsx_msxtype") || !strcmp(var->key, "bluemsx_cartmapper"))
            var->value = "Auto";
        else if (!strcmp(var->key, "bluemsx_rtc_source"))
            var->value = "fixed epoch";
        else return false;
        return true;
    }
    default:
        return false;
    }
}

static void video(const void *data, unsigned w, unsigned h, size_t pitch)
{
    CHECK(data && w && h && pitch >= 2 * w);
    ++frames;
}

static void poll(void) { ++polls; }
static int16_t input(unsigned p, unsigned d, unsigned i, unsigned id)
{
    (void)p; (void)d; (void)i; (void)id;
    return 0;
}

int main(int argc, char **argv)
{
    CHECK(argc == 3);
    const char *mode = argv[2];
    if (!strcmp(mode, "rom")) expected = "'MSX2+ - C-BIOS'";
    else if (!strcmp(mode, "mx1")) expected = "'MSX - C-BIOS'";
    else if (!strcmp(mode, "mx2")) expected = "'MSX2 - C-BIOS'";
    else CHECK(!strcmp(mode, "dsk") || !strcmp(mode, "cas") || !strcmp(mode, "missing"));

    /* A 16 KiB test cartridge with an AB header and a loop at 0x4010.
     * Disk and tape must fail at firmware selection before media access. */
    unsigned char cart[16384] = { 'A', 'B', 0x10, 0x40, [16] = 0xc3, 0x10, 0x40 };
    char path[32];
    snprintf(path, sizeof path, "./fixture.%s", !strcmp(mode, "missing") ? "rom" : mode);
    FILE *f = fopen(path, "wbx");
    CHECK(f && fwrite(cart, 1, sizeof cart, f) == sizeof cart && !fclose(f));

    void *handle = dlopen(argv[1], RTLD_NOW | RTLD_LOCAL);
    CHECK(handle);
    BIND(set_environment);
    BIND(set_video_refresh);
    BIND(set_input_poll);
    BIND(set_input_state);
    BIND(init);
    BIND(load_game);
    BIND(run);
    BIND(unload_game);
    BIND(deinit);
    set_environment(environment);
    set_video_refresh(video);
    set_input_poll(poll);
    set_input_state(input);
    init();
    struct retro_game_info game = { .path = path };
    if (expected) {
        CHECK(load_game(&game));
        CHECK(selected == 1 && !missing);
        for (int i = 0; i < 4; ++i) run();
        CHECK(frames == 4 && polls == 4);
        unload_game();
    } else {
        CHECK(!load_game(&game));
        CHECK(!selected && missing == 1);
    }
    deinit();
    printf("PASS blueMSX %s\n", mode);
    return 0;
}
