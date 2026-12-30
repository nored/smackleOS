SUMMARY = "On-board Wi-Fi, DHCP and public-key SSH for handheld testing"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/COPYING.MIT;md5=3da9cfbcb788c80a0384361b4de20420"
SRC_URI = "file://wpa_supplicant file://wifi-dhcp file://rotate-provision file://10-rotate.conf file://rotate-check file://rotate-access-check file://rotate-wireless-report"
S = "${WORKDIR}"
SRC_URI += "file://90rotateclock file://rotate-peripherals file://rotate-pm-check"
SRC_URI += "file://rotate-layout-check file://stock-emmc.tsv"
SRC_URI += "file://rotate-enroll-internal file://owner-profile file://rotate-emmc-backup file://stock-recovery.sha256"
SRC_URI += "file://rotate-power-check file://rotate-idle-check file://rotate-storage-check"
SRC_URI += "file://rotate-usb-check file://rotate-serial.c file://rotate-gadget"
SRC_URI += "file://60rotatephone file://gone-links file://rotate-developer"
inherit update-rc.d useradd
USERADD_PACKAGES = "${PN}"
USERADD_PARAM:${PN} = "--create-home --home-dir /home/tester --user-group --shell /bin/sh --password '*' tester"
RDEPENDS:${PN} = "sysvinit-inittab kmod rotate-firmware-radio openssh-sshd openssh-sftp-server openssh-keygen busybox-udhcpc wpa-supplicant wpa-supplicant-cli iw wireless-regdb-static util-linux-flock util-linux-rfkill iproute2-ip init-ifupdown udev-extraconf"
INITSCRIPT_PACKAGES = "${PN} ${PN}-provision ${PN}-gadget ${PN}-developer"
PACKAGES =+ "${PN}-provision ${PN}-enroll ${PN}-gadget ${PN}-developer"
FILES:${PN}-enroll = "${sbindir}/rotate-enroll-internal ${sbindir}/rotate-emmc-backup ${datadir}/rotate/stock-recovery.sha256"
RDEPENDS:${PN}-enroll = "${PN} util-linux-blkid python3-core python3-fcntl python3-json python3-crypt"
FILES:${PN}:append = " ${datadir}/rotate/stock-emmc.tsv ${datadir}/udhcpc/default.script.d ${libexecdir}/rotate/owner-profile ${libexecdir}/rotate/serial-login"
FILES:${PN}-provision = "${sysconfdir}/init.d/rotate-provision"
RDEPENDS:${PN}:append = " ${PN}-provision ${PN}-gadget ${PN}-developer"
FILES:${PN}-developer = "${sysconfdir}/init.d/rotate-developer"
RDEPENDS:${PN}-developer = "openssh-sshd openssh-keygen psmisc"
INITSCRIPT_NAME:${PN}-developer = "rotate-developer"
INITSCRIPT_PARAMS:${PN}-developer = "start 09 2 3 4 5 ."
FILES:${PN}-gadget = "${sysconfdir}/init.d/rotate-gadget"
RDEPENDS:${PN}-gadget = "busybox iproute2-ip smackleos-cableid"
INITSCRIPT_NAME:${PN}-gadget = "rotate-gadget"
INITSCRIPT_PARAMS:${PN}-gadget = "start 08 2 3 4 5 ."
INITSCRIPT_NAME:${PN} = "wpa_supplicant"
INITSCRIPT_PARAMS:${PN} = "stop 78 0 1 6 ."
INITSCRIPT_NAME:${PN}-provision = "rotate-provision"
INITSCRIPT_PARAMS:${PN}-provision = "start 07 2 3 4 5 ."
do_compile() {
    ${CC} ${CFLAGS} -std=gnu11 -Wall -Wextra -Werror -o serial-login rotate-serial.c ${LDFLAGS}
}
do_install() {
    install -Dm0755 serial-login ${D}${libexecdir}/rotate/serial-login
    # Suppress automatic modalias loading. Wi-Fi On loads this by name.
    install -d ${D}${sysconfdir}/modprobe.d
    printf '%s\n' 'blacklist sc23xx_wlan_sdio' > ${D}${sysconfdir}/modprobe.d/rotate-wifi.conf
    install -Dm0755 90rotateclock ${D}${sysconfdir}/udhcpc.d/90rotateclock
    install -Dm0755 60rotatephone ${D}${sysconfdir}/udhcpc.d/60rotatephone
    install -Dm0755 gone-links ${D}${datadir}/udhcpc/default.script.d/gone-links
    install -Dm0755 rotate-peripherals ${D}${bindir}/rotate-peripherals
    install -Dm0755 rotate-pm-check ${D}${bindir}/rotate-pm-check
    sed -e 's/@SD_UUID@/${ROTATE_ROOT_UUID}/g' -e 's/@INTERNAL_UUID@/${ROTATE_INTERNAL_ROOT_UUID}/g' \
        rotate-storage-check > rotate-storage-installed
    install -Dm0755 rotate-storage-installed ${D}${bindir}/rotate-storage-check
    install -Dm0755 rotate-layout-check ${D}${bindir}/rotate-layout-check
    install -Dm0644 stock-emmc.tsv ${D}${datadir}/rotate/stock-emmc.tsv
    install -Dm0755 rotate-power-check ${D}${bindir}/rotate-power-check
    install -Dm0755 rotate-idle-check ${D}${bindir}/rotate-idle-check
    install -Dm0755 rotate-usb-check ${D}${bindir}/rotate-usb-check
    install -Dm0644 stock-recovery.sha256 ${D}${datadir}/rotate/stock-recovery.sha256
    install -Dm0700 rotate-emmc-backup ${D}${sbindir}/rotate-emmc-backup
    install -Dm0755 wpa_supplicant ${D}${sysconfdir}/init.d/wpa_supplicant
    sed 's/@INTERNAL_UUID@/${ROTATE_INTERNAL_ROOT_UUID}/g' rotate-enroll-internal > rotate-enroll-installed
    install -Dm0700 rotate-enroll-installed ${D}${sbindir}/rotate-enroll-internal
    install -Dm0644 owner-profile ${D}${libexecdir}/rotate/owner-profile
    install -Dm0755 rotate-provision ${D}${sysconfdir}/init.d/rotate-provision
    install -Dm0755 rotate-gadget ${D}${sysconfdir}/init.d/rotate-gadget
    install -Dm0755 rotate-developer ${D}${sysconfdir}/init.d/rotate-developer
    install -Dm0755 wifi-dhcp ${D}${libexecdir}/rotate/wifi-dhcp
    install -Dm0755 rotate-wireless-report ${D}${bindir}/rotate-wireless-report
    install -Dm0755 rotate-access-check ${D}${bindir}/rotate-access-check
    install -Dm0755 rotate-check ${D}${bindir}/rotate-check
    install -Dm0644 10-rotate.conf ${D}${sysconfdir}/ssh/sshd_config.d/10-rotate.conf
}
