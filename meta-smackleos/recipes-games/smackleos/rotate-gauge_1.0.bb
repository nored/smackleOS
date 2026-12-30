SUMMARY = "smackleOS side-light patterns and battery indication for the Rotate"
LICENSE = "GPL-3.0-or-later"
LIC_FILES_CHKSUM = "file://LICENSE;md5=1ebbd3e34237af26da5dc08a4e440464"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
FILESEXTRAPATHS:prepend := "/work/sources:"
SRC_URI = "file://zyperos-gauge-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar \
           file://rotate-gauge.patch file://rotate-gauge file://rotate-gauge.conf"
S = "${WORKDIR}/zyperos-gauge/plastron/buildroot/package/gauge/src"
inherit update-rc.d smackle-rename
INITSCRIPT_NAME = "rotate-gauge"
INITSCRIPT_PARAMS = "start 97 2 3 4 5 . stop 03 0 1 6 ."
do_compile() {
    ${CC} ${CFLAGS} ${LDFLAGS} gauge.c lights.c -o gauge
    ${CC} ${CFLAGS} ${LDFLAGS} check.c lights.c -o gauge-check
}
do_install() {
    install -Dm0755 gauge ${D}${sbindir}/gauge
    install -Dm0755 gauge-check ${D}${libexecdir}/rotate/gauge-check
    install -Dm0755 ${WORKDIR}/rotate-gauge ${D}${sysconfdir}/init.d/rotate-gauge
    install -Dm0644 ${WORKDIR}/rotate-gauge.conf ${D}${sysconfdir}/default/gauge
}
