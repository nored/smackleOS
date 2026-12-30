# smackleOS mk/build-small-cores.sh
CORE_ID = "gpsp"
LICENSE = "GPL-2.0-only"
LIC_FILES_CHKSUM = "file://${WORKDIR}/gpsp.notice;md5=700b8758e88d61cfd65b7cee830330a6"
CORE_REPO = "libretro/gpsp"
SRCREV = "5819380c2ffb0900219d700a382ee68c464ebb99"
SRC_URI[sha256sum] = "1dfc919966cd58ce1d8f2580041d9bffe2e313d9442260c713ed0286a048a733"
CORE_SUBDIR = "."
CORE_MAKE = "platform=arm64 GIT_VERSION=5819380"
CORE_LICENSES = "COPYING bios/README.md"
LIC_FILES_CHKSUM:append = " file://COPYING;md5=b234ee4d69f5fce4486a80fdaf4a4263 file://bios/README.md;md5=cd42edc215d1b710db093012fbfbde94"
# The ARM64 Makefile clears the environment's LDFLAGS. Supplying
# the value to make also retains its --no-undefined via rotate-small.inc.
CORE_MAKE:append = " LDFLAGS='${LDFLAGS}'"
require rotate-small.inc

# The assembly uses .incbin on a preassembled GPL replacement BIOS.
do_compile:prepend() {
    echo "661a9afb93624f2c5e77d07dab137bd8d23cff79e8639c62fe621b49bb064749  ${S}/bios/open_gba_bios.bin" | sha256sum -c -
}

