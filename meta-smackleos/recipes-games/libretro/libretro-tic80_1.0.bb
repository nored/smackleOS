# smackleOS mk/build-tic80.sh
CORE_ID = "tic80"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${WORKDIR}/tic80.notice;md5=809c19bd854bd31c6922c7cd8d886d8d"
SRCREV = "b3dbd597eecfe6742f64001c2fe5ba6c1afe55d9"
require rotate-tic80-sources.inc
inherit cmake
# Janet verifies its generated C file with cksum.
DEPENDS += "coreutils-native"
require rotate-core.inc
require rotate-core-imports.inc
export SOURCE_DATE_EPOCH = "1793124592"
EXTRA_OECMAKE = "-DBUILD_LIBRETRO=ON -DBUILD_PLAYER=OFF -DBUILD_SDL=OFF -DBUILD_SDLGPU=OFF -DBUILD_SOKOL=OFF -DBUILD_EDITORS=OFF -DBUILD_SURF=OFF -DBUILD_TOOLS=OFF -DBUILD_PRO=OFF -DBUILD_DEMO_CARTS=OFF -DBUILD_STATIC=ON -DBUILD_TOUCH_INPUT=OFF -DBUILD_WITH_ALL=ON -DBUILD_WITH_RUBY=OFF -DBUILD_WITH_FORTH=OFF -DBUILD_WITH_GRAVITY=OFF -DBUILD_WITH_MINISCRIPT=OFF -DBUILD_WITH_ZLIB=ON"
EXTRA_OECMAKE += "-DCMAKE_BUILD_TYPE=Release -DCMAKE_EXPORT_COMPILE_COMMANDS=ON \
    -DCMAKE_POSITION_INDEPENDENT_CODE=ON -DPREFER_SYSTEM_LIBRARIES=OFF \
    -DLIBRETRO_STATIC=OFF -DPK_ENABLE_OS=OFF -DPK_ENABLE_THREADS=OFF \
    -DTIC_JANET_SOURCE=${B}/janet-generator/build/c/janet.c"
