// SPDX-License-Identifier: GPL-3.0-only
/* Exercise the installed profile and input consumers with no hardware access. */
#include <stdio.h>
#include "rotate-ssh.h"
#include <stdlib.h>
#include <unistd.h>
#include "inengine.h"
#include "device/evcode_linux.h"
#include "device/rotate-evdev.h"
#include "rotate-home.h"
#include "rotate-port-order.h"
#include "padmap.h"

#define CHECK(x) do { if (!(x)) { fprintf(stderr, "input check line %d: %s\n", __LINE__, #x); exit(1); } } while (0)
#define PROFILE device_profile_rgrotate
static const struct { int code; in_button logical; int game; } expected[] = {
    {BTN_DPAD_UP, IN_UP, DIATOM_BTN_UP}, {BTN_DPAD_DOWN, IN_DOWN, DIATOM_BTN_DOWN},
    {BTN_DPAD_LEFT, IN_LEFT, DIATOM_BTN_LEFT}, {BTN_DPAD_RIGHT, IN_RIGHT, DIATOM_BTN_RIGHT},
    {BTN_SOUTH, IN_ACCEPT, DIATOM_BTN_A}, {BTN_EAST, IN_BACK, DIATOM_BTN_B},
    {BTN_NORTH, IN_X, DIATOM_BTN_X}, {BTN_WEST, IN_Y, DIATOM_BTN_Y},
    {BTN_TL, IN_L1, DIATOM_BTN_L1}, {BTN_TR, IN_R1, DIATOM_BTN_R1},
    {BTN_TL2, IN_L2, DIATOM_BTN_L2}, {BTN_TR2, IN_R2, DIATOM_BTN_R2},
    {BTN_SELECT, IN_SELECT, DIATOM_BTN_SELECT}, {BTN_START, IN_START, DIATOM_BTN_START},
    {BTN_MODE, IN_MENU, DIATOM_BTN_MENU}, {BTN_THUMBR, IN_R3, DIATOM_BTN_R3},
    {KEY_VOLUMEUP, IN_VOLUP, -1}, {KEY_VOLUMEDOWN, IN_VOLDN, -1}, {KEY_POWER, IN_POWER, -1}
};

static unsigned presses[IN_COUNT], battery;
static bool held[IN_COUNT];
static void press(void *ctx, in_button b) { (void)ctx; presses[b]++; }
static void hold(void *ctx, in_button b, bool down) { (void)ctx; held[b] = down; }
static void set(void *ctx, in_button b, bool down) { hold(ctx,b,down); if (down) press(ctx,b); }
static void hand(void *ctx, in_button b, bool down) { (void)ctx; (void)b; (void)down; }
static void gauge(void) { battery++; }
static const ie_sink sink = { .set=set, .hold=hold, .press=press, .hand=hand };

/* Replace the SDL state wrapper with its inengine sink, keeping
 * the real launcher adapter, profile and source aggregation. */
typedef inengine in_state;
static void plat_key(in_state *st, in_button b, bool down)
{
    ie_button(st,&sink,b,down);
}
#include "device/rotate-nav.h"

static void external_navigation(void)
{
    inengine e = { .battery=gauge };
    ie_init(&e,&PROFILE);
    struct rg_pad p = RG_PAD_INIT;
    unsigned previous = 0;
    memset(held,0,sizeof held);
    memset(presses,0,sizeof presses);
    CHECK(ie_key(&e,&sink,BTN_SOUTH,1));
    CHECK(held[IN_ACCEPT] && presses[IN_ACCEPT] == 1);
    p.current.nav = RG_BIT(RG_B) | RG_BIT(RG_LEFT);
    rg_navigation(&p,&previous,&e);
    CHECK(held[IN_LEFT] && presses[IN_ACCEPT] == 1);
    rg_drop(&p);
    rg_navigation(&p,&previous,&e);
    CHECK(!held[IN_LEFT] && held[IN_ACCEPT]);
    CHECK(ie_key(&e,&sink,BTN_SOUTH,0) && !held[IN_ACCEPT]);
    p.nav_pressed = RG_BIT(RG_A);
    rg_navigation(&p,&previous,&e);
    CHECK(presses[IN_BACK] == 1 && !held[IN_BACK]);
    CHECK(!presses[IN_POWER] && !presses[IN_MENU]);
    puts("PASS Rotate external navigation");
}

