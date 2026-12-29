FILESEXTRAPATHS:prepend := "${THISDIR}/files:"
SRC_URI:append:rg-rotate = " file://rotate-time.cfg file://rotate-ports.cfg"
do_configure:append:rg-rotate() {
    for applet in MKSWAP SWAPON FEATURE_SWAPON_PRI SWAPOFF START_STOP_DAEMON FEATURE_START_STOP_DAEMON_FANCY; do
        grep -qx "CONFIG_$applet=y" ${B}/.config || bbfatal "Missing startup applet or feature $applet"
    done
    for applet in NTPD TIMEOUT HWCLOCK RUN_PARTS UDHCPD; do
        grep -qx "CONFIG_$applet=y" ${B}/.config || bbfatal "Missing clock or network applet $applet"
    done
    for applet in LSOF DOS2UNIX UNIX2DOS; do
        grep -qx "CONFIG_$applet=y" ${B}/.config || bbfatal "Missing port applet $applet"
    done
    if grep -qx 'CONFIG_FEATURE_NTPD_SERVER=y' ${B}/.config; then
        bbfatal "Only the NTP client is required"
    fi
}
