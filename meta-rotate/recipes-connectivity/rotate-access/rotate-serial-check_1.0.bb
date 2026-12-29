SUMMARY = "Private raw USB terminal check for G4"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/COPYING.MIT;md5=3da9cfbcb788c80a0384361b4de20420"
COMPATIBLE_MACHINE = "^rg-rotate$"
SRC_URI = "file://rotate-serial-check.c file://rotate-serial.c"
inherit nopackages
S = "${WORKDIR}"
SYSROOT_DIRS = "/sysroot-only/rotate-serial"
do_compile() {
    ${CC} ${CFLAGS} -std=gnu11 -Wall -Wextra -Werror -o check rotate-serial-check.c ${LDFLAGS} -lutil
}
do_install() {
    install -Dm0755 check "${D}/sysroot-only/rotate-serial/check"
}
