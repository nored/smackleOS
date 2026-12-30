# smackleOS mk/build-yabasanshiro.sh
CORE_ID = "yabasanshiro"
LICENSE = "GPL-2.0-or-later"
LIC_FILES_CHKSUM = "file://${WORKDIR}/yabasanshiro.notice;md5=e58fbab67bad857410a129ab70adb5c2"
CORE_REPO = "libretro/yabause"
SRCREV = "39535a6abcad5abf9f71c8b2a7975f005ee12ed6"
SRC_URI[sha256sum] = "56aa4dc17f1c9e61e60274a66c71b33371786688df001ac0ca56569d94cc8b3b"
CORE_SUBDIR = "yabause/src/libretro"
CORE_MAKE = "platform=arm64_cortex_a53_gles3 USE_AARCH64_DRC=1 DYNAREC_DEVMIYAX=1 FORCE_GLES=1 HAVE_MUSASHI=1"
require rotate-archive.inc
DEPENDS += "virtual/egl virtual/libgles2"
SRC_URI += "file://yabasanshiro-unload.patch"
SRC_URI += "file://yabasanshiro-fastforward.patch"
SRC_URI += "file://yabasanshiro-atlas.patch"
SRC_URI += "file://yabasanshiro-chd-close.patch"
CORE_FLAGS = "-flto -fipa-pta -mno-outline-atomics"
LDFLAGS:append = " -flto -fipa-pta"
SRC_URI += "file://rotate-yabasanshiro-fast.patch"
LICENSE:append = " & BSD-3-Clause & MIT"
CORE_LICENSES = "LICENSE yabause/COPYING.txt yabause/src/libchdr/LICENSE.txt yabause/src/musashi/readme.txt"
LIC_FILES_CHKSUM:append = " file://LICENSE;md5=70f67c1b01659d67692901f6974aa9c6 file://yabause/COPYING.txt;md5=4b446a5a0b773c458f6a5b3288522b62 file://yabause/src/libchdr/LICENSE.txt;md5=bbefe6d56c3df4080ce1f8e0541c2b34 file://yabause/src/musashi/readme.txt;md5=75c50f1ce4ecdcaa5fdbf1fb1795b4df"
CORE_OBJECTS = "yabause/src/sh2_dynarec_devmiyax/dynalib_arm64.s.o yabause/src/sh2_dynarec_devmiyax/DynarecSh2.cpp.o yabause/src/musashi/m68kops.c.o yabause/src/cd-libretro.c.o yabause/src/ygles.c.o"
require rotate-disc.inc

# Exercise the patched ISOCD reader and bundled codecs with the same source
# list as smackleOS mk/build-yabasanshiro.sh. Nothing from this check ships.
require rotate-disc-tests.inc
inherit qemu
DEPENDS += "qemu-native"
do_compile:append() {
    cd "${S}/yabause/src"
    L=libretro/libretro-common C=libchdr
    F=$C/deps/flac-1.3.3 Z=$C/deps/zlib-1.2.11 M=$C/deps/lzma-19.00
    ${CC} ${CFLAGS} -O1 -std=gnu99 -w -D__LIBRETRO__ -D_7ZIP_ST -DFLAC__HAS_OGG=0 -DFLAC__NO_DLL -DHAVE_STDINT_H=1 \
      -DHAVE_SYS_TIME_H=1 -DHAVE_LROUND -DPACKAGE_VERSION=\"1.3.3\" -DHAVE_C99_VARIADIC_MACROS=1 -DARCH_IS_LINUX=1 \
      -I. -Ilibretro -I$L/include -I$C/include -I$M/include -I$F/include -I$F/src/include -I$Z \
      -o "${T}/chd-check" "${DISC_TESTS}/mk/yabasanshiro-chd-check.c" cd-libretro.c junzip.c \
      $L/compat/compat_posix_string.c $L/compat/compat_strl.c $L/compat/fopen_utf8.c $L/encodings/encoding_utf.c \
      $L/file/file_path.c $L/compat/compat_strcasestr.c $L/vfs/vfs_implementation.c $L/streams/file_stream.c \
      $L/streams/file_stream_transforms.c \
      $C/src/libchdr_chd.c $C/src/libchdr_bitstream.c $C/src/libchdr_huffman.c $C/src/libchdr_flac.c \
      $C/src/libchdr_cdrom.c $F/src/stream_decoder.c $F/src/format.c $F/src/bitreader.c $F/src/crc.c \
      $F/src/memory.c $F/src/lpc.c $F/src/cpu.c $F/src/md5.c $F/src/fixed.c \
      $M/src/LzmaEnc.c $M/src/LzFind.c $M/src/LzmaDec.c \
      $Z/adler32.c $Z/crc32.c $Z/inffast.c $Z/inflate.c $Z/inftrees.c $Z/zutil.c ${LDFLAGS} -lm
    timeout 90 env ${@qemu_wrapper_cmdline(d, d.getVar('RECIPE_SYSROOT'), [d.getVar('STAGING_LIBDIR'), d.getVar('STAGING_BASELIBDIR')])} \
        "${T}/chd-check" "${DISC_TESTS}/tools/fixtures/rahash/ps1-cd.chd" > "${T}/chd.log" 2>&1 ||
        { cat "${T}/chd.log"; bbfatal "Saturn CHD lifetime check failed"; }
    cat "${T}/chd.log"
    grep -Fxq '  ok   three CHD games: one file open while each runs, none left after it' "${T}/chd.log"
}
