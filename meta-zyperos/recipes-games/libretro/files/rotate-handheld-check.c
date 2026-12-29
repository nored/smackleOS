/* SPDX-License-Identifier: MIT */
/* Headless libretro integration probes. All input is generated here. */
#include <dlfcn.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "libretro.h"

#define CHECK(x) do { if (!(x)) { fprintf(stderr, "line %d failed: %s\n", __LINE__, #x); exit(1); } } while (0)
#define API(X) X(init) X(deinit) X(api_version) X(set_environment) X(set_video_refresh) \
    X(set_audio_sample) X(set_audio_sample_batch) X(set_input_poll) X(set_input_state) \
    X(load_game) X(unload_game) X(reset) X(run) X(serialize_size) X(serialize) X(unserialize) \
    X(get_memory_data) X(get_memory_size) X(get_system_info) X(get_system_av_info)
#define FIELD(name) __typeof__(&retro_##name) name;
static struct { API(FIELD) } core;
static unsigned frames;
static size_t samples;
static bool pressed, rgb565, tic80, xrgb8888;
static unsigned button = RETRO_DEVICE_ID_JOYPAD_B;
static const char *folder;

static bool environment(unsigned cmd, void *arg)
{
    switch (cmd) {
    case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY:
    case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY:
        *(const char **)arg = folder;
        return true;
    case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT:
        rgb565 = *(enum retro_pixel_format *)arg == RETRO_PIXEL_FORMAT_RGB565;
        xrgb8888 = *(enum retro_pixel_format *)arg == RETRO_PIXEL_FORMAT_XRGB8888;
        return tic80 ? xrgb8888 : rgb565;
    default:
        return false;
    }
}

static unsigned opera_options, opera_loaded;
static bool opera_without_disc;

static void opera_log(enum retro_log_level level, const char *fmt, ...)
{
    if (level == RETRO_LOG_INFO && strstr(fmt, "loaded built-in BIOS ROM"))
        ++opera_loaded;
}

static bool opera_environment(unsigned cmd, void *arg)
{
    switch (cmd) {
    case RETRO_ENVIRONMENT_GET_LOG_INTERFACE:
        ((struct retro_log_callback *)arg)->log = opera_log;
        return true;
    case RETRO_ENVIRONMENT_SET_SUPPORT_NO_GAME:
        opera_without_disc = *(bool *)arg;
        return true;
    case RETRO_ENVIRONMENT_GET_CORE_OPTIONS_VERSION:
        *(unsigned *)arg = 2;
        return true;
    case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_V2_INTL: {
        const struct retro_core_options_v2 *us = ((struct retro_core_options_v2_intl *)arg)->us;
        CHECK(us && us->definitions);
        for (const struct retro_core_option_v2_definition *p = us->definitions; p->key; ++p) {
            if (strcmp(p->key, "opera_bios")) continue;
            CHECK(p->default_value && !strcmp(p->default_value, "opera-boot-internal"));
            CHECK(p->values[0].value && !strcmp(p->values[0].value, p->default_value));
            CHECK(!p->values[1].value);
            ++opera_options;
        }
        return true;
    }
    default:
        return environment(cmd, arg);
    }
}

static void video(const void *p, unsigned w, unsigned h, size_t pitch)
{
    if (p && w && h && pitch >= 2 * w) ++frames;
}

static size_t batch(const int16_t *p, size_t count)
{
    CHECK(p || !count);
    samples += count;
    return count;
}

static void audio(int16_t l, int16_t r) { (void)l; (void)r; ++samples; }
static void poll_input(void) {}
static int16_t input(unsigned port, unsigned device, unsigned index, unsigned id)
{
    return !port && device == RETRO_DEVICE_JOYPAD && !index &&
           id == button && pressed;
}

static void load(const struct retro_game_info *game)
{
    struct retro_system_av_info av = {0};
    CHECK(core.load_game(game));
    core.get_system_av_info(&av);
    CHECK((tic80 ? xrgb8888 : rgb565) && av.geometry.base_width && av.geometry.base_height);
    if (tic80) CHECK(av.timing.fps == 60 && av.timing.sample_rate == 44100);
    CHECK(av.timing.fps > 58 && av.timing.fps < 61 && av.timing.sample_rate > 0);
    frames = 0;
    samples = 0;
}

static void run(unsigned count)
{
    for (unsigned i = 0; i < count; ++i) core.run();
}

struct tic_probe {
    const char *path;
    const unsigned char *data;
    size_t size;
    unsigned language;
};
#include "tic-probes.h"

