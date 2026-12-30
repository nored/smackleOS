/* SPDX-License-Identifier: GPL-3.0-only */
#include "../powerhold.h"
#include "device.h"
#include "charging.h"
#include "spawn.h"
#include "cableid.h"
#include "linksteps.h"
#include "usbpeer.h"
#include "usbdrive_pics.h"
#include "battempty.h"
#include "status.h"
#include "atomic.h"
#include "sidelights.h"
#include <signal.h>
#include "rotate-battery.h"
#include "displayback.h"
#include "thermal.h"
#include "heldframe.h"
#include "screenfx_draw.h"
#include "portmenu.h"
#include "rotate-panel.h"
#include "rotate-awake.h"
#include "rotate-gain.h"
#include "rotate-dac.h"
#include "audioout.h"
#include <SDL_opengles2.h>
#include <xf86drmMode.h>
#include "db.h"
#include "wdog.h"
#include "rgrotate_input.h"
#include "evcode_linux.h"
#include "rotate-evdev.h"
#include "rotate-nav.h"
#include <SDL_syswm.h>
#include <xf86drm.h>
#include <alsa/asoundlib.h>
#include <fcntl.h>
#include <glob.h>
#include <linux/input.h>
#include <poll.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/socket.h>
#include <arpa/inet.h>
#include <netinet/in.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>

#define CARD "/mnt/SDCARD"
#define ROOT CARD "/smackleOS"
const char *P_ROOT = ROOT, *P_CARD = CARD, *P_ROMS = CARD "/Roms";
const char *P_USERDATA = CARD "/.userdata/rgrotate", *P_SHARED = CARD "/.userdata/shared";
const char *P_WEB = ROOT "/res/web", *P_FONT = ROOT "/menu.ttf";

static SDL_Window *window;
static SDL_Renderer *renderer;
static SDL_Texture *canvas;
static int drm = -1;
static bool released, has_under;
static plat_under under;

static displayback_panel panel;
static bool accelerated, presented;
static bool first_input, response_pending;
static void boot_mark(const char *path);

bool plat_video_init(void)
{
    bool headless = getenv("SMACKLEOS_HEADLESS") != NULL;
    SDL_SetHint(SDL_HINT_RENDER_SCALE_QUALITY, "1");
    SDL_SetHint(SDL_HINT_RENDER_BATCHING, "1");
    SDL_SetHint(SDL_HINT_KMSDRM_REQUIRE_DRM_MASTER, "0");
    if (!headless) SDL_SetHint(SDL_HINT_RENDER_DRIVER, "opengles2");
    if (SDL_InitSubSystem(SDL_INIT_VIDEO)) return false;
    SDL_GL_SetAttribute(SDL_GL_CONTEXT_PROFILE_MASK, SDL_GL_CONTEXT_PROFILE_ES);
    SDL_GL_SetAttribute(SDL_GL_CONTEXT_MAJOR_VERSION, 2);
    window = SDL_CreateWindow("Rotate",0,0,headless ? SMACKLEOS_SCREEN_W : ROTATE_EDGE,
        headless ? SMACKLEOS_SCREEN_H : ROTATE_EDGE,
        headless ? SDL_WINDOW_HIDDEN : SDL_WINDOW_OPENGL | SDL_WINDOW_FULLSCREEN | SDL_WINDOW_SHOWN);
    if (!window) goto fail;
    SDL_ShowCursor(SDL_DISABLE);
    renderer = SDL_CreateRenderer(window,-1,SDL_RENDERER_TARGETTEXTURE |
        (headless ? SDL_RENDERER_SOFTWARE : SDL_RENDERER_ACCELERATED | SDL_RENDERER_PRESENTVSYNC));
    if (!renderer) goto fail;
    canvas = SDL_CreateTexture(renderer, PLAT_TARGET_FORMAT, SDL_TEXTUREACCESS_TARGET,
                               SMACKLEOS_SCREEN_W, SMACKLEOS_SCREEN_H);
    if (!canvas || SDL_SetRenderTarget(renderer,canvas)) goto fail;
    SDL_SetRenderDrawBlendMode(renderer, SDL_BLENDMODE_BLEND);
    if (headless) return true;
    static bool first_video = true;
    if (first_video && access("/run/rotate-first-present", F_OK) == 0)
        boot_mark("/run/rotate-launch-restarted");
    first_video = false;
    unlink("/run/rotate-ui-gpu");
    SDL_SysWMinfo info;
    SDL_RendererInfo ri;
    SDL_VERSION(&info.version);
    if (!SDL_GetWindowWMInfo(window,&info) || info.subsystem != SDL_SYSWM_KMSDRM ||
        info.info.kmsdrm.dev_index != rotate_card_index() ||
        SDL_GetRendererInfo(renderer,&ri) || strcmp(ri.name,"opengles2") ||
        !(ri.flags & SDL_RENDERER_ACCELERATED)) goto fail;
    drm = info.info.kmsdrm.drm_fd;
    if (drm < 0 || displayback_find(drm,&panel) != 0) goto fail;
    typedef const GLubyte *(*renderer_string)(GLenum);
    renderer_string identify = (renderer_string)SDL_GL_GetProcAddress("glGetString");
    accelerated = identify && rotate_g52(identify(GL_RENDERER));
    if (!accelerated) fprintf(stderr,"video: expected Mali-G52 Panfrost renderer\n");
    if (!(ri.flags & SDL_RENDERER_PRESENTVSYNC)) fprintf(stderr,"video: vsync unavailable\n");
    released = !drmIsMaster(drm);
    return true;
fail:
    fprintf(stderr,"video: SDL KMSDRM setup failed: %s\n",SDL_GetError());
    plat_video_quit();
    return false;
}

