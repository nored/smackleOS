SUMMARY = "Key-only root login for the RG Rotate SD bench image"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/COPYING.MIT;md5=3da9cfbcb788c80a0384361b4de20420"
SRC_URI = "file://05-bench.conf"
S = "${WORKDIR}"
RDEPENDS:${PN} = "rotate-access"
do_install() {
    install -Dm0644 05-bench.conf ${D}${sysconfdir}/ssh/sshd_config.d/05-bench.conf
    install -d ${D}${sysconfdir}
    echo on > ${D}${sysconfdir}/rotate-developer
    echo "RG Rotate bench image. Not a release." > ${D}${sysconfdir}/rotate-bench
}
