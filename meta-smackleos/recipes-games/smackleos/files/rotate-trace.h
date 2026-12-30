/* SPDX-License-Identifier: MPL-2.0 */
/* Included once by Diatom's now.c. No content paths or network identifiers.
 * Keep measurement off the SD card. A trace without an end record is invalid. */
#include <pthread.h>
#include <sys/stat.h>
#include <sys/random.h>
#include <time.h>

/* Ephemeral pairing value for this capture only. No path, ROM or device ID. */
static int trace_pair(unsigned long long *id)
{
    if (getrandom(id, sizeof *id, 0) != (ssize_t)sizeof *id) return -1;
    FILE *f = fopen("/run/rotate-game.id.tmp", "we");
    if (!f) return -1;
    int n = fprintf(f, "%016llx\n", *id);
    if (fclose(f) || n != 17 || chmod("/run/rotate-game.id.tmp", 0644)) return -1;
    return rename("/run/rotate-game.id.tmp", "/run/rotate-game.id");
}

static FILE *trace_file;
static pthread_mutex_t trace_lock = PTHREAD_MUTEX_INITIALIZER;
static unsigned trace_rows, underruns, failed_presents;
static uint64_t picture_base;
static int tracing;

void rotate_trace_begin(double fps, double refresh, int smooth, int pacing,
                        int skip, int power, int hw, int audio, uint64_t pictures)
{
    unlink("/run/rotate-game.id");
    if (access("/home/tester/.rotate-benchmark", F_OK)) return;
    unsigned long long id;
    pthread_mutex_lock(&trace_lock);
    unlink("/run/rotate-game.csv");
    trace_file = fopen("/run/rotate-game.tmp", "we");
    if (trace_file && trace_pair(&id)) {
        fclose(trace_file);
        trace_file = NULL;
    }
    if (trace_file) {
        setvbuf(trace_file, NULL, _IOFBF, 65536);
        trace_rows = 0;
        picture_base = pictures;
        __atomic_store_n(&failed_presents, 0, __ATOMIC_RELAXED);
        __atomic_store_n(&underruns, 0, __ATOMIC_RELAXED);
        fprintf(trace_file, "target,%.8f\nsession,%016llx\n", fps, id);
        fprintf(trace_file, "profile,2,%.8f,%d,%d,%d,%d,%d,%d\n",
                refresh, smooth, pacing, skip, power, hw, audio);
        __atomic_store_n(&tracing, 1, __ATOMIC_RELEASE);
    }
    pthread_mutex_unlock(&trace_lock);
}

void rotate_underrun(void)
{
    __atomic_fetch_add(&underruns, 1, __ATOMIC_RELAXED);
}

void rotate_present_failed(void)
{
    __atomic_fetch_add(&failed_presents, 1, __ATOMIC_RELAXED);
}

void rotate_flip(uint64_t timestamp, unsigned seq)
{
    if (!__atomic_load_n(&tracing, __ATOMIC_ACQUIRE)) return;
    pthread_mutex_lock(&trace_lock);
    if (trace_file && trace_rows < 400000) {
        fprintf(trace_file, "flip,%llu,%u\n", (unsigned long long)timestamp, seq);
        trace_rows++;
    }
    pthread_mutex_unlock(&trace_lock);
}

void rotate_trace_turn(uint64_t now, long runs, uint64_t active, double speed,
                       uint64_t dropped, long closed, uint64_t pictures,
                       long skipped, unsigned missed, int power)
{
    if (!__atomic_load_n(&tracing, __ATOMIC_ACQUIRE)) return;
    /* /proc/uptime uses BOOTTIME. The existing SDL clock can omit sleep. */
    struct timespec boot;
    unsigned long long us = clock_gettime(CLOCK_BOOTTIME, &boot) ? 0 :
        (unsigned long long)boot.tv_sec * 1000000ULL + boot.tv_nsec / 1000;
    pthread_mutex_lock(&trace_lock);
    if (trace_file && trace_rows < 400000) {
        fprintf(trace_file, "turn,%llu,%ld,%llu,%g,%llu,%u,%llu,%ld,%llu,%ld,%u,%d\n",
            (unsigned long long)now, runs, (unsigned long long)active, speed,
            (unsigned long long)dropped, __atomic_load_n(&underruns, __ATOMIC_RELAXED), us,
            closed, (unsigned long long)(pictures - picture_base), skipped, missed, power);
        trace_rows++;
    }
    pthread_mutex_unlock(&trace_lock);
}

static void trace_end(void)
{
    if (!__atomic_exchange_n(&tracing, 0, __ATOMIC_ACQ_REL)) return;
    pthread_mutex_lock(&trace_lock);
    unlink("/run/rotate-game.id");
    fprintf(trace_file, "%s,%u,%u,%u\n", trace_rows >= 400000 ? "overflow" : "end", trace_rows,
            __atomic_load_n(&failed_presents, __ATOMIC_RELAXED),
            __atomic_load_n(&underruns, __ATOMIC_RELAXED));
    int error = ferror(trace_file);
    if (!fclose(trace_file) && !error) {
        chmod("/run/rotate-game.tmp", 0644);
        rename("/run/rotate-game.tmp", "/run/rotate-game.csv");
    }
    trace_file = NULL;
    pthread_mutex_unlock(&trace_lock);
}