static void profile(void)
{
    const dev_input *input = &PROFILE.input;
    padmap_row map[19];
    CHECK(input->n_keys == 19 && PROFILE.n_buttons == 19);
    CHECK(padmap_build(input->keys, input->n_keys, map) == 16);
    for (size_t i = 0; i < sizeof expected / sizeof *expected; ++i) {
        int code = expected[i].code, found = 0;
        in_button b = expected[i].logical;
        CHECK(ie_code(&PROFILE, code) == b);
        CHECK(dev_code_of(input, b) == code);
        CHECK(padmap_btn(b) == expected[i].game);
        for (int j=0; j<16; j++) if (map[j].code == code) {
            CHECK(map[j].btn == expected[i].game);
            found++;
        }
        CHECK(found == (expected[i].game >= 0));
        found = 0;
        for (int j=0; j<PROFILE.n_buttons; ++j) found += PROFILE.buttons[j].id == b;
        CHECK(found == 1);
    }
    CHECK(zychord_btn_of_as(input, BTN_THUMBR, IN_R3) == ZC_MENU);
    CHECK(zychord_btn_of_as(input, BTN_THUMBR, IN_NONE) == ZC_NONE);
    CHECK(zychord_btn_of_as(input, BTN_SELECT, IN_SELECT) == ZC_SELECT);
    CHECK(zychord_btn_of(input, BTN_MODE) == ZC_MENU && zychord_btn_of(input, BTN_START) == ZC_START);
    CHECK(mb_offered(&PROFILE, MB_R3) && !mb_offered(&PROFILE, MB_L3));
    CHECK(mb_default(&PROFILE) == MB_OWN && mb_offered(&PROFILE, MB_SELECT));
}

static int sequence(struct input_event *events, size_t count)
{
    int fd[2];
    CHECK(pipe(fd) == 0);
    CHECK(write(fd[1], events, count * sizeof(*events)) == (ssize_t)(count * sizeof(*events)));
    close(fd[1]);
    return fd[0];
}
#define EV(t,kind,c,v) { .input_event_usec=(t), .type=(kind), .code=(c), .value=(v) }

static void launcher(void)
{
    inengine e = { .battery=gauge };
    ie_init(&e, &PROFILE);
    struct rotate_reader reader = {0};
    struct input_event pad[] = {
        EV(100, EV_KEY, BTN_MODE, 1), EV(300, EV_KEY, BTN_MODE, 0),
        EV(500, EV_SYN, SYN_DROPPED, 0), EV(550, EV_KEY, BTN_SOUTH, 1),
        EV(600, EV_SYN, SYN_REPORT, 0), EV(700, EV_KEY, BTN_EAST, 1),
        EV(800, EV_KEY, BTN_EAST, 0)
    };
    struct input_event system[] = {
        EV(100, EV_KEY, KEY_VOLUMEUP, 1), EV(200, EV_KEY, KEY_VOLUMEUP, 2),
        EV(400, EV_KEY, KEY_VOLUMEUP, 0)
    };
    int a = sequence(pad, sizeof pad / sizeof *pad);
    int b = sequence(system, sizeof system / sizeof *system);
    struct input_event event;
    unsigned losses = 0;
    while (rotate_next(&reader, a, b, &event) >= 0) {
        if (event.type == EV_SYN) {
            CHECK(event.code == SYN_DROPPED && event.input_event_usec == 600);
            losses++;
            ie_forget(&e);
        } else CHECK(ie_key(&e, &sink, event.code, event.value));
    }
    close(a); close(b);
    CHECK(losses == 1 && !presses[IN_ACCEPT] && presses[IN_BACK] == 1);
    CHECK(presses[IN_BRIGHTUP] == 1 && !presses[IN_VOLUP] && !presses[IN_MENU]);
    CHECK(!held[IN_BRIGHTUP] && !held[IN_MENU]);
    ie_key(&e,&sink,BTN_TL2,1); ie_key(&e,&sink,BTN_TR2,1);
    ie_key(&e,&sink,BTN_TL2,0); ie_key(&e,&sink,BTN_TR2,0);
    CHECK(battery == 1 && !presses[IN_L2] && !presses[IN_R2]);
    ie_key(&e,&sink,BTN_TL2,1); ie_key(&e,&sink,BTN_TL2,0);
    CHECK(presses[IN_L2] == 1);
    ie_poll_begin(&e,&sink);
    CHECK(!held[IN_L2]);
    ie_menu_as(&e,&sink,IN_R3);
    ie_key(&e,&sink,BTN_THUMBR,1); ie_key(&e,&sink,BTN_THUMBR,0);
    CHECK(presses[IN_MENU] == 1 && !presses[IN_R3]);
}