/* resident.c relinquishes the display both at RUN/RESUME and at wait.
 * The second release must preserve the first release's state. */
void device_display_release(void)
{
    if (drm < 0 || released) return;
    if (!drmDropMaster(drm) || !drmIsMaster(drm)) released = true;
    else fprintf(stderr,"video: DRM master release failed\n");
}

static bool reclaim(unsigned limit)
{
    if (!released || drm < 0) return true;
    int err;
    if (displayback_master(drm,limit,&err) < 0) return false;
    /* A crashed process takes its scanout framebuffer with it. Restore
     * an idle CRTC before the next SDL page flip, as on Pixel 2. */
    if (displayback_relight(drm,&panel) < 0)
        fprintf(stderr,"video: CRTC recovery failed, trying SDL presentation\n");
    released = false;
    return true;
}
void device_display_take(void)
{
    if (!reclaim(1000)) fprintf(stderr,"video: retrying display at next frame\n");
}
SDL_Renderer *plat_renderer(void) { return renderer; }
SDL_Texture *plat_shown(void) { return canvas; }
void plat_draw_to_screen(void) { SDL_SetRenderTarget(renderer, canvas); }
void plat_screen_finish(void) {}
bool plat_screen_shader_in_frame(void) { return false; }
bool plat_screen_kept(void) { return true; }
void plat_video_under(SDL_Texture *t, const SDL_Rect *s, const SDL_Rect *d, SDL_Color bg)
{
    under = (plat_under){ t, s ? *s : (SDL_Rect){0}, d ? *d : (SDL_Rect){0}, bg };
    has_under = true;
    plat_draw_to_screen();
    SDL_SetRenderDrawColor(renderer,0,0,0,0);
    SDL_RenderClear(renderer);
}
static void boot_mark(const char *path)
{
    if (getenv("SMACKLEOS_HEADLESS")) return;
    struct timespec ts;
    if (clock_gettime(CLOCK_BOOTTIME, &ts)) return;
    int fd = open(path, O_WRONLY | O_CREAT | O_EXCL | O_CLOEXEC, 0644);
    if (fd < 0) return;
    if (dprintf(fd, "%lld.%09ld\n", (long long)ts.tv_sec, ts.tv_nsec) < 0 ||
        fchmod(fd, 0644)) unlink(path);
    close(fd);
}

/* Keep the 1:1 launcher canvas and the hardware-sized video layer
 * separate. No per-frame readback on the gameplay or menu path. */
static void compose(int w,int h)
{
    SDL_Rect frame = {0,0,w,h};
    SDL_Color bg = has_under ? under.bg : (SDL_Color){0,0,0,255};
    SDL_SetRenderDrawColor(renderer,bg.r,bg.g,bg.b,255);
    SDL_RenderClear(renderer);
    if (has_under) {
        float sx = (float)w/SMACKLEOS_SCREEN_W, sy = (float)h/SMACKLEOS_SCREEN_H;
        SDL_FRect dst = {under.dst.x*sx,under.dst.y*sy,under.dst.w*sx,under.dst.h*sy};
        if (under.tex) SDL_RenderCopyF(renderer,under.tex,under.src.w ? &under.src : NULL,
                                       under.dst.w ? &dst : NULL);
        /* SDL already multiplied the UI color by alpha in the canvas. */
        SDL_BlendMode blend = SDL_ComposeCustomBlendMode(
            SDL_BLENDFACTOR_ONE,SDL_BLENDFACTOR_ONE_MINUS_SRC_ALPHA,SDL_BLENDOPERATION_ADD,
            SDL_BLENDFACTOR_ONE,SDL_BLENDFACTOR_ONE_MINUS_SRC_ALPHA,SDL_BLENDOPERATION_ADD);
        if (SDL_SetTextureBlendMode(canvas,blend)) SDL_SetTextureBlendMode(canvas,SDL_BLENDMODE_BLEND);
        SDL_RenderCopy(renderer,canvas,NULL,&frame);
        SDL_SetTextureBlendMode(canvas,SDL_BLENDMODE_NONE);
    } else {
        SDL_SetTextureBlendMode(canvas,SDL_BLENDMODE_NONE);
        if (sfx_on() && sfx_curved()) sfx_draw_curved(renderer,canvas,&frame,0);
        else SDL_RenderCopy(renderer,canvas,NULL,&frame);
        if (sfx_on()) sfx_draw_mask(renderer,w,h,&frame,0);
    }
}

