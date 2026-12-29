SUMMARY = "RG Rotate display discovery and optional Panfrost shader test"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/COPYING.MIT;md5=3da9cfbcb788c80a0384361b4de20420"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
inherit pkgconfig
SRC_URI = "file://rotate-display.c file://rotate-panel.h"
S = "${WORKDIR}"
DEPENDS = "libdrm virtual/libgbm virtual/egl virtual/libgles2"
RDEPENDS:${PN} += "mesa-megadriver"
do_compile() {
    ${CC} ${CFLAGS} ${LDFLAGS} rotate-display.c -o rotate-display $(pkg-config --cflags --libs libdrm gbm egl glesv2)
}
do_install() {
    install -Dm0755 rotate-display ${D}${sbindir}/rotate-display
}
