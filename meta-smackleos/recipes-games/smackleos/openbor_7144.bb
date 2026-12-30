SUMMARY = "OpenBOR standalone engine for the OpenBOR shelf"
PACKAGE_ARCH = "${MACHINE_ARCH}"
COMPATIBLE_MACHINE = "^rg-rotate$"
LICENSE = "BSD-3-Clause & MIT"
LIC_FILES_CHKSUM = "file://LICENSE;md5=0033c46534686d23c5f0d02bbe2f512d \
                    file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"
FILESEXTRAPATHS:prepend := "${ROTATE_INPUT_DIR}:"
SRCREV = "b8303cce992a0db93c3a465df3c943942fe322f8"
SRC_URI = "https://codeload.github.com/DCurrent/openbor/tar.gz/${SRCREV};downloadfilename=openbor-${SRCREV}.tar.gz \
           file://rotate-openbor.patch file://rotate-openbor-version.h \
           file://rotate-openbor-pad.c file://rotate-dac.h file://rotate-evdev.h file://rotate-pulse.h"
SRC_URI[sha256sum] = "8a21e40b31bf04fd5212d1bb86452f1843fcd0e8a54d073e474e51f4fc130973"
S = "${WORKDIR}/openbor-${SRCREV}"
inherit pkgconfig
DEPENDS += "libsdl2 libpng zlib libogg libvorbis libvpx"
APPDIR = "/mnt/SDCARD/smackleOS/openbor"
FILES:${PN} += "${APPDIR}"

do_configure() {
    install -m0644 ${WORKDIR}/rotate-openbor-version.h ${S}/engine/version.h
    install -m0644 ${WORKDIR}/rotate-openbor-pad.c ${WORKDIR}/rotate-dac.h ${WORKDIR}/rotate-evdev.h ${WORKDIR}/rotate-pulse.h ${S}/engine/sdl/
}
do_compile() {
    # The upstream final target invokes a complete strip command. Package
    # the intermediate ELF so OE handles debug splitting and stripping.
    oe_runmake -C ${S}/engine BUILD_LINUX_LE_arm=1 SDKPATH="${RECIPE_SYSROOT}" \
        RPATH_LIBS= PREFIX="${TARGET_PREFIX}" CC="${CC}" AR="${AR}" OpenBOR.elf
}
do_install() {
    ${READELF} -h engine/OpenBOR.elf | grep -q 'Machine:.*AArch64' || bbfatal "Wrong OpenBOR architecture"
    ${READELF} -d engine/OpenBOR.elf > ${T}/openbor.dynamic
    if grep -Eq 'RPATH|RUNPATH' ${T}/openbor.dynamic; then
        bbfatal "OpenBOR embeds a library search path"
    fi
    for lib in libvpx.so libSDL2-2.0.so libpng16.so; do
        grep 'NEEDED' ${T}/openbor.dynamic | grep -Fq "[$lib." || bbfatal "OpenBOR missing $lib"
    done
    install -Dm0755 engine/OpenBOR.elf ${D}${APPDIR}/OpenBOR
    install -m0644 LICENSE ${D}${APPDIR}/LICENSE
}
