# Keep the original S20 links and package ownership.
FILESEXTRAPATHS:prepend := "${THISDIR}/files:"
SRC_URI:append:rg-rotate = " file://rotate-sendsigs file://rotate-lastoff file://rotate-lastoff.patch"
RDEPENDS:${PN}:append:rg-rotate = " sysvinit-pidof"
do_install:append:rg-rotate() {
    install -m0755 ${WORKDIR}/rotate-sendsigs ${D}${sysconfdir}/init.d/sendsigs
    install -Dm0755 ${WORKDIR}/rotate-lastoff ${D}${libdir}/smackleos/lastoff
}
FILES:${PN}:append:rg-rotate = " ${libdir}/smackleos/lastoff"
