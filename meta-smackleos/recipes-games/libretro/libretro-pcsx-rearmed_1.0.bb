# smackleOS mk/build-pcsx-rearmed.sh
CORE_ID = "pcsx_rearmed"
LICENSE = "GPL-2.0-only"
LIC_FILES_CHKSUM = "file://${WORKDIR}/pcsx_rearmed.notice;md5=e3c6614cb89dd07a1c1d4ee0820f69c2"
CORE_REPO = "libretro/pcsx_rearmed"
SRCREV = "7b0e8f8fadfbce3d170d195b9d9eecaabfa08c8e"
SRC_URI[sha256sum] = "4f47bd98bac6cdf62dd4f7a56069b0b0d9999aa6800e636334d1788c5cf38ccf"
CORE_SUBDIR = "."
CORE_MAKE = "-f Makefile.libretro platform=unix ARCH=aarch64 DYNAREC=ari64 BUILTIN_GPU=neon HAVE_NEON_ASM=0 NDRC_THREAD=1 HAVE_CHD=1 USE_MINIZ=1 SOURCE_DATE_EPOCH=1793689647 ROTATE_REVISION=7b0e8f8 ROTATE_DESCRIBE=r26l-137-g7b0e8f8 LD='${LD}'"
# Both builds use the same checked download, with isolated work directories.
CORE_ARCHIVE = "libretro-pcsx-rearmed-${SRCREV}.tar.gz"
require rotate-archive.inc
SRC_URI += "file://pcsx_rearmed-memcard-resume.patch"
SRC_URI += "file://rotate-pcsx-cross.patch"
LICENSE:append = " & BSD-3-Clause"
CORE_LICENSES = "COPYING deps/libchdr/LICENSE.txt"
LIC_FILES_CHKSUM:append = " file://COPYING;md5=5dd99a4a14d516c44d0779c1e819f963 file://deps/libchdr/LICENSE.txt;md5=bbefe6d56c3df4080ce1f8e0541c2b34"
CORE_OBJECTS = "libpcsxcore/new_dynarec/new_dynarec.o libpcsxcore/new_dynarec/linkage_arm64.o plugins/gpu_neon/psx_gpu/psx_gpu_simd.o deps/libchdr/src/libchdr_chd.o"
require rotate-disc.inc

# The comparison recipe removes only this patch. Gate the shipped variant.
do_compile:prepend:pn-libretro-pcsx-rearmed() {
    grep -q 'MCD_MAGIC' "${S}/libpcsxcore/misc.c" || bbfatal "Missing memory card resume patch"
}