void plat_present(void)
{
    wdog_feed();
    Uint8 r,g,b,a;
    SDL_GetRenderDrawColor(renderer,&r,&g,&b,&a);
    plat_grab_frame(renderer,has_under ? &under : NULL);
    plat_overlay_present(renderer);
    if (reclaim(16)) {
        SDL_SetRenderTarget(renderer,NULL);
        int w,h;
        if (!SDL_GetRendererOutputSize(renderer,&w,&h)) {
            compose(w,h);
            if (drm >= 0) rotate_visible_alert(renderer,w,h);
            SDL_RenderPresent(renderer);
            if (response_pending && presented) {
                boot_mark("/run/rotate-first-response");
                response_pending = false;
            }
            if (!presented && drm >= 0) {
                drmModeCrtc *crtc = drmModeGetCrtc(drm,panel.crtc);
                if (crtc && crtc->mode_valid && crtc->buffer_id &&
                    crtc->width == ROTATE_EDGE && crtc->height == ROTATE_EDGE) {
                    boot_mark("/run/rotate-first-present");
                    if (accelerated) boot_mark("/run/rotate-ui-gpu");
                    presented = true;
                }
                if (crtc) drmModeFreeCrtc(crtc);
            }
        }
        plat_draw_to_screen();
    } else heldframe_send(renderer);
    has_under = false;
    SDL_SetRenderDrawColor(renderer,r,g,b,a);
}

bool plat_still_size(SDL_Point *size)
{
    *size = (SDL_Point){ROTATE_EDGE,ROTATE_EDGE};
    return true;
}

static bool save_still(const char *path,bool hidden)
{
    /* The hidden pages are Flash Drive's, which are 480 rows high. */
    const int edge = hidden ? UD_SAVE_H : ROTATE_EDGE;
    Uint8 r,g,b,a;
    SDL_GetRenderDrawColor(renderer,&r,&g,&b,&a);
    if (!hidden && !reclaim(1000)) return false;
    SDL_Texture *target = hidden ? SDL_CreateTexture(renderer,PLAT_TARGET_FORMAT,
                                                    SDL_TEXTUREACCESS_TARGET,edge,edge) : NULL;
    if (hidden && !target) return false;
    bool ok = false;
    if (SDL_SetRenderTarget(renderer,target) == 0) {
        compose(edge,edge);
        size_t bytes = (size_t)edge*edge*4;
        void *pixels = malloc(bytes);
        if (pixels && !SDL_RenderReadPixels(renderer,NULL,SDL_PIXELFORMAT_XRGB8888,pixels,edge*4)) {
            FILE *out = fopen(path,"wb");
            if (out) {
                ok = fwrite(pixels,1,bytes,out) == bytes;
                if (fclose(out)) ok = false;
                if (!ok) unlink(path);
            }
        }
        free(pixels);
        if (!hidden) SDL_RenderPresent(renderer);
    }
    plat_draw_to_screen();
    if (target) SDL_DestroyTexture(target);
    SDL_SetRenderDrawColor(renderer,r,g,b,a);
    return ok;
}
bool plat_save_screen(const char *path) { return save_still(path,false); }
bool plat_save_screen_hidden(const char *path) { return save_still(path,true); }

SDL_Texture *plat_load_screen(const char *path)
{
    unsigned char hdr[8];
    const int edge = ROTATE_EDGE;
    SDL_Texture *out = NULL;
    FILE *f = fopen(path,"rb");
    if (!f) return NULL;
    if (fread(hdr,1,8,f)==8 && !memcmp(hdr,PORT_MENU_MAGIC,4) &&
        (hdr[4] | hdr[5]<<8) == edge && (hdr[6] | hdr[7]<<8) == edge) {
        SDL_Surface *sf = SDL_CreateRGBSurfaceWithFormat(0,edge,edge,32,SDL_PIXELFORMAT_XRGB8888);
        if (sf) {
            if (sf->pitch == edge*4 && fread(sf->pixels,sf->pitch,edge,f)==(size_t)edge)
                out = SDL_CreateTextureFromSurface(renderer,sf);
            SDL_FreeSurface(sf);
        }
    }
    fclose(f);
    return out;
}

void plat_video_quit(void)
{
    if (canvas) SDL_DestroyTexture(canvas);
    canvas = NULL;
    if (renderer) {
        plat_osd_forget();
        sfx_forget();
        SDL_DestroyRenderer(renderer);
        renderer = NULL;
    }
    if (window) SDL_DestroyWindow(window);
    window = NULL;
    memset(&panel,0,sizeof panel);
    drm = -1;
    accelerated = presented = released = has_under = false;
    SDL_QuitSubSystem(SDL_INIT_VIDEO);
}

static struct pollfd keys[3] = {{-1,POLLIN,0}, {-1,POLLIN,0}, {-1,POLLIN,0}};
static struct rotate_reader reader;
static struct rg_pad external_pad = RG_PAD_INIT;
static unsigned external_held;
static int motor = -1;
static int effect = -1;

bool plat_rumble_buzz(float scale, int ms)
{
    if (!(scale > 0) || ms <= 0) return true;
    if (motor < 0) return false;
    struct ff_effect pulse = { .type = FF_RUMBLE, .id = effect };
    unsigned strength = scale >= 1 ? 65535 : (unsigned)(65535 * scale);
    pulse.u.rumble.strong_magnitude = strength;
    pulse.u.rumble.weak_magnitude = strength;
    pulse.replay.length = ms > 2000 ? 2000 : ms;
    if (ioctl(motor, EVIOCSFF, &pulse) < 0) return false;
    effect = pulse.id;
    struct input_event play = { .type = EV_FF, .code = pulse.id, .value = 1 };
    return write(motor, &play, sizeof play) == sizeof play;
}

