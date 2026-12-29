SUMMARY = "Offline diagnostics archive for RG Rotate board bring-up"
LICENSE = "MIT"
PACKAGE_ARCH = "${MACHINE_ARCH}"
inherit packagegroup
RDEPENDS:${PN} = " \
    libinput-bin \
    evemu-tools \
    vim \
    python3-pip \
    alsa-tools \
    usbutils \
    i2c-tools \
    pciutils \
    dtc \
    libgpiod-tools \
    binutils \
    vim-xxd \
    bash-completion \
    iperf3 \
    tcpdump \
    ethtool \
    fio \
    memtester \
    stress-ng \
    nano \
    less \
    file \
    tmux \
    htop \
    strace \
    ltrace \
    gdb \
    lsof \
    rsync \
    "
