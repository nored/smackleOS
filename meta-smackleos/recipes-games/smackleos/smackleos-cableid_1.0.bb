SUMMARY = "USB cable address, MACs and DHCP file of one handheld"
# Separate from the launcher so the gadget works on a system without it.
LICENSE = "GPL-3.0-only"
LIC_FILES_CHKSUM = "file://LICENSE;md5=1ebbd3e34237af26da5dc08a4e440464"
COMPATIBLE_MACHINE = "^rg-rotate$"
FILESEXTRAPATHS:prepend := "/work/sources:"
SRC_URI = "file://zyperos-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar \
           file://zyperos-ui-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar"
S = "${WORKDIR}/zyperos"
inherit smackle-rename
do_configure[noexec] = "1"
do_compile() {
    install -d ${B}/cable/tools ${B}/cable/src
    install -m0644 ${WORKDIR}/zyperos-ui/tools/cableid.c ${B}/cable/tools/
    install -m0644 ${S}/src/cableid.c ${S}/src/cableid.h ${B}/cable/src/
    cd ${B}/cable
    ${CC} ${CFLAGS} -std=gnu11 -D_GNU_SOURCE -Wall -Wextra -Werror ${LDFLAGS} -o cableid tools/cableid.c src/cableid.c
}
do_install() {
    install -Dm0755 ${B}/cable/cableid ${D}${libdir}/smackleos/cableid
}
FILES:${PN} = "${libdir}/smackleos/cableid"
