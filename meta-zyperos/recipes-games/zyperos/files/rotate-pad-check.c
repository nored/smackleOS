/* SPDX-License-Identifier: MIT */
/* G4. Exercise the shipping decoder on pipes only, without host input. */
#include <stdio.h>
#include "rotate-guest.h"

#define CHECK(x) do { if (!(x)) { fprintf(stderr,"gamepad check failed at %d: %s\n",__LINE__,#x); exit(1); } } while (0)
#define EVENT(t,c,v) ((struct input_event){ .type=(t), .code=(c), .value=(v) })

static void bit(unsigned long *a, unsigned code)
{
    const unsigned bits = sizeof(*a)*8;
    a[code/bits] |= 1ul << (code%bits);
}

static void selection(void)
{
    unsigned long k[RG_WORDS(KEY_CNT)] = {0}, a[RG_WORDS(ABS_CNT)] = {0};
    bit(k,BTN_SOUTH);
    bit(k,BTN_EAST);
    CHECK(!rg_accept(BUS_USB,k,a));
    bit(a,ABS_HAT0X);
    CHECK(!rg_accept(BUS_USB,k,a));
    bit(a,ABS_HAT0Y);
    CHECK(rg_accept(BUS_USB,k,a) && rg_accept(BUS_BLUETOOTH,k,a));
    CHECK(!rg_accept(BUS_HOST,k,a) && !rg_accept(BUS_VIRTUAL,k,a));
    memset(a,0,sizeof a);
    bit(k,BTN_DPAD_UP); bit(k,BTN_DPAD_DOWN);
    bit(k,BTN_DPAD_LEFT); bit(k,BTN_DPAD_RIGHT);
    CHECK(rg_accept(BUS_USB,k,a));
    CHECK(rg_multiplayer("NES",0) && rg_multiplayer("PS1",2));
    CHECK(!rg_multiplayer("NES",1) && !rg_multiplayer("GB",2) && !rg_multiplayer(NULL,0));
    CHECK(rg_available(false,false) && !rg_available(false,true) &&
          !rg_available(true,false) && !rg_available(true,true));
}

static int channel(int *fd)
{
    int ends[2];
    CHECK(pipe(ends) == 0);
    CHECK(fcntl(ends[0],F_SETFL,O_NONBLOCK) == 0);
    *fd = ends[0];
    return ends[1];
}

static void send_event(int fd, struct input_event e)
{
    CHECK(write(fd,&e,sizeof e) == (ssize_t)sizeof e);
}

static void sample(struct rg_pad *p)
{
    CHECK(p->watch >= 0 && p->fd >= 0 && !p->scan);
    rg_poll(p);
}

