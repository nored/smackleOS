SUMMARY = "RG Rotate boot services, sound routing and launcher session"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/COPYING.MIT;md5=3da9cfbcb788c80a0384361b4de20420"
SRC_URI = "file://rotate-sample file://rotate-flips file://rotate-session file://asound.conf file://rotate-audio"
SRC_URI += "file://rotate-recover.py file://rotate-memory.py file://rotate-timing"
S = "${WORKDIR}"
inherit update-rc.d
INITSCRIPT_NAME = "rotate-session"
INITSCRIPT_PARAMS = "start 98 2 3 4 5 . stop 02 0 1 6 ."
RDEPENDS:${PN} += "${PN}-watchdogs smackleos alsa-utils-amixer alsa-utils-aplay coreutils rotate-power rotate-display util-linux-unshare"
FILES:${PN} += "${libdir}/smackleos/rotate-recover.py ${libdir}/smackleos/rotate-memory.py"
RDEPENDS:${PN} += "python3-core python3-crypt python3-json rotate-game"
do_install() {
    install -Dm0644 rotate-memory.py ${D}${libdir}/smackleos/rotate-memory.py
    install -Dm0644 rotate-recover.py ${D}${libdir}/smackleos/rotate-recover.py
    install -Dm0755 rotate-audio ${D}${sbindir}/rotate-audio
    sed -i 's/@PROFILE_PIN@/${ROTATE_DSP_VBC_SHA256}/' ${D}${sbindir}/rotate-audio
    install -Dm0755 rotate-sample ${D}${bindir}/rotate-sample
    install -Dm0755 rotate-flips ${D}${sbindir}/rotate-flips
    install -Dm0755 rotate-timing ${D}${bindir}/rotate-timing
    install -d ${D}${sysconfdir}/init.d
    install -m 0755 rotate-session ${D}${sysconfdir}/init.d/
    install -m 0644 asound.conf ${D}${sysconfdir}/
}
