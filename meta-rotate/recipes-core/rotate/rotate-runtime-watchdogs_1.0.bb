SUMMARY = "RG Rotate check of the watchdog handoff from the initramfs"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/COPYING.MIT;md5=3da9cfbcb788c80a0384361b4de20420"
SRC_URI = "file://rotate-watchdogs"
S = "${WORKDIR}"
inherit update-rc.d
INITSCRIPT_NAME = "rotate-watchdogs"
INITSCRIPT_PARAMS = "start 01 S ."
RDEPENDS:${PN} = "rotate-keeper"
do_install() {
    install -Dm0755 rotate-watchdogs ${D}${sysconfdir}/init.d/rotate-watchdogs
}
