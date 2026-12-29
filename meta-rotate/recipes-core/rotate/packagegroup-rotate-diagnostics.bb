SUMMARY = "Board runtime and handheld acceptance tools"
LICENSE = "MIT"
PACKAGE_ARCH = "${MACHINE_ARCH}"
inherit packagegroup
RDEPENDS:${PN} = " \
    sysvinit \
    eudev \
    dbus \
    busybox \
    iproute2-ip iproute2-tc iproute2-ss \
    iputils-ping \
    ca-certificates \
    bluez5 \
    bluez5-noinst-tools \
    joystick \
    python3-core \
    alsa-utils-aplay alsa-utils-amixer alsa-utils-alsactl alsa-utils-alsamixer alsa-utils-speakertest \
    alsa-lib \
    kmod \
    psmisc \
    evtest \
    curl \
    wget \
    "
