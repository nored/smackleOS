# smackleOS mk/build-small-cores.sh
CORE_ID = "gambatte"
LICENSE = "GPL-2.0-only"
LIC_FILES_CHKSUM = "file://${WORKDIR}/gambatte.notice;md5=de74967cc7db6259a588722f87ba0991"
CORE_REPO = "libretro/gambatte-libretro"
SRCREV = "77f2567d718b8973d02caa2daa8dce4953faf811"
SRC_URI[sha256sum] = "45e63bc79390093b78de025172ea289ded139f4ecf1e8072242f34d7dd540338"
CORE_SUBDIR = "."
CORE_MAKE = "platform=unix GIT_VERSION=77f2567"
CORE_LICENSES = "COPYING"
LIC_FILES_CHKSUM:append = " file://COPYING;md5=751419260aa954499f7abaabaa882bbe"
require rotate-small.inc
SRC_URI += "file://gambatte-link.patch"
