SUMMARY = "PortMaster runtime dependencies and ext4 paths for standalone games"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/COPYING.MIT;md5=3da9cfbcb788c80a0384361b4de20420"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
SRC_URI = "file://rotate-ports.tsv file://rotate-port-libs.py"
S = "${WORKDIR}"

# Ports pull these in dynamically. The regular ELF dependency scanner
# cannot see executables that the owner adds to the card after imaging.
RDEPENDS:${PN} = " \
    bash python3-core python3-ctypes python3-xml python3-sqlite3 python3-fcntl python3-io python3-netclient python3-crypt python3-json python3-compression \
    zip unzip procps psmisc coreutils tar p7zip findutils grep util-linux-mountpoint \
    util-linux-mount util-linux-umount util-linux-losetup util-linux-mkswap util-linux-swapon util-linux-swapoff \
    openal-soft libvorbis libtheora mpg123 libevdev libudev libbz2 rotate-ports-jpeg zlib expat \
    util-linux-libuuid libdrm libsdl2 libwebp libsdl2-net pixman cairo libxml2 fluidsynth libgomp \
    libmodplug libzstd libpulse-simple libpulse libsndfile1 glib-2.0 dbus-lib \
    rotate-ports-icu rotate-ports-sdl2-gfx rotate-ports-sdl2-mixer fontconfig libgbm libegl-mesa libglvnd \
"
# Keep the real directory at the exact case the launcher indexes.
# PortMaster itself and port scripts also use /roms/ports.
do_install() {
    install -d ${D}/mnt/SDCARD/Roms/Ports ${D}${bindir} ${D}${datadir}/fonts/smackleos
    install -Dm0644 rotate-ports.tsv ${D}${datadir}/rotate/ports.tsv
    install -Dm0644 rotate-port-libs.py ${D}${libdir}/smackleos/rotate-port-libs.py
    ln -s mnt/SDCARD/Roms ${D}/roms
    ln -s Ports ${D}/mnt/SDCARD/Roms/ports
    ln -s 7za ${D}${bindir}/7zr
    # One port loads SDL2 by its development name.
    install -d ${D}${libdir}
    ln -s libSDL2-2.0.so.0 ${D}${libdir}/libSDL2.so
    ln -s ../../../../mnt/SDCARD/smackleOS/menu.ttf ${D}${datadir}/fonts/smackleos/menu.ttf
}
# smackleOS installs the whole Python library. OE splits it, and the parts above
# lack logging, pickle, asyncio and others that PortMaster and ports import.
# GNU tar runs xz and zstd as programs.
RDEPENDS:${PN} += "python3-modules xz zstd util-linux-fallocate os-release file"
INSANE_SKIP:${PN} += "dev-so"
FILES_SOLIBSDEV = ""
FILES:${PN} += "${libdir}/libSDL2.so ${datadir}/rotate/ports.tsv ${libdir}/smackleos/rotate-port-libs.py /roms /mnt/SDCARD/Roms ${datadir}/fonts/smackleos"