static void overlay(int code, in_button as)
{
    pkkeys k;
    pk_step steps[PK_PASS_MAX + PK_WAITING];
    rotate_home h;
    rotate_home_reset(&h, false);
    pkkeys_init(&k);
    pkkeys_use(&k, &PROFILE.input);
    pkkeys_menu_as(&k, as);
    CHECK(rotate_home_idle(&h, &k));
    pk_key down = { 100000, code, 1 };
    rotate_home_event(&h, &PROFILE.input, code, 1, 100);
    CHECK(!rotate_home_idle(&h, &k));
    CHECK(pkkeys_pass(&k, &down, 1, INT64_MAX, 100, steps, PK_PASS_MAX + PK_WAITING) == 0);
    if (as == IN_SELECT) {
        CHECK(!k.menu_held);
        pkkeys_tick(&k, 100 + MB_HOLD_MS, steps, PK_KEYS);
    }
    CHECK(k.menu_held);
    pk_key start = { 1200000, BTN_START, 1 };
    CHECK(pkkeys_pass(&k, &start, 1, INT64_MAX, 1200, steps, PK_PASS_MAX + PK_WAITING) == 0);
    CHECK(rotate_home_wait(&h, &k, 1200 + HOME_HOLD_MS - 1) == 1);
    CHECK(rotate_home_wait(&h, &k, 1200 + HOME_HOLD_MS) == 0);
    pk_key up = { 2199000, code, 0 };
    CHECK(pkkeys_pass(&k, &up, 1, 2198000, 2200, steps, PK_PASS_MAX + PK_WAITING) == 0);
    CHECK(rotate_home_wait(&h, &k, 2200) == -1);
    CHECK(pkkeys_pass(&k, &up, 0, INT64_MAX, 2200, steps, PK_PASS_MAX + PK_WAITING) == 0);
    CHECK(!k.home && !pkkeys_menu_tapped(&k));
}

static void recovery(void)
{
    rotate_home h;
    rotate_home_reset(&h, false);
    rotate_home_event(&h, &PROFILE.input, BTN_SELECT, 1, 0);
    rotate_home_event(&h, &PROFILE.input, BTN_START, 1, 10);
    rotate_home_event(&h, &PROFILE.input, BTN_SOUTH, 1, 20);
    CHECK(!zyrescue_due(&h.rescue, 11000));
    rotate_home_event(&h, &PROFILE.input, BTN_SOUTH, 0, 11000);
    CHECK(zyrescue_wait(&h.rescue, 11000) == ZYRESCUE_MS);
    CHECK(!zyrescue_due(&h.rescue, 20999) && zyrescue_due(&h.rescue, 21000));
    CHECK(!zyrescue_due(&h.rescue, 21001));
    rotate_home_reset(&h, true);
    CHECK(h.blocked && zyrescue_wait(&h.rescue, 31000) == -1);
    rotate_home_event(&h, &PROFILE.input, BTN_SELECT, 1, 31001);
    CHECK(h.blocked);
    rotate_home_event(&h, &PROFILE.input, BTN_SELECT, 0, 31002);
    CHECK(!h.blocked);
}

