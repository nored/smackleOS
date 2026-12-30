SUMMARY = "Standalone Dreamcast emulator for the second smackleOS Dreamcast choice"
LICENSE = "GPL-2.0-or-later & MIT & BSL-1.0 & BSD-3-Clause & BSD-2-Clause & MPL-2.0 & Zlib"
LIC_FILES_CHKSUM = " \
    file://LICENSE;md5=b234ee4d69f5fce4486a80fdaf4a4263 \
    file://core/deps/DreamPicoPort-API/LICENSE;md5=ee0c4c189a3bc50347ef2f9e019a55a6 \
    file://core/deps/asio/asio/LICENSE_1_0.txt;md5=e4224ccaecb14d942c71d31bef20d78c \
    file://core/deps/libchdr/LICENSE.txt;md5=bbefe6d56c3df4080ce1f8e0541c2b34 \
    file://core/deps/libjuice/LICENSE;md5=815ca599c9df247a0c7f619bab123dad \
    file://core/deps/rcheevos/LICENSE;md5=466b936a0a89a7677882b9a92c189c2f \
    file://core/deps/tinygettext/LICENSE.md;md5=458c3e19ee1d162f681fa6fd25cdf333 \
    file://core/deps/websocketpp/COPYING;md5=4d168d763c111f4ffc62249870e4e0ea \
    file://core/deps/tinygettext/external/tinycmmc/LICENSE.md;md5=c2e5d58e152a5cdd0ec8cd439b13bf5a \
"

inherit cmake pkgconfig
COMPATIBLE_MACHINE = "^rg-rotate$"
FILESEXTRAPATHS:prepend := "${ROTATE_INPUT_DIR}:${THISDIR}/../smackleos/files:"
DEPENDS += "libsdl2 alsa-lib curl libusb1 freetype zlib virtual/egl virtual/libgles2"
RDEPENDS:${PN} += "bash"

SRC_URI = " \
    https://codeload.github.com/flyinghead/flycast/tar.gz/5aa091fde632fb332c8d8c34e280d62dc951954c;downloadfilename=flycast-flycast-5aa091fde632fb332c8d8c34e280d62dc951954c.tar.gz;name=flycast \
    https://codeload.github.com/OrangeFox86/DreamPicoPort-API/tar.gz/e06d9f6c59833fc7bb7f2a33c960614489811ef8;downloadfilename=flycast-DreamPicoPort-API-e06d9f6c59833fc7bb7f2a33c960614489811ef8.tar.gz;name=dreampicoportapi \
    https://codeload.github.com/flyinghead/asio/tar.gz/d3402006e84efb6114ff93e4f2b8508412ed80d5;downloadfilename=flycast-asio-d3402006e84efb6114ff93e4f2b8508412ed80d5.tar.gz;name=asio \
    https://codeload.github.com/flyinghead/libchdr/tar.gz/5f82799f2c8cad1e9cd26d39a0f8d36369a5534b;downloadfilename=flycast-libchdr-5f82799f2c8cad1e9cd26d39a0f8d36369a5534b.tar.gz;name=libchdr \
    https://codeload.github.com/paullouisageneau/libjuice/tar.gz/77daa8befd828046169adbb012d8de928bfdcdd4;downloadfilename=flycast-libjuice-77daa8befd828046169adbb012d8de928bfdcdd4.tar.gz;name=libjuice \
    https://codeload.github.com/RetroAchievements/rcheevos/tar.gz/3106e6d3d274b63c59976cb07dda94a292ab45ca;downloadfilename=flycast-rcheevos-3106e6d3d274b63c59976cb07dda94a292ab45ca.tar.gz;name=rcheevos \
    https://codeload.github.com/flyinghead/tinygettext/tar.gz/41572a67f96013691685a38f0032f3c97aa34f79;downloadfilename=flycast-tinygettext-41572a67f96013691685a38f0032f3c97aa34f79.tar.gz;name=tinygettext \
    https://codeload.github.com/zaphoyd/websocketpp/tar.gz/1b11fd301531e6df35a6107c1e8665b1e77a2d8e;downloadfilename=flycast-websocketpp-1b11fd301531e6df35a6107c1e8665b1e77a2d8e.tar.gz;name=websocketpp \
    https://codeload.github.com/Grumbel/tinycmmc/tar.gz/9a51e13802d930feb7261ba8876940659b258cb7;downloadfilename=flycast-tinycmmc-9a51e13802d930feb7261ba8876940659b258cb7.tar.gz;name=tinycmmc \
    file://rotate-flycast.patch \
    file://rotate-flycast-timing.patch \
    file://rotate-flycast-trace.h file://rotate-flycast-trace.cpp \
    file://rotate-evdev.h file://rotate-pulse.h file://rotate-dac.h \
    file://rotate-pad.c \
    file://Flycast.sh \
"
SRC_URI[flycast.sha256sum] = "e33c0db25a297a94312288d3056bed43ef1dd8cb8e26fc7538f16d679e51da33"
SRC_URI[dreampicoportapi.sha256sum] = "96cda92f84de0f6eae1a240fdd43bf3b410334e325d2f2148a1fb4553629f236"
SRC_URI[asio.sha256sum] = "0364ea2e2b9c1623e32a9587e0e2da08669f0f8d0f6be9abaa48e57d992ed079"
SRC_URI[libchdr.sha256sum] = "11b01f5d376128c78100e48ad5db34edd0d33510fd047a5a22c03aa8e35cfd00"
SRC_URI[libjuice.sha256sum] = "2cf9d6e37974bdf330b92692229b0af72ca9fe2d767893c81a776cafb9369471"
SRC_URI[rcheevos.sha256sum] = "97f94c416a24bb7965f2ce80af37b6c8001958bd5680b0535bbcf275d4d6654b"
SRC_URI[tinygettext.sha256sum] = "1ceb1c0f77caaf500806cdd8a14e122762e43ce3a399a2aa228dfc0174ede709"
SRC_URI[websocketpp.sha256sum] = "1b88a0d45642bb2f9e4144ddf2e2586b112c669f176d257333a75e8a926683ae"
SRC_URI[tinycmmc.sha256sum] = "60ed6cd061401ad76ebcde9e4b8847b85b4dfa0a86cf2bd7d99fa01f9a233a1d"
S = "${WORKDIR}/flycast-5aa091fde632fb332c8d8c34e280d62dc951954c"

