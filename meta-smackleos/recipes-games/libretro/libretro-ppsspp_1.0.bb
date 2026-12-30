# smackleOS mk/build-ppsspp.sh
CORE_ID = "ppsspp"
LICENSE = "GPL-2.0-or-later"
LIC_FILES_CHKSUM = "file://${WORKDIR}/ppsspp.notice;md5=ed2a7d2b6efeb72acd6e88cad9299aaf"
SRCREV = "fa50bb1976065c4f8b1b47af227d367fe9771555"
require rotate-ppsspp-sources.inc
inherit cmake pkgconfig python3native
require rotate-core.inc
require rotate-core-imports.inc
DEPENDS += "zlib rotate-ppsspp-codecs"
PSP_FFMPEG = "${RECIPE_SYSROOT}/sysroot-only/ppsspp-ffmpeg"
EXTRA_OECMAKE = "-DLIBRETRO=ON -DFORCED_CPU=aarch64 -DUSING_GLES2=ON -DUSING_FBDEV=ON -DUSING_EGL=OFF -DVULKAN=OFF -DUSE_VULKAN_DISPLAY_KHR=OFF -DUSING_X11_VULKAN=OFF -DUSE_WAYLAND_WSI=OFF -DUSE_FFMPEG=ON -DUSE_SYSTEM_FFMPEG=OFF -DBUILD_SHARED_LIBS=OFF -DANDROID=OFF -DWIN32=OFF -DAPPLE=OFF -DUSING_QT_UI=OFF -DUNITTEST=OFF -DSIMULATOR=OFF -DHEADLESS=OFF -DUSE_DISCORD=OFF -DUSE_MINIUPNPC=OFF"
EXTRA_OECMAKE += "-DCMAKE_BUILD_TYPE=Release -DCMAKE_POSITION_INDEPENDENT_CODE=ON -DCMAKE_EXPORT_COMPILE_COMMANDS=ON \
    -DFFMPEG_DIR=${PSP_FFMPEG} -DCMAKE_REQUIRE_FIND_PACKAGE_ZLIB=ON \
    -DUSE_SYSTEM_LIBPNG=OFF -DUSE_SYSTEM_LIBCHDR=OFF -DUSE_SYSTEM_ZSTD=OFF \
    -DUSE_SYSTEM_LIBZIP=OFF -DUSE_SYSTEM_SNAPPY=OFF -DUSE_SYSTEM_RAPIDJSON=OFF \
    -DUSE_SYSTEM_FREETYPE=OFF -DFETCHCONTENT_FULLY_DISCONNECTED=ON"
