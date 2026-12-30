# smackleOS mk/build-small-cores.sh
CORE_ID = "prboom"
LICENSE = "GPL-2.0-or-later"
LIC_FILES_CHKSUM = "file://${WORKDIR}/prboom.notice;md5=99d06f8cf68528ffa1ad8732d7bacca8"
CORE_REPO = "libretro/libretro-prboom"
SRCREV = "4849268e7342494193f2bbf2d0128a751cf58da7"
SRC_URI[sha256sum] = "36a069cf09053388d719e2694a509cb8d2d152137b66adbef8fccba8373f8879"
CORE_SUBDIR = "."
CORE_MAKE = "platform=unix GIT_VERSION=4849268"
CORE_LICENSES = "COPYING"
LIC_FILES_CHKSUM:append = " file://COPYING;md5=14aa9744482b9e7ee47eef837e04c26e"
require rotate-small.inc
SRC_URI += "file://prboom-turn-speed.patch"