static void signal_gauge(int sig)
{
    int pid;
    char path[64], target[128];
    if (!rotate_gauge_int("/run/rotate-gauge.pid", &pid) || pid <= 1) return;
    snprintf(path, sizeof path, "/proc/%d/exe", pid);
    ssize_t n = readlink(path, target, sizeof target - 1);
    if (n <= 0) return;
    target[n] = 0;
    if (!strcmp(target, "/usr/sbin/gauge")) kill(pid, sig);
}
static void ask_gauge(void) { signal_gauge(SIGUSR1); }

#define ROTATE_LIGHTS CARD "/.userdata/rgrotate/side-lights"
side_lights plat_side_lights(void)
{
    char line[SIDE_LIGHTS_LINE_MAX] = {0};
    FILE *f = fopen(ROTATE_LIGHTS, "re");
    if (!f) return LIGHTS_DEFAULT;
    bool ok = fgets(line, sizeof line, f) != NULL;
    fclose(f);
    return ok ? side_lights_parse(line) : LIGHTS_DEFAULT;
}
void plat_side_lights_set(side_lights on)
{
    char line[SIDE_LIGHTS_LINE_MAX];
    FILE *f = atomic_open(ROTATE_LIGHTS, 0644);
    if (!f) return;
    side_lights_line(on, line, sizeof line);
    fprintf(f, "%s\n", line);
    if (atomic_commit(f, ROTATE_LIGHTS)) signal_gauge(SIGHUP);
}
void plat_side_lights_say(const char *line) { side_lights_say_to(SIDE_LIGHTS_FIFO, line); }
static void rotate_say_level(bool sound, int value, int maximum)
{
    char line[48];
    side_lights_level_line(line, sizeof line, sound, value, maximum);
    plat_side_lights_say(line);
}

bool plat_input_init(void)
{
    glob_t files = {0};
    if (getenv("SMACKLEOS_HEADLESS")) return true;
    if (keys[0].fd >= 0 && keys[1].fd >= 0) return true;
    glob("/dev/input/event*",0,NULL,&files);
    for (size_t i=0; i<files.gl_pathc; ++i) {
        int fd = open(files.gl_pathv[i],O_RDONLY|O_CLOEXEC|O_NONBLOCK);
        if (fd < 0) continue;
        int n = rotate_node(fd);
        if (n >= 0 && keys[n].fd < 0 && rotate_clock(fd) == 0) {
            keys[n].fd = fd;
            continue;
        }
        if (motor < 0 && rotate_motor(fd))
            motor = open(files.gl_pathv[i], O_RDWR | O_NONBLOCK | O_CLOEXEC);
        close(fd);
    }
    globfree(&files);
    if (keys[0].fd < 0 || keys[1].fd < 0) {
        plat_input_quit();
        return !strcmp(SDL_GetCurrentVideoDriver() ?: "", "dummy");
    }
    plat_in_battery(ask_gauge);
    keys[2].fd = rotate_watch();
    return true;
}
void plat_input_quit(void)
{
    rg_end(&external_pad);
    external_held = 0;
    for (int i=0;i<3;i++) {
        if (keys[i].fd >= 0) close(keys[i].fd);
        keys[i].fd = -1;
    }
    memset(&reader,0,sizeof reader);
    if (motor >= 0) close(motor);
    motor = effect = -1;
}
static int charge_lock = -1;
/* Held while the launcher has the screen dark on the cable. POWER belongs to
 * the launcher then and only lights the screen: a suspend would leave it black
 * and look like a handheld that has died. */
static int dark_lock = -1;
/* Time spent suspended since the start: only CLOCK_BOOTTIME counts it. */
static int64_t slept_ms(void)
{
    struct timespec boot, awake;
    clock_gettime(CLOCK_BOOTTIME,&boot);
    clock_gettime(CLOCK_MONOTONIC,&awake);
    return (int64_t)(boot.tv_sec-awake.tv_sec)*1000+(boot.tv_nsec-awake.tv_nsec)/1000000;
}
static int64_t dark_slept;
bool rotate_charge_begin(void)
{
    charge_lock = rotate_begin_lock(ROTATE_CHARGE_FILE);
    return charge_lock >= 0;
}
void rotate_charge_end(void)
{
    if (charge_lock >= 0) close(charge_lock);
    charge_lock = -1;
}
/* Feeds the original hold display, on every screen and over a game. Only
 * rotate-power decides on the turn-off: the results here are not used. A
 * short press is sleep, never the original's lock while music plays. */
