/* SPDX-License-Identifier: MIT */
#pragma once
#include <stdbool.h>
#include <stdio.h>
#include <stdlib.h>
#include <time.h>
#include <unistd.h>

/* One root-owned message in volatile storage. Only the foreground UI
 * claims it. Do not replay old failures on a later launch or resume. */
#ifdef ROTATE_SLEEP_FIXTURE
#define ROTATE_NOTICE "sleep-notice"
#else
#define ROTATE_NOTICE "/run/rotate-sleep-notice"
#endif
#define ROTATE_NOTICE_AGE_MS 15000
#define ROTATE_AWAKE "Still awake"
#define ROTATE_USB_BUSY "USB blocked sleep"
#define ROTATE_INTERRUPTED "Sleep interrupted"

static inline const char *rotate_notice_path(bool usb, bool dark)
{
    if (usb) return dark ? ROTATE_NOTICE "-usb-dark.dtov" : ROTATE_NOTICE "-usb-light.dtov";
    return dark ? ROTATE_NOTICE "-dark.dtov" : ROTATE_NOTICE "-light.dtov";
}

static inline const char *rotate_sleep_body(char code)
{
    switch (code) {
    case 'U': return ROTATE_USB_BUSY;
    case 'G': return "Game did not pause";
    case 'M': return "Media did not pause";
    case 'D': return "Deep sleep unavailable";
    case 'W': return "Woke immediately";
    case 'S': return ROTATE_INTERRUPTED;
    default: return NULL;
    }
}

static inline long long rotate_notice_ms(void)
{
    struct timespec ts;
    if (clock_gettime(CLOCK_BOOTTIME, &ts)) return -1;
    return (long long)ts.tv_sec * 1000 + ts.tv_nsec / 1000000;
}

static inline bool rotate_sleep_post(char code, long long when)
{
    char tmp[] = ROTATE_NOTICE ".XXXXXX";
    int fd = mkstemp(tmp);
    if (fd < 0) return false;
    int n = dprintf(fd, "%c %lld\n", code, when);
    if (close(fd) || n <= 0 || rename(tmp, ROTATE_NOTICE)) {
        unlink(tmp);
        return false;
    }
    return true;
}

static inline char rotate_sleep_take(void)
{
    char claimed[96], code, end;
    long long when;
    if (access(ROTATE_NOTICE, F_OK)) return 0;
    snprintf(claimed, sizeof claimed, ROTATE_NOTICE ".%ld", (long)getpid());
    if (rename(ROTATE_NOTICE, claimed)) return 0;
    FILE *f = fopen(claimed, "r");
    unlink(claimed);
    if (!f) return 0;
    bool valid = fscanf(f, "%c %18lld%c", &code, &when, &end) == 3 &&
                 end == '\n' && fgetc(f) == EOF && !ferror(f);
    fclose(f);
    long long now = rotate_notice_ms();
    if (!valid || !rotate_sleep_body(code) || when < 0 || when > now ||
        now - when > ROTATE_NOTICE_AGE_MS) return 0;
    return code;
}
