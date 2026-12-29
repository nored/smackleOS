/* SPDX-License-Identifier: GPL-3.0-only
 * Exercise the same SRAM, RTC, compressed state and recovery code in two
 * processes separated by an actual boot. Work only in a dedicated fixture.
 */
#include <errno.h>
#include <stdbool.h>
#include <unistd.h>

/* Inject a rejected write into the real save code in a private fixture.
 * Never fill a filesystem to reproduce ENOSPC. */
static bool reject_write;
static ssize_t test_write(int fd, const void *buf, size_t count)
{
    if (reject_write) { errno = ENOSPC; return -1; }
    return write(fd, buf, count);
}
#define write test_write
#include "../src/save.c"
#undef write
#include "savealone.h"

static uint8_t test_rtc[32], test_snapshot[128 * 1024], test_seed[32];

static void test_info(struct retro_system_info *info)
{
    *info = (struct retro_system_info){ .library_name = "StorageTest", .library_version = "1" };
}
static void *test_data(unsigned id)
{
    return id == RETRO_MEMORY_RTC ? test_rtc : core_data(id);
}
static size_t test_size(unsigned id)
{
    return id == RETRO_MEMORY_RTC ? sizeof test_rtc : core_size(id);
}
static size_t test_state_size(void) { return sizeof test_snapshot; }
static bool test_serialize(void *out, size_t n)
{
    if (n != sizeof test_snapshot) return false;
    memcpy(out, test_snapshot, n);
    return true;
}
static bool test_unserialize(const void *in, size_t n)
{
    if (n != sizeof test_snapshot) return false;
    memcpy(test_snapshot, in, n);
    return true;
}

static bool sample(uint8_t *data, size_t size, unsigned tag, bool verify)
{
    for (size_t i = 0; i < size; ++i) {
        uint8_t value = (uint8_t)(test_seed[i % sizeof test_seed] + tag + i / 256);
        if (verify) {
            if (data[i] != value) return false;
        } else data[i] = value;
    }
    return true;
}

static bool replace_byte(const char *file, uint8_t byte)
{
    struct stat st;
    int fd = open(file, O_RDWR | O_CLOEXEC | O_NOFOLLOW);
    if (fd < 0) return false;
    bool ok = !fstat(fd, &st) && st.st_size > 0 && pwrite(fd, &byte, 1, 0) == 1;
    if (ok) {
        struct timespec times[2] = {st.st_atim, st.st_mtim};
        ok = !futimens(fd, times) && !fsync(fd);
    }
    return close(fd) == 0 && ok;
}

