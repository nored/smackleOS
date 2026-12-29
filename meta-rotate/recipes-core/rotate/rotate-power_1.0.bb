SUMMARY = "RG Rotate swivel and power key deep sleep service"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/COPYING.MIT;md5=3da9cfbcb788c80a0384361b4de20420"
SRC_URI = "file://rotate-evdev.h file://rotate-sleep.h file://rotate-port-sleep.h file://rotate-sleep-notice.h file://rotate-radio.h file://rotate-sleep-check.c file://rotate-controls.c file://rotate-power.c file://rotate-power"
S = "${WORKDIR}"
RDEPENDS:${PN} += "util-linux-mount util-linux-flock"
inherit update-rc.d
INITSCRIPT_NAME = "rotate-power"
INITSCRIPT_PARAMS = "start 96 2 3 4 5 . stop 01 0 1 6 ."
do_compile() {
    ${CC} ${CFLAGS} ${LDFLAGS} rotate-sleep-check.c -o rotate-sleep-check
    ${CC} ${CFLAGS} ${LDFLAGS} rotate-controls.c -o rotate-controls
    ${CC} ${CFLAGS} ${LDFLAGS} rotate-power.c -o rotate-power-daemon
}
do_install() {
    install -Dm0755 rotate-sleep-check ${D}${bindir}/rotate-sleep-check
    install -Dm0755 rotate-controls ${D}${sbindir}/rotate-controls
    install -Dm0755 rotate-power-daemon ${D}${sbindir}/rotate-power
    install -Dm0755 rotate-power ${D}${sysconfdir}/init.d/rotate-power
}
