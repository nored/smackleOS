# smackleOS mk/fetch-vendor.sh and THIRD-PARTY-LICENSES.md
CORE_ID = "snes9x2010"
LICENSE = "LicenseRef-snes9x2010-noncommercial & MIT"
LIC_FILES_CHKSUM = "file://${WORKDIR}/snes9x2010.notice;md5=e6cac71d3f3f3bb01145ad92ff81505f"
NO_GENERIC_LICENSE[LicenseRef-snes9x2010-noncommercial] = "LICENSE.txt"
CORE_REFERENCE_SHA256 = "bdd5af86a9f7cc6191a929e2eb70625fc710aa918239f57dfd3dcd52857c1c55"
CORE_REPO = "libretro/snes9x2010"
SRCREV = "fe690dd321fa5a46b5234a2bde089d2518c62b0e"
SRC_URI[sha256sum] = "7d2d2a21c2c00e6c5a83c8b51c18fccb6a9b3764584aa5ceb4b231e3a7c0ab6c"
CORE_LICENSES = "LICENSE.txt MIT-NOTICES"
LIC_FILES_CHKSUM:append = " file://LICENSE.txt;md5=82f2245ecff2ebb94c72bbce5002e25c file://MIT-NOTICES;md5=803f3f1b836156d930935e4762542b32"
CORE_MAKEFILE = "Makefile.libretro"
require rotate-rebuilt.inc
# Expose the optional threaded PPU and link its own libretro-common workers.
CORE_OPTIONS = "HAVE_THREADS=1 THREADS_FROM_FRONTEND=0 LTO="
CORE_FLAGS = "-pthread"