int main(void)
{
    selection();
    struct rg_pad p = RG_PAD_INIT;
    int event = channel(&p.fd), watch = channel(&p.watch);
    p.scan = false;
    p.quiet = true;
    const struct input_event sync = EVENT(EV_SYN,SYN_REPORT,0);
    send_event(event,EVENT(EV_KEY,BTN_SOUTH,1));
    send_event(event,sync);
    sample(&p);
    CHECK(p.quiet && !p.current.pad && !p.pressed);
    send_event(event,EVENT(EV_KEY,BTN_SOUTH,0));
    send_event(event,sync);
    sample(&p);
    CHECK(!p.quiet && !p.current.pad && !p.pressed);
    unsigned seen = 0;
    for (unsigned i = 0; i < RG_BUTTONS; ++i) {
        send_event(event,EVENT(EV_KEY,rg_codes[i],1));
        sample(&p);
        CHECK(!p.current.pad && !p.pressed);
        send_event(event,sync);
        sample(&p);
        CHECK(p.current.pad == RG_BIT(i) && p.pressed == p.current.pad);
        unsigned mapped = rg_canonical(p.current.pad);
        CHECK(mapped && !(mapped & (mapped-1)) && !(mapped & (seen | DIATOM_BIT(DIATOM_BTN_MENU))));
        seen |= mapped;
        CHECK(rg_player_two(&p,RETRO_DEVICE_JOYPAD,0,i,false) == 1);
        CHECK((uint16_t)rg_player_two(&p,RETRO_DEVICE_JOYPAD,0,RETRO_DEVICE_ID_JOYPAD_MASK,false) == RG_BIT(i));
        send_event(event,EVENT(EV_KEY,rg_codes[i],0));
        send_event(event,sync);
        sample(&p);
        CHECK(!p.current.pad && !p.pressed);
    }
    send_event(event,EVENT(EV_KEY,BTN_EAST,1));
    send_event(event,sync);
    send_event(event,EVENT(EV_KEY,BTN_EAST,0));
    send_event(event,sync);
    sample(&p);
    CHECK(!p.current.pad && p.nav_pressed == RG_BIT(RG_A) &&
          rg_player_two(&p,RETRO_DEVICE_JOYPAD,0,RETRO_DEVICE_ID_JOYPAD_A,true));
    p.xpad = true;
    send_event(event,EVENT(EV_KEY,BTN_X,1));
    send_event(event,sync);
    sample(&p);
    CHECK(p.current.pad == RG_BIT(RG_Y));
    send_event(event,EVENT(EV_KEY,BTN_X,0));
    send_event(event,EVENT(EV_KEY,BTN_Y,1));
    send_event(event,sync);
    sample(&p);
    CHECK(p.current.pad == RG_BIT(RG_X));
    send_event(event,EVENT(EV_KEY,BTN_Y,0));
    send_event(event,sync);
    sample(&p);
    CHECK(!p.current.pad);
    p.xpad = false;
    p.abs[ABS_X] = (struct input_absinfo){.minimum=-32768,.maximum=32767};
    p.abs[ABS_RY] = p.abs[ABS_X];
    p.abs[ABS_Z].maximum = 255;
    p.abs[ABS_GAS].maximum = 255;
    send_event(event,EVENT(EV_ABS,ABS_X,100));
    send_event(event,sync);
    sample(&p);
    CHECK(!p.current.axis[0] && !p.nav_pressed);
    send_event(event,EVENT(EV_ABS,ABS_HAT0Y,-1));
    send_event(event,EVENT(EV_ABS,ABS_X,32767));
    send_event(event,EVENT(EV_ABS,ABS_RY,-32768));
    send_event(event,EVENT(EV_ABS,ABS_Z,255));
    send_event(event,EVENT(EV_ABS,ABS_GAS,128));
    send_event(event,sync);
    sample(&p);
    CHECK(p.current.pad == (RG_BIT(RG_UP)|RG_BIT(RG_L2)));
    CHECK(p.current.nav == (p.current.pad|RG_BIT(RG_RIGHT)));
    CHECK(rg_player_two(&p,RETRO_DEVICE_ANALOG,0,0,false) == 32767);
    CHECK(rg_player_two(&p,RETRO_DEVICE_ANALOG,1,1,false) == -32767);
    CHECK(rg_analog(&p.current,RETRO_DEVICE_INDEX_ANALOG_BUTTON,RG_L2) == 32767);
    CHECK(p.current.trigger[1] > 0 && p.current.trigger[1] < 16384);
    send_event(event,EVENT(EV_SYN,SYN_DROPPED,0));
    sample(&p);
    CHECK(p.fd < 0 && p.scan && !p.pressed && !p.current.nav && !p.current.axis[0]);
    close(event);
    event = channel(&p.fd);
    p.scan = false;
    p.quiet = true;
    p.abs[ABS_Y] = (struct input_absinfo){.minimum=-32768,.maximum=32767,.value=14000};
    rg_report(&p);
    CHECK(p.quiet && !p.current.axis[1]);
    send_event(event,EVENT(EV_ABS,ABS_Y,0));
    send_event(event,sync);
    send_event(event,EVENT(EV_KEY,BTN_EAST,1));
    send_event(event,sync);
    sample(&p);
    CHECK(!p.quiet && p.current.pad == RG_BIT(RG_A));
    close(event);
    sample(&p);
    CHECK(p.fd < 0 && p.scan && !p.current.pad && !p.nav_pressed);
    event = channel(&p.fd);
    p.scan = false;
    p.resume_wd = 3;
    struct inotify_event wake = {.wd=3,.mask=IN_MOVED_TO,.len=16};
    const char name[16] = "rotate-resume";
    CHECK(write(watch,&wake,sizeof wake) == (ssize_t)sizeof wake);
    CHECK(write(watch,name,sizeof name) == (ssize_t)sizeof name);
    send_event(event,EVENT(EV_KEY,BTN_SELECT,1));
    send_event(event,sync);
    sample(&p);
    CHECK(p.fd < 0 && p.scan && !p.current.pad && !p.pressed);
    rg_end(&p);
    close(event);
    close(watch);
    puts("PASS Rotate external gamepad");
    return 0;
}