static void tic_carts(void)
{
    static const unsigned pad[] = {
        RETRO_DEVICE_ID_JOYPAD_UP, RETRO_DEVICE_ID_JOYPAD_DOWN,
        RETRO_DEVICE_ID_JOYPAD_LEFT, RETRO_DEVICE_ID_JOYPAD_RIGHT,
        RETRO_DEVICE_ID_JOYPAD_B, RETRO_DEVICE_ID_JOYPAD_A,
        RETRO_DEVICE_ID_JOYPAD_Y, RETRO_DEVICE_ID_JOYPAD_X
    };
    _Static_assert(sizeof tic_probes / sizeof *tic_probes == 11, "missing TIC runtime");
    for (size_t i = 0; i < sizeof tic_probes / sizeof *tic_probes; ++i) {
        const struct tic_probe *p = tic_probes + i;
        struct retro_game_info game = { .path = p->path, .data = p->data, .size = p->size };
        uint32_t saved[256] = {0};
        fprintf(stderr, "Testing TIC runtime %s\n", p->path);
        for (int pass = 0; pass < 2; ++pass) {
            xrgb8888 = false;
            load(&game);
            CHECK(!core.serialize_size());
            CHECK(core.get_memory_size(RETRO_MEMORY_SAVE_RAM) == sizeof saved);
            uint32_t *ram = core.get_memory_data(RETRO_MEMORY_SAVE_RAM);
            CHECK(ram && !ram[0] && !ram[255]);
            if (pass) memcpy(ram, saved, sizeof saved);
            else ram[255] = 0x1345;
            ram[0] = 0;
            run(3);
            CHECK(frames && samples && ram == core.get_memory_data(RETRO_MEMORY_SAVE_RAM));
            CHECK(ram[0] == p->language && ram[255] == 0x1345);
            if (p->language == 10) {
                for (unsigned j = 0; j < 8; ++j) {
                    button = pad[j];
                    pressed = true;
                    run(1);
                    CHECK(ram[1] == (1u << j));
                    pressed = false;
                    run(1);
                    CHECK(!ram[1]);
                }
            }
            uint32_t unused[256] = {0};
            CHECK(!core.serialize(unused, sizeof unused) && !unused[0]);
            CHECK(!core.unserialize(unused, 0) && ram[0] == p->language);
            memcpy(saved, ram, sizeof saved);
            core.unload_game();
            CHECK(!core.get_memory_data(RETRO_MEMORY_SAVE_RAM));
        }
    }
}

static void *snapshot(size_t *size)
{
    *size = core.serialize_size();
    CHECK(*size && *size <= 16 * 1024 * 1024);
    void *state = calloc(1, *size);
    CHECK(state && core.serialize(state, *size));
    return state;
}

static void handheld(const char *mode)
{
    uint8_t rom[32768] = {0};
    uint8_t expected = 0xf5;
    bool advance = !strcmp(mode, "gba");
    struct retro_game_info game = { .path = "probe.gb", .data = rom, .size = sizeof rom };
    if (advance) {
        /* ARM branch to 0xc0, store 0x42 at the start of EWRAM, then spin. */
        static const uint32_t program[] = {0xe3a00402, 0xe3a01042, 0xe5c01000, 0xeafffffe};
        rom[0] = 0x2e;
        rom[3] = 0xea;
        rom[0xb2] = 0x96;
        memcpy(rom + 0xc0, program, sizeof program);
        game.path = "probe.gba";
        expected = 0x42;
    } else {
        /* SM83. Enable MBC2 RAM, write two nibbles, read them into WRAM. */
        static const uint8_t program[] = {
            0xf3, 0x3e,0x0a, 0xea,0x00,0x00,
            0x3e,0x05, 0xea,0x00,0xa0, 0x3e,0x0a, 0xea,0x01,0xa0,
            0xfa,0x00,0xa0, 0xea,0x00,0xc0, 0xfa,0x01,0xa0, 0xea,0x01,0xc0,
            0x18,0xfe
        };
        memcpy(rom + 0x100, "\xc3\x50\x01\x00\xce\xed\x66\x66", 8);
        memcpy(rom + 0x150, program, sizeof program);
        if (!strcmp(mode, "gbc")) {
            rom[0x143] = 0xc0;
            game.path = "probe.gbc";
        } else CHECK(!strcmp(mode, "gb"));
        rom[0x147] = 6;
        for (int i = 0x134; i <= 0x14c; ++i) rom[0x14d] -= rom[i] + 1;
    }
    load(&game);
    run(12);
    uint8_t *ram = core.get_memory_data(RETRO_MEMORY_SYSTEM_RAM);
    CHECK(ram && core.get_memory_size(RETRO_MEMORY_SYSTEM_RAM) >= 2 && ram[0] == expected);
    if (!advance) {
        uint8_t *save = core.get_memory_data(RETRO_MEMORY_SAVE_RAM);
        CHECK(ram[1] == 0xfa && save && core.get_memory_size(RETRO_MEMORY_SAVE_RAM) == 256);
        CHECK(save[0] == 0xa5);
    }
    size_t size;
    void *state = snapshot(&size);
    ram[0] = 0;
    CHECK(core.unserialize(state, size));
    ram = core.get_memory_data(RETRO_MEMORY_SYSTEM_RAM);
    CHECK(ram && ram[0] == expected);
    free(state);
    CHECK(frames && samples);
    core.unload_game();
}

