SUMMARY = "Continuous AP and PMIC watchdog service across SD root handoff"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/COPYING.MIT;md5=3da9cfbcb788c80a0384361b4de20420"
SRC_URI = "file://rotate-keeper.c"
S = "${WORKDIR}"
do_compile() {
    ${CC} ${CFLAGS} ${LDFLAGS} rotate-keeper.c -o rotate-keeper
}
do_install() {
    install -Dm0755 rotate-keeper ${D}${sbindir}/rotate-keeper
}