static void power_shown(bool down)
{
    if (down && (charge_lock >= 0 || dark_lock >= 0 || !powerhold_mode())) return;
    (void)plat_power_event(down);
    if (!down) (void)plat_power_clicked();
}
static void events(in_state *st)
{
    struct input_event e;
    bool physical = false;
    while (rotate_next(&reader,keys[0].fd,keys[1].fd,&e) >= 0) {
        if (e.type == EV_KEY && e.code == KEY_POWER && e.value != 2) power_shown(e.value != 0);
        if (e.type == EV_SYN && e.code == SYN_DROPPED) power_shown(false);
        if (!st) continue;
        if (e.type == EV_SYN && e.code == SYN_DROPPED) {
            /* Lost history cannot safely reconstruct a tap or chord.
             * Cancel all repeats and defer actions to the next press. */
            bool quit = st->quit_requested;
            physical = false;
            rg_drop(&external_pad);
            external_held = 0;
            plat_menu_forget();
            memset(st,0,sizeof *st);
            st->quit_requested = quit;
            continue;
        }
        if (e.type == EV_SYN && e.code == SYN_REPORT) plat_in_sync(st);
        /* The tester can see the edges without acting on them. */
        if (e.type == EV_KEY && e.code == KEY_POWER) {
            if (charge_lock >= 0 && e.value != 2) {
                st->down[IN_POWER] = st->held[IN_POWER] = e.value != 0;
                if (e.value) st->power_tap = true;
            } else if (dark_lock >= 0 && e.value != 2) {
                st->down[IN_POWER] = e.value != 0;
                /* A whole tap can fall between two looks at the dark screen. */
                if (e.value) st->pressed[IN_POWER] = true;
            } else rotate_observe_power(st,e.code,e.value);
        }
        /* rotate-power owns physical presses, including the wake event. */
        if (e.type != EV_KEY || e.value == 2 || e.code == KEY_POWER) continue;
        int previous = st->presses;
        plat_in_key(st,e.code,e.value);
        if (e.value == 1 && st->presses > previous) physical = true;
    }
    if (physical && presented && !first_input) {
        boot_mark("/run/rotate-first-input");
        first_input = response_pending = true;
    }
}

/* A long press is delivered once, a second into the hold. In a game the normal
 * resident stop path flushes saves before the launcher requests poweroff. */
static bool shutdown_requested(void) { return unlink("/run/rotate-shutdown") == 0; }
bool device_power_pressed(void) { events(NULL); (void)plat_power_due(); return shutdown_requested(); }
void plat_input_flush(void)
{
    SDL_PumpEvents();
    SDL_FlushEvents(SDL_FIRSTEVENT,SDL_LASTEVENT);
    events(NULL);
    rg_drop(&external_pad);
    external_held = 0;
    plat_menu_forget();
}
void plat_input_settle(in_state *st) { plat_input_flush(); memset(st,0,sizeof *st); }
void plat_input_wait(unsigned ms)
{
    wdog_feed();
    ms = plat_input_wait_hook(plat_power_wait(ms));
    if (keys[2].fd < 0 && ms > 250) ms = 250;
    if (access("/run/rotate-shutdown", F_OK) == 0) return;
    bool local = charge_lock < 0 && keys[0].fd >= 0;
    struct pollfd wait_for[] = {keys[0],keys[1],keys[2],
        {local ? external_pad.watch : -1,POLLIN,0}, {local ? external_pad.fd : -1,POLLIN,0}};
    if (local) {
        if (external_pad.scan) ms = 0;
        else if (external_pad.watch < 0 && ms > 500) ms = 500;
    }
    if (poll(wait_for,5,(int)ms) > 0 && wait_for[2].revents) rotate_drain_watch(keys[2].fd);
}
void plat_input_poll(in_state *st)
{
    SDL_Event e;
    wdog_feed();
    memset(st->pressed,0,sizeof st->pressed);
    st->presses = 0; st->power_tap = false;
    if (plat_terminating()) st->quit_requested = true;
    plat_in_begin(st);
    while (SDL_PollEvent(&e)) if (e.type == SDL_QUIT) st->quit_requested = true;
    events(st);
    (void)plat_power_due();
    /* Woken with the screen dark: light it, or the handheld looks dead. */
    if (dark_lock >= 0 && slept_ms() > dark_slept + 100) st->pressed[IN_POWER] = true;
    if (charge_lock < 0 && keys[0].fd >= 0) {
        rg_poll(&external_pad);
        rg_navigation(&external_pad,&external_held,st);
    }
    if (shutdown_requested()) {
        if (st->presses < IN_COUNT) st->order[st->presses++] = IN_POWER;
        st->pressed[IN_POWER] = true;
    }
    plat_menu_after(st);
}

