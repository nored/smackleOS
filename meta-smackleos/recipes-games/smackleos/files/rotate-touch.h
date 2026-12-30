/* SPDX-License-Identifier: MIT
 * Single stylus from the GT911's type B evdev reports. Main thread only.
 * Device tree inversion has already been applied by the touchscreen driver.
 */
#ifndef ROTATE_TOUCH_H
#define ROTATE_TOUCH_H

#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <glob.h>
#include <linux/input.h>
#include <sys/ioctl.h>
#include <time.h>
#include <unistd.h>

#include "rotate-stylus.h"

static struct rotate_touch_state rt_panel = { .fd = -2 };

static void rt_close(void)
{
	if (rt_panel.fd >= 0) close(rt_panel.fd);
	rt_panel = (struct rotate_touch_state){ .fd = -2 };
	diatom_env_pointer(false, 0, 0);
}

static bool rt_axis(int fd, int axis)
{
	struct input_absinfo a;
	return ioctl(fd, EVIOCGABS(axis), &a) == 0 && a.minimum == 0 && a.maximum == 719;
}

static bool rt_get_slots(int fd, int code, int *out, int n)
{
	int buf[RT_SLOTS + 1] = { code };
	if (ioctl(fd, EVIOCGMTSLOTS(sizeof buf), buf) < 0) return false;
	memcpy(out, buf + 1, n * sizeof *out);
	return true;
}

static void rt_open(struct rotate_touch_state *s)
{
	glob_t files = {0};
	s->fd = -1; /* unavailable until the next display or session change */
	if (glob("/dev/input/event*", 0, NULL, &files) == 0) {
		for (size_t i = 0; i < files.gl_pathc; ++i) {
			int fd = open(files.gl_pathv[i], O_RDONLY | O_NONBLOCK | O_CLOEXEC);
			if (fd < 0) continue;
			struct input_id id;
			struct input_absinfo a;
			char name[96] = {0};
			if (ioctl(fd, EVIOCGID, &id) < 0 || id.bustype != BUS_I2C ||
			    ioctl(fd, EVIOCGNAME(sizeof name - 1), name) < 0 ||
			    strcmp(name, "Goodix Capacitive TouchScreen") ||
			    !rt_axis(fd, ABS_MT_POSITION_X) || !rt_axis(fd, ABS_MT_POSITION_Y) ||
			    ioctl(fd, EVIOCGABS(ABS_MT_SLOT), &a) < 0 ||
			    a.minimum || a.maximum < 0 || a.maximum >= RT_SLOTS ||
			    a.value < 0 || a.value > a.maximum) {
				close(fd);
				continue;
			}
			s->n = a.maximum + 1;
			if (s->fd >= 0 || !rt_get_slots(fd, ABS_MT_TRACKING_ID, s->ids, s->n) ||
			    !rt_get_slots(fd, ABS_MT_POSITION_X, s->x, s->n) ||
			    !rt_get_slots(fd, ABS_MT_POSITION_Y, s->y, s->n)) {
				close(fd);
				if (s->fd >= 0) close(s->fd);
				s->fd = -1;
				break;
			}
			s->slot = a.value;
			s->fd = fd;
			for (int j = 0; j < s->n; ++j)
				if (s->ids[j] >= 0) s->blocked = true;
		}
	}
	globfree(&files);
	if (s->fd < 0) fprintf(stderr, "diatom: unique RG Rotate touchscreen unavailable\n");
}

static bool rt_pointer(const diatom_plane *planes, int n, int16_t *px, int16_t *py)
{
	struct rotate_touch_state *s = &rt_panel;
	struct timespec now;
	if (s->fd == -1) return false;
	if (clock_gettime(CLOCK_BOOTTIME, &now)) goto reset;
	int64_t ms = (int64_t)now.tv_sec * 1000 + now.tv_nsec / 1000000;
	if (s->fd >= 0 && ms - s->last_ms > 200) rt_close();
	if (s->fd == -2) rt_open(s);
	if (s->fd < 0) return false;
	s->last_ms = ms;
	for (int budget = 128; budget > 0; --budget) {
		struct input_event e;
		ssize_t len = read(s->fd, &e, sizeof e);
		if (len < 0 && errno == EINTR) continue;
		if (len < 0 && errno == EAGAIN) break;
		/* Reopening discards the old queue and takes fresh slot snapshots. */
		if (len != (ssize_t)sizeof e || (e.type == EV_SYN && e.code == SYN_DROPPED)) goto reset;
		if (e.type == EV_ABS) {
			switch (e.code) {
			case ABS_MT_SLOT:
				if (e.value < 0 || e.value >= s->n) goto reset;
				s->slot = e.value;
				break;
			case ABS_MT_TRACKING_ID: s->ids[s->slot] = e.value; break;
			case ABS_MT_POSITION_X: s->x[s->slot] = e.value; break;
			case ABS_MT_POSITION_Y: s->y[s->slot] = e.value; break;
			}
		} else if (e.type == EV_SYN && e.code == SYN_REPORT) {
			bool was_down = s->down;
			rt_report(s, planes, n);
			if (was_down != s->down) break; /* retain even sub-frame taps */
		}
	}
	if (!s->down) return false;
	*px = s->px;
	*py = s->py;
	return true;
reset:
	rt_close();
	return false;
}
#endif
