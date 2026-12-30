# smackleOS starts hostapd only while a hotspot, a Link Cable or a second
# player needs it. A boot service would take wlan0 from the supplicant.
INHIBIT_UPDATERCD_BBCLASS:rg-rotate = "1"
do_configure:append:rg-rotate() {
    grep -qx 'CONFIG_DRIVER_NL80211=y' ${B}/hostapd/.config || bbfatal "Missing nl80211 in hostapd"
    grep -qx 'CONFIG_IEEE80211N=y' ${B}/hostapd/.config || bbfatal "Missing 802.11n in hostapd"
    if grep -qx 'CONFIG_NO_CTRL_IFACE=y' ${B}/hostapd/.config; then
        bbfatal "The launcher reads the hotspot state from the control socket"
    fi
}
do_install:append:rg-rotate() {
    rm -r ${D}${sysconfdir}/init.d
    rm ${D}${sysconfdir}/hostapd.conf
}
CONFFILES:${PN}:remove:rg-rotate = "${sysconfdir}/hostapd.conf"
