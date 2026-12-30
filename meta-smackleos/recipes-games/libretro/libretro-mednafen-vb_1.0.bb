# smackleOS mk/build-small-cores.sh
CORE_ID = "mednafen_vb"
LICENSE = "GPL-2.0-only"
LIC_FILES_CHKSUM = "file://${WORKDIR}/mednafen_vb.notice;md5=68405dac9387849144d32023ef9eaf56"
CORE_REPO = "libretro/beetle-vb-libretro"
SRCREV = "d5ae54c8e23b573a3b34e888b2d48a588027e92c"
SRC_URI[sha256sum] = "ccbed557d3f316c9123f81d1ca5357c5f12100bad6aea3326caefca2a1c08189"
CORE_SUBDIR = "."
CORE_MAKE = "platform=unix HAVE_OPENGL=0 HAVE_GLES=0 GIT_VERSION=d5ae54c"
CORE_LICENSES = "COPYING"
LIC_FILES_CHKSUM:append = " file://COPYING;md5=6e233eda45c807aa29aeaa6d94bc48a2"
require rotate-small.inc
SRC_URI += "file://mednafen_vb-frame-pitch.patch"
