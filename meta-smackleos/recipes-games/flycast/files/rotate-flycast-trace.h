// SPDX-License-Identifier: GPL-2.0-or-later
#pragma once
#include <stdint.h>

bool rotate_trace_active();
void rotate_trace_tick(uint64_t cycles, unsigned period);
void rotate_trace_swap(uint64_t count, uint64_t stamp, unsigned seq, uint64_t errors);
void rotate_trace_skip();
void rotate_trace_audio(unsigned accepted, unsigned lost, unsigned underruns);
void rotate_trace_interrupt();
