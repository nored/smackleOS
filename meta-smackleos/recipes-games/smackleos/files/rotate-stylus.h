/* SPDX-License-Identifier: MIT */
/* Shared by Diatom and the target-side 720x720 regression test. */
#ifndef ROTATE_STYLUS_H
#define ROTATE_STYLUS_H
#include "screens.h"

#define RT_SLOTS 16
#define RT_WHOLE -1 /* a plane count: planes[0].dst is the whole picture */
struct rotate_touch_state {
	int fd, n, slot, owner;
	int ids[RT_SLOTS], x[RT_SLOTS], y[RT_SLOTS];
	bool blocked, down;
	int16_t px, py;
	int64_t last_ms;
};

static bool rt_map(const diatom_plane *planes, int count, int x, int y,
                   int16_t *px, int16_t *py)
{
	if (count == RT_WHOLE) {
		/* One picture, all of it the core's to touch */
		diatom_rect d = planes[0].dst;
		int u = x - d.x, v = y - d.y;
		if (u < 0 || v < 0 || u >= d.w || v >= d.h) return false;
		*px = (int16_t)((2 * u + 1) * 0xffff / (2 * d.w) - 0x7fff);
		*py = (int16_t)((2 * v + 1) * 0xffff / (2 * d.h) - 0x7fff);
		return true;
	}
	for (int i = 0; i < count; ++i) {
		diatom_rect src = planes[i].src, d = planes[i].dst;
		if (src.x || src.y != 192 || src.w != 256 || src.h != 192) continue;
		int u = x - d.x, v = y - d.y;
		if (u < 0 || v < 0 || u >= d.w || v >= d.h) continue;
		/* Inverse scale at pixel centres, then screens.c sty_pointer units. */
		int cx = (2 * u + 1) * src.w / (2 * d.w);
		int cy = (2 * v + 1) * src.h / (2 * d.h);
		*px = (int16_t)((2 * cx + 1) * 0xffff / (2 * src.w) - 0x7fff);
		*py = (int16_t)((2 * cy + 1) * 0x8000 / (2 * src.h));
		return true;
	}
	return false;
}

static void rt_report(struct rotate_touch_state *s, const diatom_plane *planes, int n)
{
	int first = -1;
	for (int i = 0; i < s->n; ++i) {
		if (s->ids[i] < 0) continue;
		if (first >= 0) s->blocked = true;
		first = i;
	}
	if (first < 0) {
		s->down = s->blocked = false;
		return;
	}
	if (s->blocked || (s->down && s->owner != s->ids[first]) ||
	    !rt_map(planes, n, s->x[first], s->y[first], &s->px, &s->py)) {
		s->down = false;
		s->blocked = true; /* require all fingers up before a new stroke */
		return;
	}
	s->owner = s->ids[first];
	s->down = true;
}

#endif
