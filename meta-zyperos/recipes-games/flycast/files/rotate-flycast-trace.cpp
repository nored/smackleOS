// SPDX-License-Identifier: GPL-2.0-or-later
// One opt-in G7 gameplay interval per process. No game or device identifiers.
#include "rotate-flycast-trace.h"
#include "types.h"
#include "cfg/option.h"
#include <atomic>
#include <cerrno>
#include <cstdio>
#include <mutex>
#include <sys/random.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>

namespace {
using Wide = unsigned long long;
constexpr char marker[] = "/home/tester/.rotate-benchmark";
constexpr char paired[] = "/run/rotate-game.id";
constexpr char pairing[] = "/run/rotate-game.id.tmp";
constexpr char capture[] = "/run/rotate-game.tmp";
constexpr char result[] = "/run/rotate-game.csv";
std::mutex guard;
std::atomic<bool> active{false};
std::atomic<bool> finished{false};
FILE *stream;
unsigned rows, period0, skipped, xruns, errors;
Wide audio, dropped, flipCount, flipErrors;
bool haveBaseline, changed;

Wide clockUs(clockid_t clock)
{
    timespec t{};
    if (clock_gettime(clock, &t)) return 0;
    return Wide(t.tv_sec) * 1000000 + t.tv_nsec / 1000;
}

// All file and counter access occurs under guard. The two lock-free tests
// only avoid taking the lock outside measurements.
void finish(bool interrupted)
{
    active = false;
    finished = true;
    unlink(paired);
    if (!stream) return;
    fprintf(stream, "end,%u,%u,%u,%u,%u,%llu,%llu,%u\n", rows,
            unsigned(interrupted), unsigned(changed), skipped, errors, audio, dropped, xruns);
    bool ok = !ferror(stream);
    if (fclose(stream) || !ok || chmod(capture, 0644) || rename(capture, result)) unlink(capture);
    stream = nullptr;
}

void begin(unsigned period)
{
    unlink(paired);
    unlink(result);
    Wide id;
    if (getrandom(&id, sizeof id, GRND_NONBLOCK) != sizeof id) return;
    stream = fopen(capture, "we");
    if (!stream) return;
    setvbuf(stream, nullptr, _IOFBF, 65536);
    period0 = period;
    fprintf(stream, "flycast,1,%016llx,%u\n", id, period);
    FILE *f = fopen(pairing, "we");
    if (f) {
        const int n = fprintf(f, "%016llx\n", id);
        if (!fclose(f) && n == 17 && !chmod(pairing, 0644) && !rename(pairing, paired)) {
            active = true;
            return;
        }
        unlink(pairing);
    }
    finish(true);
}

bool reserveRow()
{
    if (!stream) return false;
    if (rows == 400000 || ferror(stream)) {
        finish(true);
        return false;
    }
    ++rows;
    return true;
}
}

bool rotate_trace_active() { return active.load(); }

void rotate_trace_tick(uint64_t cycles, unsigned period)
{
    // Called only on the emulation thread. Poll at most once per 60 fields.
    static unsigned poll;
    if (finished.load()) return;
    bool check = ++poll == 60;
    if (check) poll = 0;
    if (!check && !active.load()) return;
    std::lock_guard<std::mutex> hold(guard);
    if (finished.load()) return;
    if (check) {
        if (access(marker, F_OK)) {
            if (stream) finish(errno != ENOENT);
            return;
        }
        if (!stream) begin(period);
    }
    if (!reserveRow()) return;
    if (period != period0 || config::Sh4Clock.get() != 200 ||
        !config::DynarecEnabled.get() || config::RenderResolution.get() != 240 ||
        config::SkipFrame.get() || config::AutoSkipFrame.get() ||
        !config::VSync.get() || !config::ThreadedRendering.get() ||
        settings.input.fastForwardMode)
        changed = true;
    const Wide now = clockUs(CLOCK_MONOTONIC);
    fprintf(stream, "tick,%llu,%llu,%llu\n", now, clockUs(CLOCK_BOOTTIME), Wide(cycles));
}

void rotate_trace_swap(uint64_t count, uint64_t stamp, unsigned seq, uint64_t failures)
{
    std::lock_guard<std::mutex> hold(guard);
    if (!stream) return;
    if (!count || !stamp) {
        ++errors;
        return;
    }
    // Discard the first callback, which may have been queued before opt-in.
    if (haveBaseline) {
        if (count != flipCount + 1 || failures != flipErrors) ++errors;
        if (count > flipCount && reserveRow())
            fprintf(stream, "flip,%llu,%u\n", Wide(stamp), seq);
    }
    haveBaseline = true;
    flipCount = count;
    flipErrors = failures;
}

void rotate_trace_audio(unsigned accepted, unsigned lost, unsigned underruns)
{
    if (!active.load()) return;
    std::lock_guard<std::mutex> hold(guard);
    if (!stream) return;
    audio += accepted;
    dropped += lost;
    xruns += underruns;
}

void rotate_trace_skip()
{
    if (!active.load()) return;
    std::lock_guard<std::mutex> hold(guard);
    if (stream) ++skipped;
}

void rotate_trace_interrupt()
{
    std::lock_guard<std::mutex> hold(guard);
    if (stream) finish(true);
}
