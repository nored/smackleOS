# No text login on the panel. Nobody can sign in there, and a USB keyboard
# would reach it.
SYSVINIT_ENABLED_GETTYS:rg-rotate = ""
# The login service owns ttyGS0 exclusively after the runlevel scripts have
# finished key enrollment and host key generation. Leave rescue mode alone.
do_install:append:rg-rotate() {
    if grep -Eq 'ttyGS|^GS0:' ${D}${sysconfdir}/inittab; then
        bbfatal "Unexpected competing serial console"
    fi
    echo 'GS0:2345:respawn:${libexecdir}/rotate/serial-login' >> ${D}${sysconfdir}/inittab
}
