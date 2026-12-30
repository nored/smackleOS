# smackleOS mk/build-mupen64plus-next.sh
CORE_ID = "mupen64plus_next"
LICENSE = "GPL-2.0-only"
LIC_FILES_CHKSUM = "file://${WORKDIR}/mupen64plus_next.notice;md5=91ce088450f253143f2b13f216dcc7dc"
CORE_REPO = "libretro/mupen64plus-libretro-nx"
SRCREV = "f275caf4b2bfa1e6d1c51636746ea793f3d80320"
SRC_URI[sha256sum] = "1810b7bbdc4abfdeee8a9f7f99c4a91dab601a228935802317c25a43d7cf9dbb"
CORE_SUBDIR = "."
CORE_MAKE = "platform=arm64_cortex_a53_gles3 ARCH=aarch64 WITH_DYNAREC=aarch64 STRINGS='${STRINGS}' GIT_VERSION=' f275caf'"
require rotate-archive.inc
CORE_LICENSES = "LICENSE GLideN64/LICENSE"
LIC_FILES_CHKSUM:append = " file://LICENSE;md5=b234ee4d69f5fce4486a80fdaf4a4263 file://GLideN64/LICENSE;md5=5a1c077bd756952f02f730c9c07b18ca"
require rotate-libco.inc
DEPENDS += "virtual/egl virtual/libgles2"
SRC_URI += "file://mupen64plus-next-new-frame-swap.patch"
do_compile:append() {
    test -s "${S}/mupen64plus-core/src/device/r4300/new_dynarec/new_dynarec.o"
    test -s "${S}/mupen64plus-core/src/device/r4300/new_dynarec/arm64/linkage_arm64.o"
}
