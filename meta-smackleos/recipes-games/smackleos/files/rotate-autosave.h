/* SPDX-License-Identifier: GPL-3.0-only
 * Additional accidental-change detection for automatic states. Keep the
 * pinned Diatom DSRM footer at EOF for existing readers and Sync. */
#ifndef ROTATE_AUTOSAVE_H
#define ROTATE_AUTOSAVE_H
#include <errno.h>
#include <fcntl.h>
#include <stdbool.h>
#include <stdint.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>
#include <zlib.h>

#define ROTATE_STAMP_SIZE 16u
#define ROTATE_STAMP_FLAG 8u
#define ROTATE_DSRM_SIZE 24u

/* Bytes 0..3 are the record type. Byte 4 holds presence bits, 5..7
 * are zero. Bytes 8..11 and 12..15 hold the two little-endian CRC32s.
 * An absent file differs from an empty one. Never follow a symlink or
 * wait for a FIFO in a user-supplied saves directory. */
static inline bool rotate_stamp_file(uint8_t *stamp, unsigned index, const char *path)
{
    int fd = open(path, O_RDONLY | O_CLOEXEC | O_NOFOLLOW | O_NONBLOCK);
    if (fd < 0) return errno == ENOENT;
    struct stat before, after;
    bool ok = !fstat(fd, &before) && S_ISREG(before.st_mode);
    uint8_t bytes[16384];
    uLong sum = crc32(0, Z_NULL, 0);
    off_t count = 0;
    while (ok && count < before.st_size) {
        ssize_t got = read(fd, bytes, sizeof bytes);
        if (got < 0 && errno == EINTR) continue;
        if (got <= 0) { ok = false; break; }
        count += got;
        sum = crc32(sum, bytes, (uInt)got);
    }
    ok = ok && count == before.st_size && !lstat(path, &after) &&
         before.st_dev == after.st_dev && before.st_ino == after.st_ino &&
         before.st_size == after.st_size &&
         before.st_ctim.tv_sec == after.st_ctim.tv_sec &&
         before.st_ctim.tv_nsec == after.st_ctim.tv_nsec;
    if (close(fd) || !ok) return false;
    stamp[4] |= (uint8_t)(1u << index);
    for (unsigned j = 0; j < 4; ++j)
        stamp[8 + 4 * index + j] = (uint8_t)(sum >> (8 * j));
    return true;
}

static inline bool rotate_stamp_make(uint8_t *stamp, const char *srm)
{
    char rtc[1024];
    size_t len = strlen(srm);
    if (len < 4 || len >= sizeof rtc || strcmp(srm + len - 4, ".srm")) return false;
    memcpy(rtc, srm, len - 4);
    memcpy(rtc + len - 4, ".rtc", 5);
    memset(stamp, 0, ROTATE_STAMP_SIZE);
    memcpy(stamp, "RCS1", 4);
    return rotate_stamp_file(stamp, 0, srm) && rotate_stamp_file(stamp, 1, rtc);
}

/* Called in addition to the upstream size/time and BIOS checks, only
 * for automatic resume. Return true to keep the state out of the core. */
static inline bool rotate_stamp_changed(const char *state, const char *srm)
{
    int fd = open(state, O_RDONLY | O_CLOEXEC | O_NOFOLLOW | O_NONBLOCK);
    if (fd < 0) return errno != ENOENT;
    struct stat st;
    uint8_t record[ROTATE_STAMP_SIZE + ROTATE_DSRM_SIZE], fresh[ROTATE_STAMP_SIZE];
    bool ok = !fstat(fd, &st) && S_ISREG(st.st_mode);
    if (ok && st.st_size < (off_t)sizeof record) {
        close(fd);
        return true;
    }
    if (ok) ok = pread(fd, record, sizeof record, st.st_size - (off_t)sizeof record)
                 == (ssize_t)sizeof record;
    if (close(fd) || !ok) return true;
    const uint8_t *mark = record + ROTATE_STAMP_SIZE;
    if (memcmp(mark, "DSRM", 4) || !(mark[4] & ROTATE_STAMP_FLAG))
        return !memcmp(record, "RCS1", 4); /* A stamp with a broken footer is unsafe. */
    return memcmp(record, "RCS1", 4) || !rotate_stamp_make(fresh, srm) ||
           memcmp(record, fresh, sizeof fresh);
}
#endif
