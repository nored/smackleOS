# PokeDaisy linux/libretro-ds/CMakeLists.txt: Nintendo DS over DSperate.
CORE_ID = "pokedaisy_ds"
require rotate-pokedaisy.inc
inherit python3native
LICENSE:append = " & GPL-3.0-or-later"
LR_PIN = "801a2dc2bd9ddc6ec66eefd7b8f621d1d4b8adb6"
DS_PIN = "99618eb956c66083618395dbae9bb5cbf0241d16"
SRC_URI += "https://codeload.github.com/thwonp/dsperate-lr/tar.gz/${LR_PIN};name=wrapper;downloadfilename=dsperate-lr-801a2dc.tar.gz \
            https://codeload.github.com/beebono/DSperate/tar.gz/${DS_PIN};name=engine;downloadfilename=DSperate-99618eb.tar.gz"
SRC_URI[wrapper.sha256sum] = "362c7e415f6c13aff06a8200b348000e21e6984a8cc449e2c403df442478af4a"
SRC_URI[engine.sha256sum] = "02962b14b45063b0c1dd1cf4aa928c00265b572cc490a57683cbc2647efb896d"
CORE_TREES += "dsperate-lr-${LR_PIN}:third_party/dsperate-lr DSperate-${DS_PIN}:third_party/dsperate-lr/DSperate"
OECMAKE_SOURCEPATH = "${S}/linux/libretro-ds"
EXTRA_OECMAKE += "-DBUILD_TESTING=OFF -DDSPERATE_JIT=ON -DDSPERATE_NEON=ON"
CORE_OBJECTS = "pd_ds_libretro.cpp.o"
CORE_LICENSES += "third_party/dsperate-lr/LICENSE"
LIC_FILES_CHKSUM:append = " file://${WORKDIR}/pokedaisy_ds.notice;md5=af4a2d380f7272d47309e7a9bedd35a2 \
    file://third_party/dsperate-lr/LICENSE;md5=d32239bcb673463ab874e80d47fae504 \
    file://third_party/dsperate-lr/DSperate/LICENSE;md5=d32239bcb673463ab874e80d47fae504"
