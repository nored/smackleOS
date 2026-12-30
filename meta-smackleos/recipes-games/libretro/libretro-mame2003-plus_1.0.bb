# smackleOS mk/fetch-vendor.sh and THIRD-PARTY-LICENSES.md
CORE_ID = "mame2003_plus"
LICENSE = "LicenseRef-mame2003-plus-noncommercial & MIT & BSD-2-Clause & BSD-3-Clause & Zlib & PD"
LIC_FILES_CHKSUM = "file://${WORKDIR}/mame2003_plus.notice;md5=b913b7b6e4991c513753f9197179c97f"
NO_GENERIC_LICENSE[LicenseRef-mame2003-plus-noncommercial] = "LICENSE.md"
CORE_REFERENCE_SHA256 = "81c74e5f1497ba2380706112675c122f8d909272bb99540e0752fe8e2e86a269"
CORE_REPO = "libretro/mame2003-plus-libretro"
SRCREV = "91f2f15e15b49e6e161a26933b89c60d9d72d47f"
SRC_URI[sha256sum] = "b362dd704018d4d4baa71112a9314b88bbd6bdb8a4b9f7048fa7b910adddd40e"
CORE_LICENSES = "LICENSE.md src/lib/sljit/LICENSE src/lib/libchdr/LICENSE.txt src/lib/libchdr/deps/lzma/LICENSE FLAC-NOTICE MINIZIP-NOTICE MIT-NOTICES"
LIC_FILES_CHKSUM:append = " file://LICENSE.md;md5=60e1e140c3210d8a8741631c9e77f091 file://src/lib/sljit/LICENSE;md5=97268427d235c41c0be238ce8e5fda17 file://src/lib/libchdr/LICENSE.txt;md5=bbefe6d56c3df4080ce1f8e0541c2b34 file://src/lib/libchdr/deps/lzma/LICENSE;md5=df536e0e1d4675e8db0b289141d987a5 file://FLAC-NOTICE;md5=341f1a02ecac98ef347c5b2258751eab file://MINIZIP-NOTICE;md5=2cca9671107298907892dc47830d9ca1 file://MIT-NOTICES;md5=79206c32e65e07de8b8be1429c1ccc3b"
require rotate-rebuilt.inc
SRC_URI += "file://rotate-mame2003-plus-cross.patch"
# Explicit architecture prevents host uname from selecting x86 code.
CORE_OPTIONS = "ARCH=arm64 CPU_ARCH=arm64 INCLUDE_DRV=all HAVE_THREADS=1 SPLIT_UP_LINK=1 BIGENDIAN=0 mame2003_plus_libretro.so"
CORE_FLAGS = "-D_DEFAULT_SOURCE"
do_compile:append() {
    for object in cpu/mips/mips3 cpu/mips/psx_cpu lib/sljit/sljit_mame lib/zlib/unzip \
                  lib/libchdr/src/libchdr_chd hiscore mame2003/mame2003; do
        test -s "${S}/src/$object.o" || bbfatal "MAME missing $object"
    done
    ${NM} --defined-only "${S}/src/lib/sljit/sljit_mame.o" > "${T}/sljit-symbols"
    grep -q ' sljit_generate_code$' "${T}/sljit-symbols" || bbfatal "Missing SLJIT code generator"
}
do_install:append() {
    grep -Fq '[libz.so.1]' "${T}/needed" || bbfatal "MAME requires target zlib"
}
