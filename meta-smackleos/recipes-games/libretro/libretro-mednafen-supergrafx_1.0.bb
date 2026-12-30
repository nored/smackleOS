# smackleOS mk/build-small-cores.sh
CORE_ID = "mednafen_supergrafx"
LICENSE = "GPL-2.0-only & MIT & BSD-3-Clause"
LIC_FILES_CHKSUM = "file://${WORKDIR}/mednafen_supergrafx.notice;md5=a922646278bd4ddf3678c5dfefd783ed"
CORE_REPO = "libretro/beetle-supergrafx-libretro"
SRCREV = "9c11dcd213a79d57d2c86313971631af801f2cdc"
SRC_URI[sha256sum] = "7fbe720bd6173bac54e76b1f772b11179a3c5aae0f2d6e14f040df71311e2976"
CORE_SUBDIR = "."
CORE_MAKE = "platform=unix GIT_VERSION=9c11dcd"
CORE_LICENSES = "COPYING mednafen/tremor/COPYING"
LIC_FILES_CHKSUM:append = " file://COPYING;md5=6e233eda45c807aa29aeaa6d94bc48a2 file://mednafen/tremor/COPYING;md5=db1b7a668b2a6f47b2af88fb008ad555"
require rotate-small.inc
