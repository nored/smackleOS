SUMMARY = "smackleOS port equalizer and ALSA regression checks for the RG Rotate"
LICENSE = "GPL-3.0-only & LGPL-2.1-or-later"
LIC_FILES_CHKSUM = "file://plastron/buildroot/package/smackleos-eq/src/LICENSE;md5=1ebbd3e34237af26da5dc08a4e440464 \
                    file://plastron/buildroot/package/smackleos-eq/src/ladspa.h;md5=46a700e608c8a650387033527fa6a120"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
FILESEXTRAPATHS:prepend := "/work/sources:"
SRC_URI = "file://zyperos-eq-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar \
           file://zyperos-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar;unpack=0 \
           file://rotate-eq-check file://rotate-mix-check.c"
S = "${WORKDIR}/zyperos-eq"
DEPENDS += "alsa-lib"
inherit smackle-rename
PACKAGES =+ "${PN}-check"
FILES:${PN} += "${libdir}/ladspa/smackleos_eq.so"
FILES:${PN}-check = "${libexecdir}/rotate/eq ${sbindir}/rotate-eq-check"
RDEPENDS:${PN} += "alsa-lib"
RDEPENDS:${PN}-check += "${PN} coreutils"

do_configure() {
    # Board DMA granularity and a private working directory per test.
    sed -i -e 's@/tmp/eqplugin-check-@./eqplugin-check-@' \
        -e 's/^#define PERIOD 512.*/#define PERIOD 480/' tools/eqplugin-check.c
    sed -i -e 's/512 \* 4, 512 \* 4/480 * 4, 480 * 4/' \
        -e 's/1024 \* 4, 2048 \* 4/960 * 4, 1920 * 4/' tools/pcm-dmixlike.c
    # The gain fixture must fail if its file-only configuration is missing.
    sed -i 's/snd_pcm_open(\&pcm, "default"/snd_pcm_open(\&pcm, "rotate_capture"/' tools/eqchain-gain.c
    grep -q 'snd_pcm_open(\&pcm, "rotate_capture"' tools/eqchain-gain.c
    grep -q '480 \* 4, 480 \* 4' tools/pcm-dmixlike.c
    grep -q '960 \* 4, 1920 \* 4' tools/pcm-dmixlike.c
    grep -qx '#define PERIOD 480' tools/eqplugin-check.c
    grep -q '"./eqplugin-check-' tools/eqplugin-check.c
    # The image has no source tree. Compile the numbers of src/boost.h in.
    tar -xOf ${WORKDIR}/zyperos-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar zyperos/src/boost.h > src/boost.h
    for name in BOOST_DB_CELL BOOST_VOL_CELLS; do
        value=$(sed -n "s/^#define $name  *\([0-9][0-9]*\).*/\1/p" src/boost.h)
        test -n "$value" || bbfatal "No $name in src/boost.h"
        sed -i "s/boost_define(\"$name\")/${value}L/g" tools/eqdsp-check.c
    done
    sed -i '/^static long boost_define(/,/^}/d' tools/eqdsp-check.c
    if grep -q boost_define tools/eqdsp-check.c; then bbfatal "Boost numbers not compiled in"; fi
}
do_compile() {
    ${CC} ${CFLAGS} ${LDFLAGS} -fPIC -shared -Isrc -o smackleos_eq.so \
        plastron/buildroot/package/smackleos-eq/src/smackleos_eq.c -lm
    ${NM} -D --defined-only smackleos_eq.so | grep -qw ladspa_descriptor || bbfatal "No LADSPA entry point"
    ${CC} ${CFLAGS} ${LDFLAGS} -o dsp tools/eqdsp-check.c -lm
    ${CC} ${CFLAGS} ${LDFLAGS} -o plugin tools/eqplugin-check.c -lm -ldl
    ${CC} ${CFLAGS} ${LDFLAGS} -o formats tools/eqchain-try.c -lasound
    ${CC} ${CFLAGS} ${LDFLAGS} -Isrc -o gain tools/eqchain-gain.c -lasound -lm
    ${CC} ${CFLAGS} ${LDFLAGS} -Isrc -o mix ${WORKDIR}/rotate-mix-check.c -lasound
    ${CC} ${CFLAGS} ${LDFLAGS} -fPIC -DPIC -shared -o libasound_module_pcm_dmixlike.so tools/pcm-dmixlike.c -lasound
}
do_install() {
    install -Dm0644 smackleos_eq.so ${D}${libdir}/ladspa/smackleos_eq.so
    install -Dm0755 ${WORKDIR}/rotate-eq-check ${D}${sbindir}/rotate-eq-check
    dst=${D}${libexecdir}/rotate/eq
    install -d "$dst"
    install -m0755 dsp plugin formats gain mix "$dst/"
    install -m0644 libasound_module_pcm_dmixlike.so "$dst/"
}