_Static_assert(PLAT_VOL_MAX == ROTATE_VOLUME_STEPS,"launcher volume scale");
static int bright, volume;
static const int ladder[] = ROTATE_LADDER;
_Static_assert(sizeof ladder / sizeof *ladder == PLAT_BRIGHT_MAX+1,"brightness range");
static bool dimmed, off;
static int bound(int n,int max) { return n<0 ? 0 : n>max ? max : n; }
int plat_brightness_get(void) { return bright; }
int plat_brightness_raw(int n) { return ladder[bound(n,PLAT_BRIGHT_MAX)]; }
static void light(void)
{
    if (getenv("SMACKLEOS_HEADLESS")) return;
    FILE *f = fopen("/sys/class/backlight/backlight/brightness","w");
    if (!f) { fprintf(stderr,"backlight: brightness unavailable\n"); return; }
    int written = fprintf(f,"%d\n",off ? 0 : ladder[dimmed ? 0 : bright]);
    if (fclose(f) || written < 0) fprintf(stderr,"backlight: brightness write failed\n");
}
void plat_backlight(bool on,const char *why)
{
    if (!on && dark_lock < 0 && (!strcmp(why,"charger dark") || !strcmp(why,"file transfer dark")))
    {
        dark_lock = rotate_begin_lock(ROTATE_CHARGE_FILE);
        dark_slept = slept_ms();
    }
    off = !on;
    light();
    if (on && dark_lock >= 0) {
        close(dark_lock);
        dark_lock = -1;
    }
}
void plat_backlight_dim(bool dim) { dimmed = dim; light(); }
void plat_brightness_set(int n)
{
    bright = bound(n,PLAT_BRIGHT_MAX);
    db_set_int(db_dev(),"brightness",bright);
    light();
}
void plat_brightness_nudge(int d)
{
    plat_brightness_set(bright+d);
    plat_osd_show(1,bright,PLAT_BRIGHT_MAX);
    rotate_say_level(false,bright,PLAT_BRIGHT_MAX);
}
int plat_volume_get(void) { return volume; }

/* aout_now already limits discovery to twice a second. Probe a new
 * connection once and back off if it appeared before ALSA was ready. */
static char dac_name[ROTATE_DAC_NAME];
const char *rotate_usb_pcm(void) { return dac_name; }
bool plat_usb_audio_present(void)
{
    static unsigned attempted;
    static bool usable;
    char current[ROTATE_DAC_NAME];
    if (getenv("SMACKLEOS_HEADLESS") || !rotate_dac_find(current)) {
        dac_name[0] = 0;
        usable = false;
        return false;
    }
    unsigned now = plat_now_ms();
    if (!strcmp(current,dac_name) && (usable || now-attempted < 5000)) return usable;
    attempted = now;
    snprintf(dac_name,sizeof dac_name,"%s",current);
    snd_pcm_t *pcm;
    usable = snd_pcm_open(&pcm,dac_name,SND_PCM_STREAM_PLAYBACK,SND_PCM_NONBLOCK) >= 0;
    if (usable) snd_pcm_close(pcm);
    return usable;
}

static void apply_volume(void)
{
    if (getenv("SMACKLEOS_HEADLESS")) return;
    snd_ctl_t *ctl;
    snd_pcm_t *pcm;
    if (!snd_pcm_open(&pcm,"default",SND_PCM_STREAM_PLAYBACK,SND_PCM_NONBLOCK)) snd_pcm_close(pcm);
    if (snd_ctl_open(&ctl,"hw:sprdphonesc2730",0) < 0) return;
    snd_ctl_elem_value_t *v;
    snd_ctl_elem_value_alloca(&v);
    snd_ctl_elem_value_set_interface(v,SND_CTL_ELEM_IFACE_MIXER);
    snd_ctl_elem_value_set_name(v,ROTATE_GAIN_NAME);
    snd_ctl_elem_value_set_integer(v,0,rotate_gain(volume));
    if (snd_ctl_elem_write(ctl,v) < 0) fprintf(stderr,"audio: softvol write failed\n");
    snd_ctl_close(ctl);
}
void plat_volume_set_pct(int pct)
{
    volume = (bound(pct,100)*PLAT_VOL_MAX+50)/100;
    db_set_int(db_dev(),"volume",volume);
    apply_volume();
}
void plat_volume_nudge(int d)
{
    plat_volume_set_pct((volume+d)*100/PLAT_VOL_MAX);
    plat_osd_show(2,volume,PLAT_VOL_MAX);
    rotate_say_level(true,volume,PLAT_VOL_MAX);
}
void plat_settings_init(void)
{
    bright = bound(db_get_int(db_dev(),"brightness",6),PLAT_BRIGHT_MAX);
    volume = bound(db_get_int(db_dev(),"volume",6),PLAT_VOL_MAX);
    light(); apply_volume();
}
static bool rotate_text(const char *path, char *out, size_t size)
{
    int fd = open(path, O_RDONLY | O_CLOEXEC);
    ssize_t n;
    if (fd < 0) return false;
    n = read(fd, out, size - 1);
    close(fd);
    out[n > 0 ? n : 0] = '\0';
    return n > 0;
}
/* The port's roles are the kernel's Type-C state machine's. usbrole's answers
 * in usbhost.c come from that here, its phone and handheld parts as they are. */
