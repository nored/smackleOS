SUMMARY = "Early watchdog service and SD root handoff"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/COPYING.MIT;md5=3da9cfbcb788c80a0384361b4de20420"
SRC_URI = "file://init file://rotate-switch"
S = "${WORKDIR}"
RDEPENDS:${PN} = "busybox util-linux-blkid rotate-keeper rotate-splash"
do_install() {
    install -d ${D}/dev ${D}/proc ${D}/sys ${D}/newroot ${D}/boot
    mknod -m 0600 ${D}/dev/console c 5 1
    install -m 0755 ${WORKDIR}/init ${D}/init
    sed -i -e 's/@ROOT_UUID@/${ROTATE_ROOT_UUID}/g' -e 's/@RELEASE@/${ROTATE_RELEASE}/g' ${D}/init
    install -Dm0644 ${WORKDIR}/rotate-switch ${D}/usr/lib/rotate/switch
}
FILES:${PN} = "/init /dev /proc /sys /newroot /boot /usr/lib/rotate/switch"