OECMAKE_TARGET_COMPILE = "${CORE_ID}_libretro"
DEPENDS += "virtual/egl virtual/libgles2"
SRC_URI += "file://ppsspp-serialize-size.patch"
SRC_URI += "file://ppsspp-audio-thread.patch"
SRC_URI += "file://ppsspp-context-null.patch"
SRC_URI += "file://ppsspp-gl-draw-range.patch"
SRC_URI += "file://ppsspp-panfrost-blit.patch"
SRC_URI += "file://ppsspp-vertex-pairs.patch"
SRC_URI += "file://ppsspp-vfpu-jit.patch"
SRC_URI += "file://ppsspp-vfpu-dot.patch"
SRC_URI += "file://ppsspp-jit-blocks.patch"
SRC_URI += "file://ppsspp-tc-float-bounds.patch"
SRC_URI += "file://ppsspp-frontend-frameskip.patch"
SRC_URI += "file://ppsspp-boot-unload.patch"
SRC_URI += "file://ppsspp-gl3-frontend-procs.patch"
SRC_URI += "file://ppsspp-gl3-fallback.patch"
SRC_URI += "file://ppsspp-copy-caps.patch"
SRC_URI += "file://rotate-ppsspp-version.patch file://ppsspp-copy-check.py"
CFLAGS:append = " -Ofast -fno-tree-slp-vectorize -mno-outline-atomics -mtune=cortex-a55"
CXXFLAGS:append = " -Ofast -fno-tree-slp-vectorize -mno-outline-atomics -mtune=cortex-a55"
do_configure:prepend() {
    unset FFMPEG_DIR
}
do_configure:append() {
    for lib in avcodec avformat avutil swresample swscale; do
        grep -Fxq "FFmpeg_LIBRARY_$lib:FILEPATH=${PSP_FFMPEG}/lib/lib$lib.a" "${B}/CMakeCache.txt" \
            || bbfatal "Wrong PSP $lib archive"
        grep -Fxq "FFmpeg_INCLUDE_$lib:PATH=${PSP_FFMPEG}/include" "${B}/CMakeCache.txt" \
            || bbfatal "Wrong PSP $lib headers"
    done
    "${PYTHON}" "${WORKDIR}/ppsspp-copy-check.py" "${B}"
}
do_compile:append() {
    for file in Core/MIPS/ARM64/Arm64Jit Core/MIPS/ARM64/Arm64CompVFPU GPU/Common/VertexDecoderArm64; do
        test -s "${B}/CMakeFiles/Core.dir/$file.cpp.o" || bbfatal "Missing $file"
        for flag in __LIBRETRO__ USING_GLES2 USING_FBDEV USE_FFMPEG=1; do
            grep -F "$file.cpp" "${B}/compile_commands.json" | grep -Fq -- "-D$flag" \
                || bbfatal "Missing $flag on $file"
        done
    done
    set -- $(find ${B} -type f -name ${CORE_FILE})
    [ "$#" = 1 ] || bbfatal "Expected one PPSSPP core"
    install -m 0755 "$1" "${T}/${CORE_FILE}"
}
CORE_OUTPUT = "${T}/${CORE_FILE}"
DATA_FOLDER = "PPSSPP"
DATA_SOURCE = "${S}/assets"
DATA_SHA = "28710ec72df453e824376c055b49d33197bb91bf4245c7c2fda6b59b287f4b30"
require rotate-assets.inc
LICENSE:append = " & LGPL-2.1-or-later & Apache-2.0 & MIT & BSD-3-Clause & Zlib"
CORE_LICENSES = "LICENSE.TXT ext/armips/LICENSE.txt ext/armips/ext/filesystem/LICENSE ext/cityhash/COPYING ext/cpu_features/LICENSE ext/gason/LICENSE ext/glslang/LICENSE.txt ext/libchdr/LICENSE.txt ext/nanosvg/LICENSE.txt ext/rapidjson/license.txt ext/rcheevos/LICENSE ext/snappy/COPYING ext/SPIRV-Cross/LICENSE ext/udis86/LICENSE ext/zstd/LICENSE"
LIC_FILES_CHKSUM:append = " \
    file://LICENSE.TXT;md5=e336f8162cddec7981e240f46825d8a2 \
    file://ext/armips/LICENSE.txt;md5=3d0461a430755a381c57f2d49282e3c7 \
    file://ext/armips/ext/filesystem/LICENSE;md5=0e30d84046fa808d0addd61d412bc9d1 \
    file://ext/cityhash/COPYING;md5=f714c995c5bd9b175938acdd69226b60 \
    file://ext/cpu_features/LICENSE;md5=31a8379f6fe09baf921e654832ac5700 \
    file://ext/gason/LICENSE;md5=79b99167f0b83f17a9168f206394b1b9 \
    file://ext/glslang/LICENSE.txt;md5=2a2b5acd7bc4844964cfda45fe807dc3 \
    file://ext/libchdr/LICENSE.txt;md5=bbefe6d56c3df4080ce1f8e0541c2b34 \
    file://ext/nanosvg/LICENSE.txt;md5=078690812af4ba8567fcc2af2ca1d307 \
    file://ext/rapidjson/license.txt;md5=ba04aa8f65de1396a7e59d1d746c2125 \
    file://ext/rcheevos/LICENSE;md5=466b936a0a89a7677882b9a92c189c2f \
    file://ext/snappy/COPYING;md5=b2c8cef4261c6377dcae51b2903d704b \
    file://ext/SPIRV-Cross/LICENSE;md5=3b83ef96387f14655fc854ddc3c6bd57 \
    file://ext/udis86/LICENSE;md5=ab079829a9e47b6d81dab3bf5da3f638 \
    file://ext/zstd/LICENSE;md5=0822a32f7acdbe013606746641746ee8 \
"
do_install:append() {
    install -m0644 "${PSP_FFMPEG}/COPYING.LGPLv2.1" "${D}${datadir}/licenses/${PN}/"
    for soname in libz.so.1 libGLESv2.so.2 libEGL.so.1; do
        grep -Fq "[$soname]" "${T}/needed" || bbfatal "Missing PSP $soname"
    done
    if grep -Eq 'NEEDED.*lib(avcodec|avformat|avutil|swresample|swscale)\.' "${T}/needed"; then
        bbfatal "Unexpected system FFmpeg"
    fi
}
