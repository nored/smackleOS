/* SPDX-License-Identifier: MIT */
/* Exercise Diatom's actual layouts and the same mapping used by the GT911.
 * No evdev access. Run on the target before the core checks.
 */
#include <stdio.h>
#include "rotate-stylus.h"

#define CHECK(expr) do { if (!(expr)) { \
	fprintf(stderr, "stylus check failed at %d: %s\n", __LINE__, #expr); return 1; \
} } while (0)

int main(void)
{
	diatom_plane planes[DIATOM_PLANES_MAX];
	sty_reset(256, 192);
	sty_set(true);
	for (int layout = 0; layout < SCR_LAYOUTS; ++layout) {
		for (int swap = 0; swap < 2; ++swap) {
			for (int mode = DIATOM_SCALE_NATIVE; mode <= DIATOM_SCALE_STRETCH; ++mode) {
				int n = scr_planes(layout, swap, mode, 256, 384, 720, 720, planes);
				CHECK(n == (layout == SCR_SINGLE ? 1 : 2));
				int bottom = swap ? 0 : 1;
				diatom_rect d = {0};
				if (bottom < n) {
					CHECK(planes[bottom].src.y == 192);
					d = planes[bottom].dst;
					CHECK(d.w > 0 && d.h > 0);
				}
				for (int y = 0; y < 720; ++y) {
					for (int x = 0; x < 720; ++x) {
						int16_t px, py, sx, sy;
						bool hit = rt_map(planes, n, x, y, &px, &py);
						CHECK(hit == (x >= d.x && x < d.x + d.w &&
						              y >= d.y && y < d.y + d.h));
						if (!hit) continue;
						int cx = (int)((x - d.x + 0.5) * 256 / d.w);
						int cy = (int)((y - d.y + 0.5) * 192 / d.h);
						sty_place(cx, cy);
						sty_pointer(&sx, &sy);
						CHECK(px == sx && py == sy);
						CHECK((px + 0x7fff) * 256 / 0xffff == cx);
						CHECK(py * 192 / 0x8000 == cy);
					}
				}
			}
		}
	}

	int n = scr_planes(SCR_STACKED, false, DIATOM_SCALE_STRETCH, 256, 384, 720, 720, planes);
	struct rotate_touch_state s = { .n = 2, .ids = {7, -1}, .x = {360}, .y = {180} };
	rt_report(&s, planes, n);
	CHECK(!s.down && s.blocked);
	s.y[0] = 540;
	rt_report(&s, planes, n);
	CHECK(!s.down && s.blocked);
	s.ids[0] = -1;
	rt_report(&s, planes, n);
	CHECK(!s.down && !s.blocked);
	s.ids[0] = 8;
	rt_report(&s, planes, n);
	CHECK(s.down && s.owner == 8);
	s.ids[1] = 9;
	rt_report(&s, planes, n);
	CHECK(!s.down && s.blocked);
	s.ids[1] = -1;
	rt_report(&s, planes, n);
	CHECK(!s.down && s.blocked);
	s.ids[0] = -1;
	rt_report(&s, planes, n);
	CHECK(!s.down && !s.blocked);

	/* One picture, letterboxed or full: every pixel lands in its own half
	 * and the ends reach the ends, nothing outside it is a touch */
	const diatom_rect whole[] = { {0, 0, 720, 720}, {0, 120, 720, 480}, {120, 72, 480, 576} };
	for (int i = 0; i < 3; ++i) {
		const diatom_plane p = { .dst = whole[i] };
		const diatom_rect d = p.dst;
		for (int y = 0; y < 720; ++y) {
			for (int x = 0; x < 720; ++x) {
				int16_t px, py;
				bool hit = rt_map(&p, RT_WHOLE, x, y, &px, &py);
				CHECK(hit == (x >= d.x && x < d.x + d.w && y >= d.y && y < d.y + d.h));
				if (!hit) continue;
				CHECK((px + 0x7fff) * d.w / 0xffff == x - d.x);
				CHECK((py + 0x7fff) * d.h / 0xffff == y - d.y);
			}
		}
	}
	puts("PASS stylus geometry and tracking");
	return 0;
}
