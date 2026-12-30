# smackleOS mk/fetch-vendor.sh and THIRD-PARTY-LICENSES.md
CORE_ID = "picodrive"
CORE_REPO = "libretro/picodrive"
SRCREV = "1890c2932234c9d30f4cd3851d02228baae8f09e"
CORE_REFERENCE_SHA256 = "d0956ac7138ba4f8e5e849d4bd8c544f27108c17a03ea4944e56cc04a9c8028e"
SRC_URI[sha256sum] = "123871ce468bc31f824df9273415215527ded2bdaadffd0503a97149aa06d523"
LICENSE = "LicenseRef-picodrive-noncommercial & LicenseRef-picodrive-sh2 & MIT & MIT-0 & BSD-3-Clause & Zlib"
NO_GENERIC_LICENSE[LicenseRef-picodrive-noncommercial] = "COPYING"
NO_GENERIC_LICENSE[LicenseRef-picodrive-sh2] = "SH2-NOTICE"
CORE_LICENSES = "AUTHORS COPYING SH2-NOTICE MIT-NOTICES platform/libpicofe/README platform/common/tremor/COPYING platform/common/dr_libs/LICENSE pico/cd/libchdr/LICENSE.txt pico/cd/libchdr/deps/lzma-24.05/LICENSE pico/cd/libchdr/deps/zstd-1.5.6/LICENSE pico/sound/emu2413/LICENSE"
LIC_FILES_CHKSUM = "file://${WORKDIR}/picodrive.notice;md5=b256cb8325be9bfa53e2f502175989f8"
LIC_FILES_CHKSUM:append = " file://AUTHORS;md5=e472b3f8bf45b914e85146fdcc11ca5d file://COPYING;md5=4613340462793d879916d43aa44d4236 file://SH2-NOTICE;md5=0f94e58b4048a4566778469c79d5d65a file://MIT-NOTICES;md5=064d825e19ea64e6b3b72db531e89e4e file://platform/libpicofe/README;md5=7861ea97cee9fe17e9370289db1144ae file://platform/common/tremor/COPYING;md5=db1b7a668b2a6f47b2af88fb008ad555 file://platform/common/dr_libs/LICENSE;md5=e72738c34d7259ee6cf57771ec5e9dec file://pico/cd/libchdr/LICENSE.txt;md5=bbefe6d56c3df4080ce1f8e0541c2b34 file://pico/cd/libchdr/deps/lzma-24.05/LICENSE;md5=3d1ec3e25748dcd6bbe8f0fb938a4fcf file://pico/cd/libchdr/deps/zstd-1.5.6/LICENSE;md5=0822a32f7acdbe013606746641746ee8 file://pico/sound/emu2413/LICENSE;md5=70989f14879d253d6fbc4705c605202f"

require rotate-archive.inc
require rotate-picodrive-sources.inc
require rotate-core-credits.inc
require rotate-core-imports.inc
SRC_URI += "file://rotate-picodrive-cross.patch file://rotate-picodrive-check.c"
CORE_MAKE = "-f Makefile.libretro platform=aarch64 ARCH=aarch64 GIT_REVISION=-${@d.getVar('SRCREV')[:7]} \
             use_fame=1 use_cz80=1 use_sh2drc=1 no_32x=0 NO_ARM_ASM=1 use_libchdr=1 \
             PLATFORM_TREMOR=1 PLATFORM_ZLIB=0 USE_LIBRETRO_VFS=1 picodrive_libretro.so"
LDFLAGS:append = " -Wl,--no-undefined"

do_compile:prepend() {
    # cart.c includes this file directly. Its generated copy is in Git.
    echo "5a82908711d8a5d418437fe8d0778c751da13a041aa0c57700ad52b6b79bb438  ${S}/pico/carthw_cfg.c" | sha256sum -c -
}
do_compile:append() {
    for object in cpu/sh2/compiler.o cpu/cz80/cz80.o cpu/fame/famec.o pico/32x/sh2soc.o \
                  pico/cd/libchdr/src/libchdr_chd.o platform/common/mp3_drmp3.o platform/common/tremor/vorbisfile.o; do
        test -s "${S}/$object" || bbfatal "PicoDrive missing $object"
    done
    ${CC} ${CFLAGS} -I${S}/platform/libretro/libretro-common/include ${WORKDIR}/rotate-picodrive-check.c \
        ${LDFLAGS} -o ${B}/rotate-picodrive-check -ldl
}
do_install:append() {
    grep -Fq '[libz.so.1]' "${T}/needed" || bbfatal "PicoDrive requires target zlib"
    install -Dm0755 ${B}/rotate-picodrive-check ${D}${bindir}/rotate-picodrive-check
}
