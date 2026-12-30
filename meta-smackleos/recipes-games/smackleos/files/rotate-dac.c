/* SPDX-License-Identifier: MIT */
/* --name is the standalone launcher's discovery hook. --check exercises
 * the actual target libasound configuration expander, without any PCM. */
#include "device/rotate-dac.h"
#include <alsa/asoundlib.h>
#include <stdlib.h>

#define CHECK(x) do { if (!(x)) { fprintf(stderr,"USB audio check line %d: %s\n",__LINE__,#x); exit(1); } } while (0)

static long number(snd_config_t *tree, const char *path)
{
    snd_config_t *item;
    long value;
    CHECK(!snd_config_search(tree,path,&item));
    CHECK(!snd_config_get_integer(item,&value));
    return value;
}

static void expect(snd_config_t *tree, const char *path, const char *value)
{
    snd_config_t *item;
    const char *text;
    CHECK(!snd_config_search(tree,path,&item));
    CHECK(!snd_config_get_string(item,&text) && !strcmp(text,value));
}

static void verify(snd_config_t *root, struct rotate_dac dac)
{
    char name[ROTATE_DAC_NAME];
    snd_config_t *pcm, *volume, *mix;
    CHECK(rotate_dac_name(&dac,name));
    CHECK(snd_config_search_definition(root,"pcm",name,&pcm)>=0);
    expect(pcm,"type","plug");
    CHECK(!snd_config_search(pcm,"slave.pcm",&volume));
    expect(volume,"type","softvol");
    expect(volume,"control.name","Rotate Playback Volume");
    expect(volume,"control.card","sprdphonesc2730");
    CHECK(number(volume,"control.count")==1 && number(volume,"resolution")==256);
    CHECK(!snd_config_search(volume,"slave.pcm",&mix));
    expect(mix,"type","dmix");
    CHECK(number(mix,"ipc_key")==dac.key && number(mix,"ipc_perm")==0600);
    CHECK(number(mix,"slave.pcm.card")==dac.card && number(mix,"slave.pcm.device")==dac.device);
    expect(mix,"slave.pcm.type","hw");
    CHECK(number(mix,"slave.rate")==48000 && number(mix,"slave.channels")==2);
    CHECK(number(mix,"slave.period_size")==512 && number(mix,"slave.buffer_size")==16384);
    snd_config_delete(pcm);
}

static void verify_eq(snd_config_t *root, const char *value)
{
    snd_config_t *expanded;
    CHECK(snd_config_search_definition(root,"pcm","smackleos_eq",&expanded)>=0);
    expect(expanded,"slave.pcm",value);
    snd_config_delete(expanded);
}

static void verify_port(snd_config_t *root, const char *eq_file, struct rotate_dac dac)
{
    snd_input_t *input;
    snd_config_t *local, *slave;
    char usb[ROTATE_DAC_NAME];
    CHECK(rotate_dac_name(&dac,usb));
    CHECK(snd_input_stdio_open(&input,eq_file,"r")>=0);
    CHECK(snd_config_load(root,input)>=0);
    snd_input_close(input);
    expect(root,"pcm.default.slave.pcm","smackleos_eq");
    const char *key="pcm.smackleos_eq.slave.pcm.default";
    expect(root,key,"plug:rotatevol");
    CHECK(snd_config_copy(&local,root)>=0);
    CHECK(snd_config_search(local,key,&slave)>=0);
    CHECK(snd_config_set_string(slave,usb)>=0);
    CHECK(unsetenv("ROTATE_OPENBOR_PCM")==0);
    expect(local,key,usb);
    verify_eq(local,usb);
    verify_eq(root,"plug:rotatevol");
    CHECK(setenv("ROTATE_OPENBOR_PCM",usb,1)==0);
    verify_eq(root,usb);
    CHECK(unsetenv("ROTATE_OPENBOR_PCM")==0);
    verify_eq(root,"plug:rotatevol");
    verify(local,dac);
    expect(root,key,"plug:rotatevol");
    snd_config_delete(local);
}

static void check(const char *file, const char *eq_file)
{
    unsigned c, d;
    const char *invalid[] = {"pcmC0D0c","pcmC1D1","pcmC-1D0p","pcmC32D0p",
                             "pcmC1D32p","pcmC01D0p","pcmC0D0p.","controlC2"};
    for (size_t i=0; i<sizeof invalid/sizeof *invalid; ++i)
        CHECK(!rotate_pcm_numbers(invalid[i],&c,&d));
    CHECK(rotate_pcm_numbers("pcmC12D3p",&c,&d) && c==12 && d==3);
    struct rotate_dac best={0};
    struct stat st={.st_ino=458,.st_mode=S_IFREG};
    rotate_dac_offer(&best,1,0,true,&st);
    st.st_mode=S_IFCHR;
    rotate_dac_offer(&best,0,3,false,&st);
    char name[ROTATE_DAC_NAME];
    CHECK(!rotate_dac_name(&best,name) && !name[0]);
    rotate_dac_offer(&best,12,3,true,&st);
    snd_input_t *input;
    snd_config_t *root;
    CHECK(!snd_input_stdio_open(&input,file,"r"));
    CHECK(!snd_config_top(&root));
    CHECK(!snd_config_load(root,input));
    snd_input_close(input);
    verify(root,best);
    rotate_dac_offer(&best,0,2,true,&st);
    rotate_dac_offer(&best,0,5,true,&st);
    rotate_dac_offer(&best,1,0,true,&st);
    CHECK(best.card==0 && best.device==2);
    verify(root,best);
    struct rotate_dac again={0};
    rotate_dac_offer(&again,0,2,true,&st);
    CHECK(again.key==best.key);
    again=(struct rotate_dac){0};
    st.st_ino++;
    rotate_dac_offer(&again,0,2,true,&st);
    CHECK(again.key!=best.key);
    verify(root,again);
    verify_port(root,eq_file,again);
    snd_config_delete(root);
    puts("PASS Rotate USB audio");
}

int main(int argc, char **argv)
{
    if (argc==2 && !strcmp(argv[1],"--name")) {
        char name[ROTATE_DAC_NAME];
        if (!rotate_dac_find(name)) return 1;
        puts(name);
    } else if (argc==4 && !strcmp(argv[1],"--check")) {
        check(argv[2],argv[3]);
    } else return 2;
    return 0;
}
