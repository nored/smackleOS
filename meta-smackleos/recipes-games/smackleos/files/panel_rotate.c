/* SPDX-License-Identifier: GPL-3.0-or-later */
/*
 * The Flash Drive pages on the RG Rotate's 720x720 panel (panel.h), from
 * smackleOS's 480 rows. Based on plastron's panel.c (DRM) and panel_fb.c
 * (scaling). One dumb buffer for every page, so nothing is black between
 * them. It stays until this process becomes launch.sh.
 */
#include "panel.h"
#include "atlas.h"
#include "drmcard.h"

#include <fcntl.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include <unistd.h>
#include <xf86drm.h>
#include <xf86drmMode.h>

static struct {
	int fd, pw, ph;              /* the display and its mode */
	uint8_t *map;
	uint64_t size;
	uint32_t pitch, fb, crtc, connector;
	drmModeModeInfo mode;
	uint32_t *src;               /* the page, w x h */
	int w, h;
} P = { .fd = -1 };

static uint32_t at(int x, int y)
{
	x = x < 0 ? 0 : x >= P.w ? P.w - 1 : x;
	y = y < 0 ? 0 : y >= P.h ? P.h - 1 : y;
	return P.src[(size_t)y * P.w + x];
}

/* The panel's pixels [x0, x1) x [y0, y1), each from the four it lies between */
static void draw(int x0, int y0, int x1, int y1)
{
	if (x0 < 0) x0 = 0;
	if (y0 < 0) y0 = 0;
	if (x1 > P.pw) x1 = P.pw;
	if (y1 > P.ph) y1 = P.ph;
	for (int dy = y0; dy < y1; dy++) {
		uint32_t *row = (uint32_t *)(P.map + (size_t)dy * P.pitch);
		int sy = (dy * 2 + 1) * P.h * 128 / P.ph - 128;

		if (sy < 0) sy = 0;
		for (int dx = x0; dx < x1; dx++) {
			int sx = (dx * 2 + 1) * P.w * 128 / P.pw - 128;
			uint32_t out = 0;

			if (sx < 0) sx = 0;
			unsigned fx = sx & 255, fy = sy & 255;
			int x = sx >> 8, y = sy >> 8;
			uint32_t a = at(x, y), b = at(x + 1, y), c = at(x, y + 1), d = at(x + 1, y + 1);

			for (int s = 0; s <= 16; s += 8) {
				unsigned top = (a >> s & 255) * (256 - fx) + (b >> s & 255) * fx;
				unsigned bot = (c >> s & 255) * (256 - fx) + (d >> s & 255) * fx;

				out |= ((top * (256 - fy) + bot * fy + 32768) >> 16) << s;
			}
			row[dx] = out;
		}
	}
}

/* The panel's pixels a rect of the page reaches, with a margin for the four */
static void draw_rect(int x, int y, int w, int h)
{
	draw(x * P.pw / P.w - 2, y * P.ph / P.h - 2,
	     (x + w) * P.pw / P.w + 3, (y + h) * P.ph / P.h + 3);
}

static bool take(int w, int h)
{
	drmModeRes *res = NULL;
	drmModeConnector *conn = NULL;
	struct drm_mode_create_dumb c = { .bpp = 32 };
	struct drm_mode_map_dumb m = { 0 };

	if (w <= 0 || h <= 0) return false;
	if (!P.src || P.w != w || P.h != h) {
		uint32_t *src = calloc((size_t)w * h, 4);

		if (!src) return false;
		free(P.src);
		P.src = src;
		P.w = w;
		P.h = h;
	}
	if (P.map) return true;
	if ((P.fd = drmcard_open(O_RDWR | O_CLOEXEC, NULL, 0)) < 0) return false;
	if (!(res = drmModeGetResources(P.fd))) goto fail;
	for (int i = 0; i < res->count_connectors; i++) {
		conn = drmModeGetConnector(P.fd, res->connectors[i]);
		if (conn && conn->connection == DRM_MODE_CONNECTED && conn->count_modes) break;
		drmModeFreeConnector(conn);
		conn = NULL;
	}
	if (!conn || !res->count_crtcs) goto fail;
	P.mode = conn->modes[0];
	P.connector = conn->connector_id;
	P.crtc = res->crtcs[0];
	P.pw = P.mode.hdisplay;
	P.ph = P.mode.vdisplay;
	c.width = P.pw;
	c.height = P.ph;
	if (drmIoctl(P.fd, DRM_IOCTL_MODE_CREATE_DUMB, &c)) goto fail;
	P.pitch = c.pitch;
	P.size = c.size;
	if (drmModeAddFB(P.fd, P.pw, P.ph, 24, 32, c.pitch, c.handle, &P.fb)) goto fail;
	m.handle = c.handle;
	if (drmIoctl(P.fd, DRM_IOCTL_MODE_MAP_DUMB, &m)) goto fail;
	P.map = mmap(NULL, P.size, PROT_READ | PROT_WRITE, MAP_SHARED, P.fd, m.offset);
	if (P.map == MAP_FAILED) { P.map = NULL; goto fail; }
	drmModeFreeConnector(conn);
	drmModeFreeResources(res);
	return true;
fail:
	drmModeFreeConnector(conn);
	drmModeFreeResources(res);
	panel_close();
	return false;
}

/* The whole page up. The launcher may take a moment to let the display go. */
static bool up(void)
{
	draw(0, 0, P.pw, P.ph);
	for (int i = 0; i < 40; i++) {
		if (!drmSetMaster(P.fd) || drmIsMaster(P.fd)) {
			int bad = drmModeSetCrtc(P.fd, P.crtc, P.fb, 0, 0, &P.connector, 1, &P.mode);

			drmDropMaster(P.fd);
			if (!bad) return true;
		}
		usleep(50000);
	}
	return false;
}

bool panel_open(const uint32_t *page, int w, int h)
{
	if (!page || !take(w, h)) return false;
	memcpy(P.src, page, (size_t)w * h * 4);
	return up();
}

bool panel_show(const char *path, int w, int h, bool turned)
{
	return take(w, h) && at_load(path, w, h, turned, P.src) && up();
}

void panel_update(const uint32_t *page, int x, int y, int rw, int rh)
{
	if (!P.map || !page || x < 0 || y < 0 || rw > P.w - x || rh > P.h - y) return;
	for (int j = y; j < y + rh; j++)
		memcpy(P.src + (size_t)j * P.w + x, page + (size_t)j * P.w + x, (size_t)rw * 4);
	draw_rect(x, y, rw, rh);
}

void panel_blit(const uint32_t *px, int w, int h, int x, int y)
{
	if (!P.map || !px || x < 0 || y < 0 || w > P.w - x || h > P.h - y) return;
	for (int j = 0; j < h; j++)
		memcpy(P.src + (size_t)(y + j) * P.w + x, px + (size_t)j * w, (size_t)w * 4);
	draw_rect(x, y, w, h);
}

void panel_close(void)
{
	if (P.map) munmap(P.map, P.size);
	if (P.fd >= 0) {
		if (P.fb) drmModeRmFB(P.fd, P.fb);
		close(P.fd);
	}
	free(P.src);
	memset(&P, 0, sizeof P);
	P.fd = -1;
}
