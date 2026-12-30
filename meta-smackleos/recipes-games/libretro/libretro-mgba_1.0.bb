# smackleOS mk/build-mgba-bridge.sh
CORE_ID = "mgba"
LICENSE = "MPL-2.0"
LIC_FILES_CHKSUM = "file://${WORKDIR}/mgba.notice;md5=e28e0fdab145829815a8c0cf2f20d7d1"
SRCREV = "e31759b24e7a4e3899285ff720d7b573ac328ae7"
SRC_URI = "https://codeload.github.com/libretro/mgba/tar.gz/${SRCREV};downloadfilename=libretro-mgba-${SRCREV}.tar.gz"
SRC_URI[sha256sum] = "396d749cce8fe3358b29cbb1db479b1816a151bd688ee45b1d241503cbc40243"
S = "${WORKDIR}/mgba-${SRCREV}"
# Apply only the source files selected by the smackleOS bridge.
# 543a197582c30364584d773a974d7f991892fa43:src/gb/mbc.c
SRC_URI += "file://mgba-mbc2.patch"
# 685023e05d90d87050fb357f46f7bd2d907083f5:src/gba/audio.c
SRC_URI += "file://mgba-fifo.patch"
# 8485192285a42e8c4d68c0d372ef9c1b6008d80a:src/core/interface.c
SRC_URI += "file://mgba-rtc.patch"
SRC_URI += "file://rotate-mgba-version.patch"
inherit cmake pkgconfig
require rotate-core.inc
DEPENDS += "zlib"
EXTRA_OECMAKE = "-DBUILD_LIBRETRO=ON -DSKIP_LIBRARY=ON -DCMAKE_BUILD_TYPE=Release \
    -DM_CORE_GB=ON -DM_CORE_GBA=ON -DLIBRETRO_STATIC=OFF -DUSE_ZLIB=ON \
    -DCMAKE_REQUIRE_FIND_PACKAGE_ZLIB=ON -DUSE_MINIZIP=OFF -DUSE_FFMPEG=OFF \
    -DUSE_PNG=OFF -DUSE_LIBZIP=OFF -DUSE_SQLITE3=OFF -DUSE_ELF=OFF -DUSE_EPOXY=OFF \
    -DUSE_DISCORD_RPC=OFF -DUSE_LZMA=OFF -DBUILD_QT=OFF -DBUILD_SDL=OFF \
    -DBUILD_GL=OFF -DBUILD_GLES2=OFF -DBUILD_GLES3=OFF -DENABLE_SCRIPTING=OFF"
OECMAKE_TARGET_COMPILE = "mgba_libretro"
CORE_OBJDIR = "${B}/CMakeFiles/mgba_libretro.dir/src"
CORE_OBJECTS = "gb/mbc.c.o gba/audio.c.o core/interface.c.o arm/isa-arm.c.o arm/isa-thumb.c.o sm83/isa-sm83.c.o platform/libretro/libretro.c.o"
require rotate-handheld.inc
LICENSE:append = " & BSD-3-Clause & Zlib & Info-ZIP"
CORE_LICENSES = "LICENSE src/third-party/inih/LICENSE.txt src/third-party/zlib/README"
LIC_FILES_CHKSUM:append = " file://LICENSE;md5=815ca599c9df247a0c7f619bab123dad \
    file://src/third-party/inih/LICENSE.txt;md5=a7a95d2af90376e85a05318794e6f202 \
    file://src/third-party/zlib/README;md5=7ae390a32824ef4d6316800962e5c66f \
    file://src/third-party/zlib/contrib/minizip/zip.h;beginline=1;endline=38;md5=fb7e4b6c5ffe62e30d4c1cb7708b4992 \
    file://src/third-party/zlib/contrib/minizip/unzip.c;beginline=1;endline=41;md5=a5ab9e5e10619dd9f1e40b63e3c10232"
LIC_FILES_CHKSUM:append = " file://${COREBASE}/meta/files/common-licenses/Info-ZIP;md5=83a1c8ea099b3b58beb6e55dcbe4c15f"
do_install:append() {
    install -m0644 "${COREBASE}/meta/files/common-licenses/Info-ZIP" "${D}${datadir}/licenses/${PN}/Info-ZIP"
    sed -n '1,38p' "${S}/src/third-party/zlib/contrib/minizip/zip.h" > "${D}${datadir}/licenses/${PN}/MiniZip-terms"
    sed -n '1,41p' "${S}/src/third-party/zlib/contrib/minizip/unzip.c" > "${D}${datadir}/licenses/${PN}/MiniZip"
}

# Use OE's shared zlib. Verify the provider instead of requiring a bundled crc32.
do_install:append() {
    grep -Eq 'NEEDED.*\[libz\.so\.1\]' "${T}/needed" || bbfatal "mGBA needs target libz"
    grep -Eq ' U crc32(@|$)' "${T}/core-imports" || bbfatal "mGBA missing crc32"
}