# Each archive is fetched and verified independently. Preserve the upstream
# submodule layout, including the nested tinycmmc build macros.
python do_unpack:append() {
    import os
    import shutil
    def place(source, target):
        dest = os.path.join(d.getVar("S"), target)
        if os.path.isdir(dest):
            os.rmdir(dest)
        os.rename(os.path.join(d.getVar("WORKDIR"), source), dest)
    place("DreamPicoPort-API-e06d9f6c59833fc7bb7f2a33c960614489811ef8", "core/deps/DreamPicoPort-API")
    place("asio-d3402006e84efb6114ff93e4f2b8508412ed80d5", "core/deps/asio")
    place("libchdr-5f82799f2c8cad1e9cd26d39a0f8d36369a5534b", "core/deps/libchdr")
    place("libjuice-77daa8befd828046169adbb012d8de928bfdcdd4", "core/deps/libjuice")
    place("rcheevos-3106e6d3d274b63c59976cb07dda94a292ab45ca", "core/deps/rcheevos")
    place("tinygettext-41572a67f96013691685a38f0032f3c97aa34f79", "core/deps/tinygettext")
    place("websocketpp-1b11fd301531e6df35a6107c1e8665b1e77a2d8e", "core/deps/websocketpp")
    place("tinycmmc-9a51e13802d930feb7261ba8876940659b258cb7", "core/deps/tinygettext/external/tinycmmc")
    shutil.copyfile(os.path.join(d.getVar("WORKDIR"), "rotate-dac.h"),
                    os.path.join(d.getVar("S"), "core/audio/rotate-dac.h"))
    for name in ("rotate-flycast-trace.h", "rotate-flycast-trace.cpp"):
        shutil.copyfile(os.path.join(d.getVar("WORKDIR"), name), os.path.join(d.getVar("S"), "core", name))
    for name in ("rotate-evdev.h", "rotate-pulse.h", "rotate-pad.c"):
        shutil.copyfile(os.path.join(d.getVar("WORKDIR"), name), os.path.join(d.getVar("S"), "core/sdl", name))
}

EXTRA_OECMAKE = " \
    -DARCHITECTURE=arm64 -DLIBRETRO=OFF -DUSE_OPENGL=ON -DUSE_GLES=ON -DUSE_VULKAN=OFF \
    -DUSE_HOST_SDL=ON -DUSE_HOST_LIBZIP=OFF -DUSE_HOST_LIBCHDR=OFF -DWITH_SYSTEM_ZLIB=ON \
    -DUSE_ALSA=ON -DUSE_LIBAO=OFF -DUSE_PULSEAUDIO=OFF -DUSE_OSS=OFF \
    -DUSE_LUA=OFF -DUSE_BREAKPAD=OFF -DUSE_DISCORD=OFF -DUSE_LIBCDIO=OFF \
    -DUSE_OPENMP=ON -DBUILD_TESTS=OFF -DENABLE_CTEST=OFF -DBUILD_TESTING=OFF -DBUILD_SHARED_LIBS=OFF \
    -DDREAMPICOPORT_ADD_LIBUSB=OFF -DFETCHCONTENT_FULLY_DISCONNECTED=ON \
    -DCMAKE_DISABLE_FIND_PACKAGE_tinycmmc=TRUE -DCMAKE_DISABLE_FIND_PACKAGE_MiniUPnPc=TRUE -DCMAKE_EXPORT_COMPILE_COMMANDS=ON \
"
OECMAKE_TARGET_COMPILE = "flycast"
do_configure:append() {
    for flag in '-DGLES3' '-DUSE_ALSA' '-DUSE_SDL' '-DPAGE_SIZE=4096' '-fopenmp' \
        '-DUSE_DREAMLINK_DEVICES=1' 'rec-ARM64/rec_arm64.cpp' 'core/sdl/rotate-pad.c' \
        'core/audio/audiobackend_alsa.cpp' 'core/sdl/dreampicoport.cpp' 'core/rotate-flycast-trace.cpp' \
        'core/deps/libchdr/src/libchdr_chd.c' 'core/deps/rcheevos/src/rc_client.c'; do
        grep -Fq -- "$flag" ${B}/compile_commands.json || bbfatal "Flycast missing $flag"
    done
}
do_install() {
    ${READELF} -h ${B}/flycast | grep -q 'Machine:.*AArch64' || bbfatal "Wrong Flycast architecture"
    ${READELF} -d "${B}/flycast" >"${T}/flycast-needed"
    for lib in SDL2-2.0 asound curl freetype gomp usb-1.0 z; do
        grep -F 'NEEDED' "${T}/flycast-needed" | grep -Fq "[lib$lib.so" ||
            bbfatal "Flycast missing target dependency lib$lib"
    done
    install -Dm0755 ${B}/flycast ${D}${bindir}/flycast
    install -Dm0755 ${WORKDIR}/Flycast.sh ${D}/mnt/SDCARD/Emulators/Flycast/Flycast.sh
}
FILES:${PN} += "/mnt/SDCARD/Emulators/Flycast"
