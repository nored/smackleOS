# PokeDaisy libretro/armgba/CMakeLists.txt: Game Boy Advance over armGBA.
CORE_ID = "pokedaisy_gba"
require rotate-pokedaisy.inc
LICENSE:append = " & MPL-2.0 & MIT & PD"
ARMGBA_PIN = "385879ae336c489e75d1102292a0dd2324407d1f"
SRC_URI += "https://codeload.github.com/ratherDashing/armGBA/tar.gz/${ARMGBA_PIN};name=armgba;downloadfilename=armGBA-385879a.tar.gz"
SRC_URI[armgba.sha256sum] = "5a6dfed3586c6400561ca22a74f8e945162fc72776dcc7963163221346ee9b1d"
CORE_TREES += "armGBA-${ARMGBA_PIN}:third_party/armgba"
OECMAKE_SOURCEPATH = "${S}/libretro/armgba"
CORE_OBJECTS = "glibc_compat.c.o ${S}/libretro/pd_libretro.c.o"
CORE_LICENSES += "third_party/armgba/LICENSES/MPL-2.0.txt"
LIC_FILES_CHKSUM:append = " file://${WORKDIR}/pokedaisy_gba.notice;md5=98ef475d5d79b35f7b5d9960ea07c32a \
    file://third_party/armgba/LICENSES/MPL-2.0.txt;md5=f75d2927d3c1ed2414ef72048f5ad640"
# The libretro-common MIT grants, file by file.
SRC_URI += "file://rotate-core-credits.py"
python do_patch:append() {
    import runpy
    from pathlib import Path
    credits = runpy.run_path(d.expand("${WORKDIR}/rotate-core-credits.py"))["credits"]
    credits(d.expand("${S}/third_party/armgba/libretro/deps"), d.getVar("CORE_ID"))
}
CORE_LICENSES += "third_party/armgba/libretro/deps/MIT-NOTICES"