static void tap(unsigned duration)
{
    pressed = true;
    run(duration);
    pressed = false;
    run(5 - duration); /* Alternate the start parity on 30 fps carts. */
}

static void words(const char *name, unsigned x, unsigned y)
{
    FILE *f = fopen(name, "rb");
    char bytes[521], expected[17];
    CHECK(f && fread(bytes, 1, sizeof bytes, f) == 520 && !ferror(f));
    CHECK(!fclose(f));
    CHECK(snprintf(expected, sizeof expected, "%08x%08x", x << 16, y << 16) == 16);
    CHECK(!memcmp(bytes, expected, 16));
}

static void carts(void)
{
    static const char a[] = "pico-8 cartridge // http://www.pico-8.com\nversion 41\n__lua__\n"
        "cartdata('rotate_a')\nn=0\nfunction _update()\n if btnp(4) then\n"
        "  n=n+1\n  dset(0,n)\n  dset(1,dget(1)+1)\n end\nend\nfunction _draw() cls() end\n";
    static const char b[] = "pico-8 cartridge // http://www.pico-8.com\nversion 41\n__lua__\n"
        "cartdata('rotate_b')\ndset(1,dget(1)+1)\nfunction _update60() dset(0,37) end\n";
    struct retro_game_info first = { .path = "first.p8", .data = a, .size = sizeof a - 1 };
    struct retro_game_info other = { .path = "other.p8", .data = b, .size = sizeof b - 1 };
    load(&first);
    run(8);
    for (int i = 0; i < 8; ++i) tap(1 + ((i / 2) % 2));
    size_t size;
    void *state = snapshot(&size);
    CHECK(size >= 12 && !memcmp(state, "f8", 2));
    tap(1);
    CHECK(frames && samples);
    core.unload_game();
    words("cdata/rotate_a.p8d.txt", 9, 9);
    load(&other);
    run(8);
    core.reset();
    run(8);
    CHECK(frames && samples);
    core.unload_game();
    words("cdata/rotate_b.p8d.txt", 37, 2);
    load(&first);
    /* Diatom restores without a single intervening retro_run. */
    CHECK(!core.unserialize(state, 11));
    CHECK(core.unserialize(state, size));
    free(state);
    run(8);
    tap(1);
    CHECK(frames && samples);
    core.unload_game();
    /* Lua counter resumes at eight, shared storage retains the ninth tap. */
    words("cdata/rotate_a.p8d.txt", 9, 10);
    words("cdata/rotate_b.p8d.txt", 37, 2);
}

int main(int argc, char **argv)
{
    CHECK(argc == 4);
    folder = argv[3];
    tic80 = !strcmp(argv[2], "tic80");
    void *handle = dlopen(argv[1], RTLD_NOW | RTLD_LOCAL);
    if (!handle) { fprintf(stderr, "%s\n", dlerror()); return 1; }
#define LOAD(name) core.name = dlsym(handle, "retro_" #name); CHECK(core.name);
    API(LOAD)
    CHECK(core.api_version() == RETRO_API_VERSION);
    bool opera = !strcmp(argv[2], "opera");
    core.set_environment(opera ? opera_environment : environment);
    core.set_video_refresh(video);
    core.set_audio_sample(audio);
    core.set_audio_sample_batch(batch);
    core.set_input_poll(poll_input);
    core.set_input_state(input);
    struct retro_system_info info = {0};
    core.get_system_info(&info);
    if (opera) {
        CHECK(info.need_fullpath && opera_without_disc && opera_options == 1);
        core.init();
        CHECK(core.load_game(NULL));
        CHECK(opera_loaded == 1 && rgb565);
        core.unload_game();
        core.deinit();
        puts("PASS Opera built-in boot ROM");
        return 0;
    }
    CHECK(!info.need_fullpath && info.valid_extensions);
    if (tic80) {
        CHECK(!strcmp(info.valid_extensions, "tic|png"));
        CHECK(info.library_version && !strcmp(info.library_version, "1.4.1 (b3dbd59)"));
    }
    else if (!strcmp(argv[2], "fake08")) CHECK(!strcmp(info.valid_extensions, "p8|png"));
    else CHECK(!strcmp(info.valid_extensions, "gba|gb|gbc|sgb"));
    core.init();
    if (tic80) tic_carts();
    else if (!strcmp(argv[2], "fake08")) carts();
    else handheld(argv[2]);
    core.deinit();
    CHECK(!dlclose(handle));
    printf("PASS %s state and I/O\n", argv[2]);
    return 0;
}
