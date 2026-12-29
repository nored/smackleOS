# WPA3: the radio firmware runs SAE and hands the PMK to the supplicant.
FILESEXTRAPATHS:prepend := "${THISDIR}/files:"
SRC_URI:append:rg-rotate = " file://rotate-sae.patch"
# The launcher links the upstream client archive. The action monitor still
# uses wpa_cli. Poky's recipe builds and installs libwpa_client.a when enabled.
DISABLE_STATIC:rg-rotate = ""
do_configure:append:rg-rotate() {
    grep -q 'wpa_ctrl_open2' ${S}/src/common/wpa_ctrl.h
    grep -q "case 's':" ${S}/wpa_supplicant/wpa_cli.c
    for opt in DRIVER_NL80211 CTRL_IFACE SAE; do
        grep -qx "CONFIG_$opt=y" ${S}/wpa_supplicant/.config || bbfatal "Missing $opt"
    done
    if grep -qx 'CONFIG_NO_CONFIG_WRITE=y' ${S}/wpa_supplicant/.config; then
        bbfatal "Launcher needs SAVE_CONFIG"
    fi
}
do_install:append:rg-rotate() {
    test -s ${D}${includedir}/wpa_ctrl.h
    test -s ${D}${libdir}/libwpa_client.a
}