#define plat_usb_power usbrole_power
#define plat_usb_power_grant usbrole_power_grant
#define plat_usb_power_mode usbrole_power_mode
#define plat_usb_host_demand usbrole_host_demand
#include "usbhost.c"
#undef plat_usb_power
#undef plat_usb_power_grant
#undef plat_usb_power_mode
#undef plat_usb_host_demand
#define ROTATE_PORT "/sys/class/typec/port0"
static bool rotate_configured(void)
{
    char text[64];
    glob_t found;
    bool yes = !glob("/sys/class/udc/*/state", 0, NULL, &found) && found.gl_pathc == 1 &&
               rotate_text(found.gl_pathv[0], text, sizeof text) && link_udc_configured(text);
    globfree(&found);
    return yes;
}
static pid_t role_helper;
bool plat_usb_power(usb_power *out)
{
    static unsigned plug;
    static bool was;
    char role[32];
    memset(out, 0, sizeof *out);
    if (role_helper > 0 && waitpid(role_helper, NULL, WNOHANG)) role_helper = 0;
    if (!rotate_text(ROTATE_PORT "/power_role", role, sizeof role)) return false;
    bool there = !access(ROTATE_PORT "-partner", F_OK);
    if (there && !was) ++plug;
    was = there;
    out->known = out->automatic = true;
    out->plug = plug;
    out->host = there && strstr(role, "[source]");
    out->pin = out->host;
    out->vbus = there && !out->host;
    out->computer = out->vbus && rotate_configured();
    return true;
}
static void port_type(const char *type)
{
    int fd = open(ROTATE_PORT "/port_type", O_WRONLY | O_CLOEXEC);
    if (fd < 0) return;
    if (write(fd, type, strlen(type)) < 0) { /* the kernel keeps the role it has */ }
    close(fd);
}
/* A phone offers power itself, so this port gives it only when told to. The
 * choice is for one plug: both roles are allowed again as soon as something is
 * attached, which leaves that connection alone, so a charger works after it. */
bool plat_usb_host_demand(bool on)
{
    if (role_helper > 0) { kill(role_helper, SIGKILL); waitpid(role_helper, NULL, 0); }
    if ((role_helper = fork()) < 0) return false;
    if (!role_helper) {
        for (int fd = 3; fd < 1024; ++fd) close(fd);
        port_type(on ? "source" : "sink");
        for (int i = 0; i < (on ? 100 : 6000); ++i) {
            char role[32];
            usleep(100000);
            if (!access(ROTATE_PORT "-partner", F_OK) &&
                rotate_text(ROTATE_PORT "/power_role", role, sizeof role) &&
                strstr(role, on ? "[source]" : "[sink]")) { port_type("dual"); _exit(0); }
        }
        port_type("dual");
        _exit(0);
    }
    fprintf(stderr, "usb: this port %s power\n", on ? "gives" : "takes");
    return true;
}
/* The Link Cable's joiner is the host. Its own address could be the other
 * handheld's too, so it goes while it joins. */
void plat_cable_join(bool on)
{
    char cidr[40];
    char *drop[] = {"/sbin/ip", "addr", "flush", "dev", "usb0", NULL};
    char *back[] = {"/sbin/ip", "addr", "replace", cidr, "brd", "+", "dev", "usb0", NULL};
    snprintf(cidr, sizeof cidr, "%s/30", plat_cable_id()->addr);
    int bad = spawn_capture(on ? drop : back, NULL, 0, 3);
    fprintf(stderr, "link: usb0's own address %s (%d)\n", on ? "off" : "back", bad);
}
const char *plat_cable_addr(void) { return plat_cable_id()->addr; }
/* rotate-gadget keeps the gadget bound. The computer's network driver raises
 * the carrier, so a charger never counts as a link. */
bool plat_cable_link(char *addr, size_t n)
{
    char text[8];
    if (!rotate_text("/sys/class/net/usb0/carrier", text, sizeof text) || text[0] != '1' ||
        !plat_cable_id()->addr[0]) return false;
    if (addr && n) snprintf(addr, n, "%s", plat_cable_id()->addr);
    return true;
}
/* File Transfer's progress. An empty datagram makes the kernel resolve the
 * computer's address, which it answers whatever its firewall says. */
bool plat_cable_sense(link_sense *out)
{
    static unsigned asked;
    char text[4096], path[256];
    glob_t found;
    memset(out, 0, sizeof *out);
    if (!glob("/sys/class/udc/*/state", 0, NULL, &found) && found.gl_pathc == 1) {
        snprintf(path, sizeof path, "%s", found.gl_pathv[0]);
        out->configured = rotate_text(path, text, sizeof text) && link_udc_configured(text);
    }
    globfree(&found);
    out->computer = out->configured;
    out->carrier = out->configured && plat_cable_link(NULL, 0);
    if (!out->carrier) return true;
    out->address = rotate_text("/proc/net/arp", text, sizeof text) && link_arp_complete(text, "usb0", NULL, 0);
    unsigned now = plat_now_ms();
    if (!out->address && (!asked || now - asked >= 1000u)) {
        struct sockaddr_in to = {.sin_family = AF_INET, .sin_port = htons(9)};
        int fd = socket(AF_INET, SOCK_DGRAM | SOCK_CLOEXEC, 0);
        asked = now ? now : 1;
        if (fd >= 0) {
            if (inet_pton(AF_INET, plat_cable_id()->peer, &to.sin_addr) == 1 &&
                !setsockopt(fd, SOL_SOCKET, SO_BINDTODEVICE, "usb0", 5))
                (void)!sendto(fd, "", 0, MSG_DONTWAIT, (struct sockaddr *)&to, sizeof to);
            close(fd);
        }
    }
    return true;
}
bool plat_chip_temp(int *mc)
{
    int degrees = thermal_max_c(plat_profile()->thermal_zones,NULL);
    if (degrees < 0) return false;
    *mc = degrees * 1000;
    return true;
}
bool plat_battery(int *pct, bool *charging)
{
    return rotate_battery(pct, charging);
}

const char *plat_battery_info_path(void) { return ROTATE_FGU; }

