# smackleOS mk/build-parallel-n64.sh
CORE_ID = "parallel_n64"
LICENSE = "GPL-2.0-only & MIT & GPL-2.0-or-later"
LIC_FILES_CHKSUM = "file://${WORKDIR}/parallel_n64.notice;md5=6c2d132f584a68c3af77382e90953af4"
CORE_REPO = "libretro/parallel-n64"
SRCREV = "334998e6129debe50f7ef9c5cd1e995460ae2da8"
SRC_URI[sha256sum] = "8fa8b47f718c8f8d003108c22c67b906995c8315aa9dd385eb413bb70b68d7d7"
CORE_SUBDIR = "."
CORE_MAKE = "platform=unix-gles ARCH=aarch64 WITH_DYNAREC=aarch64 SOURCE_DATE_EPOCH=1794096000 GIT_VERSION=' 334998e' CPUFLAGS='-DNO_ASM -DARM -DARM_ASM -DDONT_WANT_ARM_OPTIMIZATIONS -DARM_FIX -DCLASSIC -DARM64 -march=armv8-a+crc'"
require rotate-archive.inc
CORE_LICENSES = "mupen64plus-core/LICENSES mupen64plus-core/doc/gpl-license mupen64plus-core/doc/lgpl-license gles2n64/src/COPYING"
LIC_FILES_CHKSUM:append = " file://mupen64plus-core/LICENSES;md5=6bf42b6befd3315498f337409d7f83c2 file://mupen64plus-core/doc/gpl-license;md5=1b99583cd18c814c4e76783c4568c6d5 file://mupen64plus-core/doc/lgpl-license;md5=a14650efdb85590a807ded2c7f3ec578 file://gles2n64/src/COPYING;md5=c9bb06cc0db11cd5012dac763131fadb"
require rotate-libco.inc
DEPENDS += "virtual/egl virtual/libgles2"
SRC_URI += "file://parallel-n64-andimm64-genimm.patch"
SRC_URI += "file://parallel-n64-free-rom-on-unload.patch"
SRC_URI += "file://rotate-parallel-cross.patch"
SRC_URI += "file://rotate-parallel-rom-code.patch file://rotate-parallel-fpu-delay.patch"
do_compile:append() {
    test -s "${S}/mupen64plus-core/src/r4300/new_dynarec/new_dynarec_64.o"
    test -s "${S}/mupen64plus-core/src/r4300/new_dynarec/arm64/linkage_aarch64.o"
}
