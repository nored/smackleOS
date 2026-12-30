# PokeDaisy's three cores, from its source release. The archive has empty
# submodule folders; each recipe names the trees it fills them with as
# name:folder in CORE_TREES (SUBMODULES.txt in the archive has the pins).
PD_VERSION = "1.7.3"
SRC_URI = "https://pokedaisy.com/dl/v${PD_VERSION}/pokedaisy-${PD_VERSION}-source.tar.gz;name=pokedaisy \
           https://codeload.github.com/madler/zlib/tar.gz/${ZLIB_PIN};name=zlib;downloadfilename=zlib-51b7f2a.tar.gz"
SRC_URI += "file://pokedaisy-host.patch"
SRC_URI[pokedaisy.sha256sum] = "752d43725ed9506d5a579acd1e7dfd8e28c5d8c43acf70f4ecdbcb8f3336911f"
ZLIB_PIN = "51b7f2abdade71cd9bb0e7a373ef2610ec6f9daf"
SRC_URI[zlib.sha256sum] = "d9e270d46252734aa49770fbc544125391617956266f220bd63216c834f3a522"
CORE_TREES = "zlib-${ZLIB_PIN}:third_party/zlib"
S = "${WORKDIR}/pokedaisy-${PD_VERSION}"
B = "${WORKDIR}/build"
LICENSE = "GPL-3.0-only & Zlib"
LIC_FILES_CHKSUM = "file://LICENSE;md5=5b4473596678d62d9d83096273422c8c \
    file://NOTICE;md5=280af3130a9d3bb4f60989f30e314183 \
    file://third_party/zlib/LICENSE;md5=b51a40671bc46e961c0498897742c0b8"
CORE_LICENSES = "LICENSE third_party/zlib/LICENSE"
inherit cmake
require rotate-core-trees.inc
require rotate-core.inc
OECMAKE_TARGET_COMPILE = "${CORE_ID}_libretro"
EXTRA_OECMAKE += "-DCMAKE_BUILD_TYPE=Release"
CORE_OBJDIR = "${B}/CMakeFiles/${CORE_ID}_libretro.dir"
require rotate-handheld.inc
# Section 7(b) of its license: its NOTICE stays with the core.
do_install:append() {
    install -m0644 "${S}/NOTICE" "${D}${datadir}/licenses/${PN}/POKEDAISY-NOTICE"
}
