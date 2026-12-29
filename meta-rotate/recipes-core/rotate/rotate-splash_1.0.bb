SUMMARY = "Boot picture from the initramfs until the launcher draws"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/COPYING.MIT;md5=3da9cfbcb788c80a0384361b4de20420"
SRC_URI = "file://rotate-splash.c file://rotate-logo.h"
S = "${WORKDIR}"
do_compile() {
    ${CC} ${CFLAGS} ${LDFLAGS} -Wall -Wextra -Werror rotate-splash.c -o rotate-splash
}
do_install() {
    install -Dm0755 rotate-splash ${D}${sbindir}/rotate-splash
}
