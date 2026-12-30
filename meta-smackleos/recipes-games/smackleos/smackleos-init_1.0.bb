SUMMARY = "smackleOS compressed swap and battery history for RG Rotate"
LICENSE = "GPL-3.0-only"
LIC_FILES_CHKSUM = "file://LICENSE;md5=1ebbd3e34237af26da5dc08a4e440464"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
FILESEXTRAPATHS:prepend := "/work/sources:${ROTATE_INPUT_DIR}:"
SRC_URI = "file://zyperos-init-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar \
           file://rotate-helpers file://rotate-battlog.conf"
S = "${WORKDIR}/zyperos-init"
inherit update-rc.d smackle-rename
INITSCRIPT_NAME = "rotate-helpers"
INITSCRIPT_PARAMS = "start 99 2 3 4 5 . stop 01 0 1 6 ."
RDEPENDS:${PN} = "busybox util-linux-flock coreutils"
FILES:${PN} += "${libdir}/smackleos/battlog ${libdir}/smackleos/zram"

do_install() {
    for helper in battlog zram; do
        install -Dm0755 plastron/buildroot/package/smackleos/smackleos-$helper ${D}${libdir}/smackleos/$helper
    done
    install -Dm0644 ${WORKDIR}/rotate-battlog.conf ${D}${sysconfdir}/default/battlog
    install -Dm0755 ${WORKDIR}/rotate-helpers ${D}${sysconfdir}/init.d/rotate-helpers
}