OECMAKE_TARGET_COMPILE = "${CORE_ID}_libretro"
CORE_OUTPUT = "${B}/bin/${CORE_FILE}"
SRC_URI += "file://tic80-no-state.patch"
SRC_URI += "file://rotate-tic80-cross.patch file://rotate-tic80-save.patch"
LICENSE:append = " & LGPL-2.1-or-later & libpng-2.0 & Zlib & 0BSD & BSD-3-Clause"
CORE_LICENSES = " \
    LICENSE THIRD_PARTY_LICENSES.md LICENSES/0BSD.txt \
    LICENSES/BSD-3-Clause.txt LICENSES/GPL-3.0-or-later.txt LICENSES/LGPL-2.1-or-later.txt \
    LICENSES/LicenseRef-Public-Domain.txt LICENSES/MIT.txt LICENSES/Unlicense.txt \
    LICENSES/Zlib.txt LICENSES/libpng-2.0.txt vendor/blip-buf/license.txt \
    vendor/giflib/COPYING vendor/janet/LICENSE vendor/libpng/LICENSE \
    vendor/moonscript/LICENSE vendor/pocketpy/LICENSE vendor/quickjs/LICENSE \
    vendor/squirrel/COPYRIGHT vendor/wasm3/LICENSE vendor/wren/LICENSE \
    vendor/yuescript/LICENSE vendor/zlib/LICENSE \
"
LIC_FILES_CHKSUM:append = " \
    file://LICENSE;md5=a954a69f40fac61a7a00097f2be76f8e \
    file://THIRD_PARTY_LICENSES.md;md5=c28af02fd7417167933ee489c7ac43bf \
    file://LICENSES/0BSD.txt;md5=f667a3c3830a55a17ec3067709f4526c \
    file://LICENSES/BSD-3-Clause.txt;md5=71f739ef75581cae312e8c711bcdab16 \
    file://LICENSES/GPL-3.0-or-later.txt;md5=75d892af193fd5a298f724c4377d8f62 \
    file://LICENSES/LGPL-2.1-or-later.txt;md5=310c7c93cf5181c6b0cc8229a1f3c6f6 \
    file://LICENSES/LicenseRef-Public-Domain.txt;md5=9028c25f8111431d446a637f143ee81a \
    file://LICENSES/MIT.txt;md5=3912d958d00bac4a6b550f75d7c806bb \
    file://LICENSES/Unlicense.txt;md5=e8e91b27aa96b3fd1efdf8af3b146284 \
    file://LICENSES/Zlib.txt;md5=f280d30a16e2d9de7ef0e99da64c78fd \
    file://LICENSES/libpng-2.0.txt;md5=d2741fc8f57779bae3e99bbfdab91ac1 \
    file://vendor/blip-buf/license.txt;md5=7266a93b753b03bc5f00522e65722b79 \
    file://vendor/giflib/COPYING;md5=ae11c61b04b2917be39b11f78d71519a \
    file://vendor/janet/LICENSE;md5=a933f4666fdaa6eed3df3b9b0189afd4 \
    file://vendor/libpng/LICENSE;md5=0fdbfbe10fc294a6fca24dc76134222a \
    file://vendor/moonscript/LICENSE;md5=fa3a3e59277b5cbf532945d3f1b6f027 \
    file://vendor/pocketpy/LICENSE;md5=224889df377610675315e194ac59276c \
    file://vendor/quickjs/LICENSE;md5=7d9f1f9af65f3cca7f8bcc065cc4c4e3 \
    file://vendor/squirrel/COPYRIGHT;md5=90e6c1980123c04baa9bf73185790620 \
    file://vendor/wasm3/LICENSE;md5=ac9ceaa6b70f5d2a88c024143aeee653 \
    file://vendor/wren/LICENSE;md5=30eefe6cc4e08121aae136eafbee21b5 \
    file://vendor/yuescript/LICENSE;md5=112ec8b74a68b3226e4d9403b719559e \
    file://vendor/zlib/LICENSE;md5=b51a40671bc46e961c0498897742c0b8 \
"

# The upstream bootstrap rules use CC and immediately execute janet_boot.
# Keep the host objects out of the target sources and build tree of the core.
do_configure:prepend() {
    cp -R "${S}/vendor/janet" "${B}/janet-generator"
    oe_runmake -C "${B}/janet-generator" CC="${BUILD_CC} ${BUILD_CFLAGS} ${BUILD_LDFLAGS}" \
        'JANET_BUILD=\"e1963cd\"' JANET_PATH=/usr/lib/janet build/c/janet.c
    grep -Fxq '#define JANET_BUILD "e1963cd"' "${B}/janet-generator/build/c/janet.c" \
        || bbfatal "Wrong Janet bootstrap revision"
}

do_configure:append() {
    grep -Eq '^#define TIC_VERSION_DIR +"v1\.4\.1"$' "${B}/version.h" || bbfatal "Wrong TIC-80 version"
    grep -Eq '^#define TIC_VERSION_YEAR +"2026"$' "${B}/version.h" || bbfatal "Wrong TIC-80 year"
    for lang in LUA MOON YUE FENNEL WREN SQUIRREL JS PYTHON JANET SCHEME WASM; do
        grep -Fxq "BUILD_WITH_$lang:BOOL=ON" "${B}/CMakeCache.txt" || bbfatal "Missing $lang"
        grep -F 'src/script.c' "${B}/compile_commands.json" | grep -Fq -- "-DTIC_BUILD_WITH_$lang" \
            || bbfatal "Unregistered $lang"
    done
    for lang in RUBY FORTH GRAVITY MINISCRIPT; do
        grep -Fxq "BUILD_WITH_$lang:BOOL=OFF" "${B}/CMakeCache.txt" || bbfatal "Unexpected $lang"
    done
}
do_install:append() {
    if grep -Eq 'NEEDED.*\[(lib(z|png|SDL|lua|janet|quickjs|pocketpy|curl)[.0-9-])' "${T}/needed"; then
        bbfatal "Unexpected shared TIC-80 dependency"
    fi
}