bool plat_charge_read(ch_reading *r)
{
    *r = (ch_reading){ .kind = CH_UNKNOWN, .now_mah = -1, .full_mah = -1 };
    if (!rotate_battery(&r->pct, NULL) || !rotate_cable(&r->online, &r->full))
        return false;
    r->mv = rotate_battery_mv();
    int v;
    r->ma_known = rotate_pack_current(&v);
    if (r->ma_known) r->ma = v / 1000;
    /* A draining, empty pack must be able to leave the charging screen. */
    if (r->ma_known && v < 0 && (r->pct <= BATT_EMPTY_PCT ||
        (r->mv >= BATT_EMPTY_MV_FLOOR && r->mv < ROTATE_EMPTY_MV)))
        r->online = r->full = false;
    if (rotate_gauge_int(ROTATE_FGU "/charge_now", &v) && v >= 0)
        r->now_mah = v / 1000;
    /* A design capacity does not describe the remaining usable capacity. */
    if (rotate_gauge_int(ROTATE_FGU "/charge_full", &v) && v > 0)
        r->full_mah = v / 1000;
    return true;
}

/* The SC2355 WLAN driver and SDIO transport are built in. The shared
 * Wi-Fi code owns association via /etc/init.d/wpa_supplicant. */
bool plat_has_wifi(void) { return true; }

/* The hotspot asks each frame. The service loads the driver when Wi-Fi was
 * never on since boot, and clears a radio block. Closing wlan0 powers the
 * chip off, so hostapd's exit leaves nothing for the off call except a
 * service call that is still running. */
static long radio_child;
static bool radio_asked;
int plat_wifi_radio_on(void)
{
    int status;
    if (!radio_asked) {
        char *argv[] = {(char *)"/etc/init.d/wpa_supplicant", (char *)"radio", NULL};
        radio_child = spawn_child(argv);
        if (radio_child <= 0) return -1;
        radio_asked = true;
        return 0;
    }
    if (radio_child > 0) {
        if (!spawn_ended(radio_child, &status)) return 0;
        radio_child = 0;
        if (status) {
            radio_asked = false;
            return -1;
        }
    }
    return access("/sys/class/net/wlan0", F_OK) == 0 ? 1 : -1;
}
void plat_wifi_radio_off(void)
{
    for (int i = 0; radio_child > 0 && i < 750; ++i) {
        if (spawn_ended(radio_child, NULL)) break;
        usleep(20000);
    }
    radio_child = 0;
    radio_asked = false;
}

/* Only the standalone PICO-8 handoff needs SDL's GUID and CRC. Query them
 * lazily so other shelves and the first menu incur no joystick startup. */
const dev_sdl_pad *rotate_sdl_pad(void)
{
    static char guid[33], name[128], crc[5];
    static dev_sdl_pad pad;
    pad = (dev_sdl_pad){0};
    unlink("/run/rotate-sdl-pad");
    if (SDL_InitSubSystem(SDL_INIT_JOYSTICK) != 0) return NULL;
    int total = SDL_NumJoysticks();
    for (int i = 0; i < total; ++i) {
        const char *path = SDL_JoystickPathForIndex(i);
        const char *label = SDL_JoystickNameForIndex(i);
        if (!path || !label || strlen(label) >= sizeof name || strpbrk(label, ",\r\n\t")) continue;
        int fd = open(path, O_RDONLY | O_NONBLOCK | O_CLOEXEC);
        if (fd < 0) continue;
        unsigned char bits[KEY_MAX/8+1] = {0};
        int ok = rotate_node(fd) == ROTATE_PAD &&
                 ioctl(fd, EVIOCGBIT(EV_KEY, sizeof bits), bits) >= 0;
        close(fd);
        if (!ok) continue;
        /* SDL numbers keys from BTN_JOYSTICK in ascending order. */
        int up = 0;
        for (int code = BTN_JOYSTICK; code < BTN_DPAD_UP; ++code)
            if (bits[code/8] & (1u << (code%8))) ++up;
        if (up != 12 || !(bits[BTN_DPAD_UP/8] & (1u << (BTN_DPAD_UP%8))) ||
            !(bits[BTN_THUMBR/8] & (1u << (BTN_THUMBR%8)))) continue;
        SDL_JoystickGUID value = SDL_JoystickGetDeviceGUID(i);
        Uint16 checksum = 0;
        SDL_GetJoystickGUIDInfo(value, NULL, NULL, NULL, &checksum);
        SDL_JoystickGetGUIDString(value, guid, sizeof guid);
        snprintf(crc, sizeof crc, "%04x", (unsigned)checksum);
        strcpy(name, label);
        FILE *out = fopen("/run/rotate-sdl-pad.new", "w");
        if (!out) break;
        int wrote = fprintf(out, "%s,%s,\n%s\n%d\n", guid, name, crc, up);
        if (fclose(out) == 0 && wrote > 0 &&
            rename("/run/rotate-sdl-pad.new", "/run/rotate-sdl-pad") == 0)
            pad = (dev_sdl_pad){ guid, name, crc, up, 0 };
        else
            unlink("/run/rotate-sdl-pad.new");
        break;
    }
    SDL_QuitSubSystem(SDL_INIT_JOYSTICK);
    return pad.guid ? &pad : NULL;
}