static void ssh_display(void)
{
    char parts[7][11], line[128], joined[69] = "";
    const char key[] = "AAAAC3NzaC1lZDI1NTE5AAAAI" "abcD0+/xyZ" "A9FCaZbG8x" "abcdefghij" "0923456789" "xyz";
    CHECK(strlen(key) == 68);
    snprintf(line, sizeof line, "ssh-ed25519 %s local-comment\n", key);
    CHECK(rotate_key_parts(line, parts));
    for (int i = 0; i < 7; ++i) {
        CHECK(strlen(parts[i]) == (i == 6 ? 8 : 10));
        memcpy(joined + i*10, parts[i], strlen(parts[i]));
    }
    CHECK(!strcmp(joined,key));
    CHECK(!rotate_key_parts("ssh-ed25519 short", parts));
    CHECK(!rotate_key_parts("other", parts));
    line[12+67] = ' ';
    CHECK(!rotate_key_parts(line, parts));
    puts("PASS SSH display chunks");
}

static void port_order(void)
{
    struct rotate_order order = {0};
    char line[64];
    rotate_order_offer(&order, -1, "/dev/input/event0");
    rotate_order_offer(&order, ROTATE_SYSTEM, "/dev/input/event1");
    CHECK(!rotate_order_line(&order, "/dev/input/event2", line) && !*line);
    rotate_order_offer(&order, ROTATE_PAD, "/dev/input/event17");
    CHECK(rotate_order_line(&order, NULL, line) == 1 && !strcmp(line, "/dev/input/event17"));
    CHECK(rotate_order_line(&order, "/dev/input/event2", line) == 2);
    CHECK(!strcmp(line, "/dev/input/event17:/dev/input/event2"));
    char dir[] = "/tmp/rotate-order-check.XXXXXX";
    CHECK(mkdtemp(dir) != NULL);
    int fd = open(dir, O_DIRECTORY | O_RDONLY | O_CLOEXEC | O_NOFOLLOW);
    CHECK(fd >= 0);
    CHECK(rotate_order_publish(fd, &order, "/dev/input/event2"));
    CHECK(!rotate_pair_accepted(fd));
    int ready = openat(fd, "ready", O_RDONLY | O_CLOEXEC | O_NOFOLLOW);
    char record[64] = {0};
    CHECK(ready >= 0 && read(ready, record, sizeof record) == (ssize_t)(strlen(line) + 1));
    CHECK(!strcmp(record, "/dev/input/event17:/dev/input/event2\n"));
    CHECK(close(ready) == 0);
    CHECK(renameat(fd, "ready", fd, "paired") == 0 && rotate_pair_accepted(fd));
    CHECK(unlinkat(fd, "paired", 0) == 0);
    CHECK(!rotate_order_publish(fd, &order, NULL) && !rotate_pair_accepted(fd));
    CHECK(unlinkat(fd, "ready", 0) == 0);
    CHECK(close(fd) == 0 && rmdir(dir) == 0);
    const char *invalid[] = {"", "/dev/input/js0", "/dev/input/event", "/dev/input/event00",
                             "/dev/input/event17", "/dev/input/event2:/dev/input/event0",
                             "/dev/input/event0\n", "/dev/input/event00000000001"};
    for (unsigned i = 0; i < sizeof invalid / sizeof *invalid; ++i)
        CHECK(rotate_order_line(&order, invalid[i], line) == 1 && !strcmp(line, order.local));
    rotate_order_offer(&order, ROTATE_PAD, "/dev/input/event3");
    CHECK(!rotate_order_line(&order, "/dev/input/event2", line) && !*line);
    CHECK(!rotate_pair_accepted(-1));
    puts("PASS Rotate standalone pad order");
}

int main(void)
{
    port_order();
    ssh_display();
    profile();
    launcher();
    overlay(BTN_MODE, IN_NONE);
    overlay(BTN_THUMBR, IN_R3);
    overlay(BTN_SELECT, IN_SELECT);
    recovery();
    external_navigation();
    puts("PASS Rotate input model");
    return 0;
}
