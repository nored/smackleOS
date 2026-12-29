FILESEXTRAPATHS:prepend := "${THISDIR}/files:"
SRC_URI:append:rg-rotate = " file://rotate-bluetooth file://rotate-pair.patch"
# launch.sh restores the saved radio setting asynchronously.
INITSCRIPT_PARAMS:${PN}:rg-rotate = "stop 79 0 1 6 ."
RDEPENDS:${PN}:append:rg-rotate = " bluealsa util-linux-rfkill util-linux-flock coreutils"
do_install:append:rg-rotate() {
    # Bound bondability if the launcher exits before pairable off.
    install -Dm0644 ${S}/src/main.conf ${D}${sysconfdir}/bluetooth/main.conf
    sed -i 's/^#PairableTimeout = 0$/PairableTimeout = 30/' ${D}${sysconfdir}/bluetooth/main.conf
    grep -Fxq 'PairableTimeout = 30' ${D}${sysconfdir}/bluetooth/main.conf
    install -Dm0755 ${WORKDIR}/rotate-bluetooth ${D}${sysconfdir}/init.d/bluetooth
}
