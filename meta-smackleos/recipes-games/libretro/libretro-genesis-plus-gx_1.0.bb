# smackleOS mk/fetch-vendor.sh and THIRD-PARTY-LICENSES.md
CORE_ID = "genesis_plus_gx"
LICENSE = "LicenseRef-genesis-plus-gx-noncommercial & LGPL-2.1-or-later & MIT & BSD-3-Clause & CC0-1.0 & PD"
LIC_FILES_CHKSUM = "file://${WORKDIR}/genesis_plus_gx.notice;md5=f1551f988863c8655714b5cc9f5050b0"
NO_GENERIC_LICENSE[LicenseRef-genesis-plus-gx-noncommercial] = "LICENSE.txt"
CORE_REFERENCE_SHA256 = "88e03c9f590bbfbf70808c136922a3d4518f7d1df78dca8fe9b640fc2c48c70c"
CORE_REPO = "libretro/Genesis-Plus-GX"
SRCREV = "b9c2316441978d4015ba30e9a95d9b0e6f8ee981"
SRC_URI[sha256sum] = "3b0bc557a33239fd8c1fad9faf4a509858e3ea6afe7711a35c3c3f4b24425d8e"
CORE_LICENSES = "LICENSE.txt core/ntsc/license.txt core/sound/tremor/COPYING core/sound/minimp3/LICENSE.txt libretro/deps/libchdr/LICENSE.txt libretro/deps/lzma-19.00/LICENSE libretro/deps/zstd/LICENSE MIT-NOTICES"
LIC_FILES_CHKSUM:append = " file://LICENSE.txt;md5=d4817c708af18ab478a033d92db6b7a9 file://core/ntsc/license.txt;md5=7266a93b753b03bc5f00522e65722b79 file://core/sound/tremor/COPYING;md5=db1b7a668b2a6f47b2af88fb008ad555 file://core/sound/minimp3/LICENSE.txt;md5=e12c025f33913f2167514339be62c3fd file://libretro/deps/libchdr/LICENSE.txt;md5=bbefe6d56c3df4080ce1f8e0541c2b34 file://libretro/deps/lzma-19.00/LICENSE;md5=3d1ec3e25748dcd6bbe8f0fb938a4fcf file://libretro/deps/zstd/LICENSE;md5=0822a32f7acdbe013606746641746ee8 file://MIT-NOTICES;md5=802fa29eb62998531c061d769e266182"
CORE_MAKEFILE = "Makefile.libretro"
require rotate-rebuilt.inc
SRC_URI += "file://rotate-genesis-plus-gx-cross.patch"
# Keep file-backed CHDs and the bundled Tremor decoder. No optical drive.
CORE_OPTIONS = "FRONTEND_SUPPORTS_RGB565=1 HAVE_CHD=1 HAVE_CDROM=0 SHARED_LIBVORBIS= LOW_MEMORY=0"

do_install:append() {
    grep -Fq '[libz.so.1]' "${T}/needed" || bbfatal "Genesis Plus GX requires target zlib"
}
