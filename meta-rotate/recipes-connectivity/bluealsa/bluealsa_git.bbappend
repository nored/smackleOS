# This SysV machine uses BlueALSA's playback and control plugins. Keep
# configure's pkg-config probes from choosing directories in the sysroot.
EXTRA_OECONF:append:rg-rotate = " --with-alsaplugindir=${libdir}/alsa-lib \
    --with-alsaconfdir=${sysconfdir}/alsa/conf.d --with-dbusconfdir=${sysconfdir}/dbus-1/system.d"

do_install:append:rg-rotate() {
    test -x ${D}${bindir}/bluealsa-cli
    test -s ${D}${libdir}/alsa-lib/libasound_module_ctl_bluealsa.so
    test -s ${D}${libdir}/alsa-lib/libasound_module_pcm_bluealsa.so
    grep -Fq 'ctl.bluealsa {' ${D}${sysconfdir}/alsa/conf.d/20-bluealsa.conf
    grep -Fq 'own_prefix="org.bluealsa"' ${D}${sysconfdir}/dbus-1/system.d/bluealsa.conf
}
