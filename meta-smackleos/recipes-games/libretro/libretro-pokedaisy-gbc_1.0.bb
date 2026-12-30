# PokeDaisy libretro/CMakeLists.txt: Game Boy and Color over mGBA.
CORE_ID = "pokedaisy_gbc"
require rotate-pokedaisy.inc
LICENSE:append = " & MPL-2.0 & LGPL-2.1-only & BSD-3-Clause"
MGBA_PIN = "26b7884bc25a5933960f3cdcd98bac1ae14d42e2"
SRC_URI += "https://codeload.github.com/mgba-emu/mgba/tar.gz/${MGBA_PIN};name=mgba;downloadfilename=mgba-emu-26b7884.tar.gz"
SRC_URI[mgba.sha256sum] = "9475c26e9fa2f4b30c07ab6636e4b0a5b62e4baee2109ede7b2fecc52edae366"
CORE_TREES += "mgba-${MGBA_PIN}:third_party/mgba"
OECMAKE_SOURCEPATH = "${S}/libretro"
EXTRA_OECMAKE += "-DUSE_ZLIB=OFF -DUSE_MINIZIP=OFF -DUSE_EPOXY=OFF -DENABLE_SCRIPTING=OFF"
CORE_OBJECTS = "pd_libretro.c.o pd_lr_mem.c.o pd_ffmusic.c.o"
CORE_LICENSES += "third_party/mgba/LICENSE third_party/mgba/src/third-party/inih/LICENSE.txt \
    third_party/mgba/src/third-party/blip_buf/license.txt"
LIC_FILES_CHKSUM:append = " file://${WORKDIR}/pokedaisy_gbc.notice;md5=d8ff19562fef851382b75d73f9acdce8 \
    file://third_party/mgba/LICENSE;md5=815ca599c9df247a0c7f619bab123dad \
    file://third_party/mgba/src/third-party/inih/LICENSE.txt;md5=a7a95d2af90376e85a05318794e6f202"
