SUMMARY = "RG Rotate games partition for macOS and Windows"
LICENSE = "GPL-3.0-or-later"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/GPL-3.0-or-later;md5=1c76c4cc354acaac30ed4d5eefea7245"
SRC_URI = "file://rotate-games"
S = "${WORKDIR}"
RDEPENDS:${PN} = "exfatprogs util-linux-sfdisk util-linux-partx util-linux-blkid util-linux-mount util-linux-nsenter findutils"
inherit allarch update-rc.d
INITSCRIPT_NAME = "rotate-games"
# After the root check and /run, before every service that reads settings.
INITSCRIPT_PARAMS = "start 38 S . stop 30 0 1 6 ."
do_install() {
    install -Dm0755 rotate-games ${D}${sysconfdir}/init.d/rotate-games
    install -d ${D}${localstatedir}/lib/rotate-card
}
FILES:${PN} += "${localstatedir}/lib/rotate-card"
