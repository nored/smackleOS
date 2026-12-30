SUMMARY = "smackleOS Flash Drive for the RG Rotate games partition"
LICENSE = "GPL-3.0-or-later"
LIC_FILES_CHKSUM = "file://LICENSE;md5=1ebbd3e34237af26da5dc08a4e440464"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
DEPENDS = "libdrm"
RDEPENDS:${PN} = "rotate-games"
inherit pkgconfig smackle-rename
FILESEXTRAPATHS:prepend := "/work/sources:"
SRC_URI = "file://zyperos-usbdrive-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar \
           file://rotate-usbdrive.patch file://panel_rotate.c file://usbdrive-rgrotate.h"
PLASTRON = "${WORKDIR}/zyperos-usbdrive/plastron/buildroot/package"
S = "${PLASTRON}/usbdrive/src"
do_compile() {
    ${CC} ${CFLAGS} ${LDFLAGS} -Wall -Wextra \
        -DUSBDRIVE_FACTS='"${WORKDIR}/usbdrive-rgrotate.h"' \
        -I${S} -I${PLASTRON}/cardslot/src -I${PLASTRON}/splash/src \
        -o usbdrive usbdrive.c drive.c drivestat.c atlas.c cfgaside.c hostport.c gbind.c \
        luns.c second.c ${WORKDIR}/panel_rotate.c $(pkg-config --cflags --libs libdrm)
}
do_install() {
    install -Dm0755 usbdrive ${D}${sbindir}/usbdrive
}