static int integrity(diatom_core *core)
{
    char tmp[] = "./rotate-state-XXXXXX", path[128];
    const char *state = "./Test.auto.state", *pic = "./Test.auto.bmp";
    if (!mkdtemp(tmp) || chdir(tmp)) return 1;
    name_files(".", "Test.gb");
    memset(ram, 0x11, 8192);
    memset(test_rtc, 0x22, sizeof test_rtc);
    memset(test_snapshot, 0x33, sizeof test_snapshot);
    if (!diatom_write_atomic(g_sram_path, ram, 8192) ||
        !diatom_write_atomic(g_rtc_path, test_rtc, sizeof test_rtc)) return 1;
    static const uint8_t expected[] = {
        0x52, 0x43, 0x53, 0x31, 0x03, 0x00, 0x00, 0x00,
        0x52, 0x2c, 0xac, 0xbe, 0x06, 0xb9, 0xfd, 0x88
    };
    uint8_t stamp[ROTATE_STAMP_SIZE];
    check(sizeof expected == sizeof stamp && rotate_stamp_make(stamp, g_sram_path) &&
          !memcmp(stamp, expected, sizeof stamp), "independent SRAM and RTC vector");
    check(diatom_slot_picture(state, path, sizeof path) && !strcmp(path, pic), "automatic picture name");
    check(diatom_slot_picture("A.6.state", path, sizeof path) && !strcmp(path, "A.6.bmp"), "sixth slot");
    check(!diatom_slot_picture("A.undo.state", path, sizeof path) &&
          !diatom_slot_picture("A.7.state", path, sizeof path), "unrelated pictures excluded");
    check(diatom_state_save_exit(core, state) == DIATOM_STATE_WRITTEN, "automatic state written");
    check(!rotate_stamp_changed(state, g_sram_path), "matches the original RAM and RTC");
    check(replace_byte(g_sram_path, 0x44) && rotate_stamp_changed(state, g_sram_path),
          "detect SRAM change with its original size and timestamp");
    check(replace_byte(g_sram_path, 0x11) && !rotate_stamp_changed(state, g_sram_path),
          "original SRAM restored");
    check(replace_byte(g_rtc_path, 0x55) && rotate_stamp_changed(state, g_sram_path),
          "detect clock change with its original size and timestamp");
    check(!unlink(g_rtc_path) && rotate_stamp_changed(state, g_sram_path), "detect clock removal");
    check(diatom_write_atomic(g_rtc_path, test_rtc, sizeof test_rtc) &&
          !rotate_stamp_changed(state, g_sram_path), "original clock restored");
    if (!diatom_write_atomic(pic, "old", 3)) return 1;
    diatom_core unsupported = *core;
    unsupported.serialize_size = NULL;
    check(diatom_state_save_exit(&unsupported, state) == DIATOM_STATE_UNSUPPORTED,
          "a core with no state support produces no new picture");
    unsupported.serialize_size = test_state_size;
    unsupported.serialize = NULL;
    check(diatom_state_save_exit(&unsupported, state) == DIATOM_STATE_FAILED,
          "an advertised state with no writer is an error");
    memset(test_snapshot, 0x66, sizeof test_snapshot);
    reject_write = true;
    diatom_save_result result = diatom_state_save_exit(core, state);
    reject_write = false;
    check(result == DIATOM_STATE_FAILED && errors > 0, "full filesystem rejected");
    check(!access(pic, F_OK) && diatom_state_load(core, state) && test_snapshot[0] == 0x33,
          "old picture and old state survive failed staging");
    if (unlink(pic)) return 1;
    if (symlink("Test.srm", pic)) {
        /* The exFAT games partition has no links, so none can stand there. */
        if (errno != EPERM) return 1;
    } else {
        struct stat link_info;
        check(diatom_state_save_exit(core, state) == DIATOM_STATE_FAILED &&
              !lstat(pic, &link_info) && S_ISLNK(link_info.st_mode) &&
              !rotate_stamp_changed(state, g_sram_path), "refuse nonregular slot art");
        if (unlink(pic)) return 1;
    }
    if (!diatom_write_atomic(pic, "old", 3)) return 1;
    check(diatom_state_save_exit(core, state) == DIATOM_STATE_WRITTEN &&
          access(pic, F_OK) != 0 && errno == ENOENT, "no stale picture after commit");
    if (!diatom_state_save(core, "./Test.1.state")) return 1;
    memset(test_snapshot, 0, sizeof test_snapshot);
    check(!rotate_stamp_changed("./Test.1.state", g_sram_path) &&
          diatom_state_load(core, "./Test.1.state") && test_snapshot[0] == 0x33,
          "unextended state remains readable");
    int fd = open(state, O_RDWR | O_CLOEXEC | O_NOFOLLOW);
    if (fd < 0) return 1;
    off_t mark = lseek(fd, -(off_t)ROTATE_DSRM_SIZE, SEEK_END);
    if (mark < 0 || pwrite(fd, "X", 1, mark) != 1 || close(fd)) return 1;
    check(rotate_stamp_changed(state, g_sram_path), "damaged footer blocks auto resume");
    if (!diatom_write_atomic(g_rtc_path, "bad", 3)) return 1;
    ram_n = ram_then = 8192;
    diatom_save_find(".", "Test.gb");
    check(!diatom_save_init(core, ".", "Test.gb"), "incompatible clock refused");
    check(!diatom_save_checkpoint(false), "incomplete checkpoint reported");
    check(!diatom_save_shutdown(), "incomplete shutdown reported");
    char raw[4];
    fd = open(g_rtc_path, O_RDONLY | O_CLOEXEC | O_NOFOLLOW);
    if (fd < 0) return 1;
    check(read(fd, raw, sizeof raw) == 3 && !memcmp(raw, "bad", 3), "unreadable clock preserved");
    if (close(fd)) return 1;
    if (fails) return 1;
    puts("PASS snapshot integrity");
    return 0;
}

int main(int argc, char **argv)
{
    if (argc != 2) return 2;
    diatom_core core = {
        .get_system_info = test_info, .get_memory_size = test_size, .get_memory_data = test_data,
        .serialize_size = test_state_size, .serialize = test_serialize, .unserialize = test_unserialize
    };
    if (!strcmp(argv[1], "--integrity")) return integrity(&core);
    if (strcmp(argv[1], "--prepare") && strcmp(argv[1], "--verify")) return 2;
    bool verify = !strcmp(argv[1], "--verify");
    FILE *f = fopen(verify ? "seed" : "/dev/urandom", "rb");
    if (!f || fread(test_seed, 1, sizeof test_seed, f) != sizeof test_seed || fclose(f)) return 1;
    if (!verify && !diatom_write_atomic("seed", test_seed, sizeof test_seed)) return 1;
    if (verify && rotate_stamp_changed("./Test.state", "./Test.srm")) return 1;
    ram_n = ram_then = 8192;
    diatom_save_find(".", "Test.gb");
    if (!diatom_save_init(&core, ".", "Test.gb") || diatom_save_failed()) return 1;
    if (verify) {
        check(diatom_state_load(&core, "./Test.state"), "state decoded after restart");
    } else {
        /* Change the RAM again during the asynchronous pause write. The
         * final on-card bytes must be the second version, never the first. */
        sample(ram, ram_n, 1, false);
        diatom_save_pause();
    }
    check(sample(ram, ram_n, 2, verify), "final save RAM");
    check(sample(test_rtc, sizeof test_rtc, 3, verify), "cartridge clock bytes");
    check(sample(test_snapshot, sizeof test_snapshot, 4, verify), "state contents");
    if (fails) return 1;
    if (!verify) {
        check(diatom_save_checkpoint(false), "sleep checkpoint");
        check(g_running, "writer still available after checkpoint");
        /* Stand in for a linked pause. The clock callback must be deferred. */
        check(diatom_save_checkpoint(true) && g_defer_rtc, "linked hold");
        diatom_save_tick();
        check(!g_defer_rtc, "deferred clock completed between frames");
    }
    check(diatom_save_shutdown(), "save writer drained");
    if (!verify) check(diatom_state_save_exit(&core, "./Test.state") == DIATOM_STATE_WRITTEN &&
                       !rotate_stamp_changed("./Test.state", "./Test.srm"), "state committed");
    return (fails || errors) ? 1 : 0;
}
