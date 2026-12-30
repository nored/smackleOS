# smackleOS mk/build-flycast2021.sh
CORE_ID = "flycast2021"
LICENSE = "GPL-2.0-or-later"
LIC_FILES_CHKSUM = "file://${WORKDIR}/flycast2021.notice;md5=36f6eee02720009b388595b4cc6b93db"
CORE_REPO = "metallic77/flycast"
SRCREV = "603814c9f73b773c455d9a497f389d2f93a257fd"
SRC_URI[sha256sum] = "8aa94bdd669bab05a10ff03c8a977eccd41a30063271da3f81a7a50b1a72f4ca"
CORE_SUBDIR = "."
CORE_MAKE = "platform=arm64_cortex_a53_gles2 ARCH=aarch64 WITH_DYNAREC=arm64 HAVE_CHD=1 SYSTEM_LIBCHDR=0 SYSTEM_LIBZIP=0 SYSTEM_PICOTCP=0 SYSTEM_XXHASH=0 SYSTEM_ZLIB=0 HAVE_OPENMP=0 GIT_VERSION=603814c"
require rotate-archive.inc
DEPENDS += "virtual/egl virtual/libgles2"
CORE_PRODUCT = "flycast_libretro.so"
SRC_URI += "file://flycast2021-postprocess-render.patch"
SRC_URI += "file://flycast2021-disk-paths.patch"
SRC_URI += "file://flycast2021-vmem-fd.patch"
SRC_URI += "file://flycast2021-disc-swap.patch"
SRC_URI += "file://rotate-flycast2021-cross.patch"
LICENSE:append = " & BSD-3-Clause & (GPL-2.0-only | GPL-3.0-only)"
CORE_LICENSES = "LICENSE core/deps/libchdr/LICENSE.txt core/deps/miniupnpc/LICENSE core/deps/picotcp/COPYING core/deps/picotcp/LICENSE.GPLv2 core/deps/picotcp/LICENSE.GPLv3"
LIC_FILES_CHKSUM:append = " file://LICENSE;md5=b234ee4d69f5fce4486a80fdaf4a4263 file://core/deps/libchdr/LICENSE.txt;md5=bbefe6d56c3df4080ce1f8e0541c2b34 file://core/deps/miniupnpc/LICENSE;md5=05ec39583d6dabb2ece9a780c7aa1f72 file://core/deps/picotcp/COPYING;md5=66fb464a1030197f32e2ff5dbd685471 file://core/deps/picotcp/LICENSE.GPLv2;md5=b234ee4d69f5fce4486a80fdaf4a4263 file://core/deps/picotcp/LICENSE.GPLv3;md5=d32239bcb673463ab874e80d47fae504"
CORE_OBJECTS = "core/rec-ARM64/ngen_arm64.o core/rec-ARM64/rec_arm64.o core/rend/gles/gles.o core/imgread/chd.o core/libretro/vmem_utils.o"
require rotate-disc.inc
SRC_URI += "file://rotate-flycast2021-ram.patch"
CXXFLAGS:append = " -D_GNU_SOURCE"
LIC_FILES_CHKSUM:append = " file://core/deps/vixl/aarch64/assembler-aarch64.cc;endline=25;md5=d3a8de5fa4ec7a4f3918d6856e6feb24"
do_install:append() {
    grep -Eq ' U memfd_create@GLIBC_' "${T}/core-imports" || bbfatal "No Linux RAM backing in Flycast 2021"
    head -n 25 "${S}/core/deps/vixl/aarch64/assembler-aarch64.cc" > "${D}${datadir}/licenses/${PN}/VIXL"
}
