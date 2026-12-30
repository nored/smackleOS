/* SPDX-License-Identifier: GPL-3.0-only */
#pragma once
#include "ui.h"
#include "rotate-sleep-notice.h"
#include "rotate-panel.h"

/* Compose after the final canvas copy. Retained menus, saved previews
 * and screenshots must never acquire pixels from this temporary panel. */
struct rotate_alert {
    long long next, until;
    char code;
};

static const char *rotate_alert_update(struct rotate_alert *state, long long now, char code)
{
    if (now < 0) return NULL;
    if (rotate_sleep_body(code)) {
        state->code = code;
        state->until = now + 4000;
    }
    if (now >= state->until) state->code = 0;
    return rotate_sleep_body(state->code);
}

static bool rotate_draw_alert(SDL_Renderer *r, int w, int h, const char *line)
{
    TTF_Font *small = ui_font(UI_F_META), *large = ui_font(UI_F_MENU);
    if (!small || !large || !line || w <= 0 || h <= 0) return false;
    int cw = SMACKLEOS_SCREEN_W, ch = SMACKLEOS_SCREEN_H;
    if (cw < 128 || ch < 128) return false;
    ui_font_role role = ui_text_width(large, line) <= cw-112 ? UI_F_MENU : UI_F_META;
    TTF_Font *face = ui_font(role);
    int top = ui_font_line(UI_F_META), body = ui_font_line(role);
    int heading_width = ui_text_width(small, ROTATE_AWAKE);
    int body_width = ui_text_width(face, line);
    int width = SDL_max(heading_width, body_width) + 64;
    int height = top + body + 52;
    if (width > cw-48 || height > ch/3) return false;
    /* Leave the top status messages and bottom button hints visible. */
    SDL_Rect panel = {(cw-width)/2, 2*ch/3-height/2, width, height};
    float sx, sy;
    SDL_RenderGetScale(r, &sx, &sy);
    if (SDL_RenderSetScale(r, (float)w/cw, (float)h/ch)) return false;
    ui_panel(r, &panel, DS_RADIUS_PANEL);
    int heading = ui_text(r, small, ROTATE_AWAKE, cw/2, ui_line_y(UI_F_META, panel.y+24), 0, UI_TEXT_DIM);
    int detail = ui_text(r, face, line, cw/2, ui_line_y(role, panel.y+28+top), 0, UI_TEXT);
    return !SDL_RenderSetScale(r, sx, sy) && heading > 0 && detail > 0;
}

static void rotate_visible_alert(SDL_Renderer *r, int w, int h)
{
    static struct rotate_alert state;
    long long now = rotate_notice_ms();
    if (now < 0 || SDL_GetRenderTarget(r) || !ui_font(UI_F_META) || !ui_font(UI_F_MENU)) return;
    char code = 0;
    if (now >= state.next) {
        state.next = now + 250;
        code = rotate_sleep_take();
    }
    const char *line = rotate_alert_update(&state, now, code);
    if (line) rotate_draw_alert(r, w, h, line);
}

/* G4 runs only in the headless launcher, using its actual fonts. Render
 * to a disposable panel-sized target without touching the service mailbox. */
bool rotate_alert_check(SDL_Renderer *r);
bool rotate_alert_check(SDL_Renderer *r)
{
    if (!getenv("SMACKLEOS_HEADLESS")) return false;
    SDL_Texture *previous = SDL_GetRenderTarget(r);
    SDL_Texture *test = SDL_CreateTexture(r, PLAT_TARGET_FORMAT, SDL_TEXTUREACCESS_TARGET,
                                          ROTATE_EDGE, ROTATE_EDGE);
    if (!test) return false;
    const int pitch = ROTATE_EDGE * 4;
    Uint32 *pixels = malloc(ROTATE_EDGE * pitch);
    Uint8 red, green, blue, alpha;
    SDL_GetRenderDrawColor(r, &red, &green, &blue, &alpha);
    bool ok = pixels && !SDL_SetRenderTarget(r, test);
    struct rotate_alert state = {0};
    for (const char *p = "UGDSWM"; ok && *p; ++p) {
        const char *line = rotate_alert_update(&state, 1000, *p);
        ok = line && !SDL_SetRenderDrawColor(r, 1, 2, 3, 255) && !SDL_RenderClear(r) &&
             rotate_draw_alert(r, ROTATE_EDGE, ROTATE_EDGE, line) &&
             !SDL_RenderReadPixels(r, NULL, SDL_PIXELFORMAT_ARGB8888, pixels, pitch);
        if (!ok) break;
        unsigned changed = 0;
        for (int i = 0; i < ROTATE_EDGE * ROTATE_EDGE; ++i)
            if ((pixels[i] & 0xffffff) != 0x010203) changed++;
        float sx, sy;
        SDL_RenderGetScale(r, &sx, &sy);
        ok = changed > 1000 && changed < ROTATE_EDGE * ROTATE_EDGE / 3 &&
             sx == 1 && sy == 1 && rotate_alert_update(&state, 4999, 0) &&
             !rotate_alert_update(&state, 5000, 0);
    }
    if (SDL_SetRenderTarget(r, previous)) ok = false;
    SDL_SetRenderDrawColor(r, red, green, blue, alpha);
    SDL_DestroyTexture(test);
    free(pixels);
    return ok;
}
