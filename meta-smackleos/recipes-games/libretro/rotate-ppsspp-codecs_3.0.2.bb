SUMMARY = "Private static media libraries from PPSSPP's FFmpeg fork"
LICENSE = "LGPL-2.1-or-later"
LIC_FILES_CHKSUM = " \
    file://COPYING.LGPLv2.1;md5=bd7a443320af8c812e4c18d1b79df004 \
    file://LICENSE.md;md5=acda96fe91ccaabc9cd9d541806a0d37 \
"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
inherit nopackages pkgconfig
require rotate-ppsspp-codecs-sources.inc
DEPENDS += "zlib"
B = "${WORKDIR}/build"
PSP_PREFIX = "/sysroot-only/ppsspp-ffmpeg"
SYSROOT_DIRS = "${PSP_PREFIX}"
export revision = "3.0.2-1e3b4965632f"
# linux_arm64.sh's exact codec choices. Never use its host compiler or
# install its checked-in binaries. Build only in a clean output tree.
PSP_COMPONENTS = " \
    --enable-decoder=h264 --enable-decoder=mpeg4 --enable-decoder=mpeg2video \
    --enable-decoder=mjpeg --enable-decoder=mjpegb --enable-decoder=aac \
    --enable-decoder=aac_latm --enable-decoder=atrac3 --enable-decoder=atrac3p \
    --enable-decoder=mp3 --enable-decoder=pcm_s16le --enable-decoder=pcm_s8 \
    --enable-demuxer=h264 --enable-demuxer=m4v --enable-demuxer=mpegvideo \
    --enable-demuxer=mpegps --enable-demuxer=mp3 --enable-demuxer=avi \
    --enable-demuxer=aac --enable-demuxer=pmp --enable-demuxer=oma \
    --enable-demuxer=pcm_s16le --enable-demuxer=pcm_s8 --enable-demuxer=wav \
    --enable-encoder=huffyuv --enable-encoder=ffv1 --enable-encoder=mjpeg \
    --enable-encoder=pcm_s16le --enable-muxer=avi --enable-parser=h264 \
    --enable-parser=mpeg4video --enable-parser=mpegaudio --enable-parser=mpegvideo \
    --enable-parser=aac --enable-parser=aac_latm \
"
do_configure[cleandirs] = "${B}"
do_configure() {
    "${S}/configure" --target-os=linux --arch=aarch64 --enable-cross-compile \
        --prefix="${PSP_PREFIX}" --libdir="${PSP_PREFIX}/lib" --shlibdir="${PSP_PREFIX}/lib" --incdir="${PSP_PREFIX}/include" --sysroot="${RECIPE_SYSROOT}" \
        --cross-prefix="${TARGET_PREFIX}" --host-cc="${BUILD_CC}" \
        --cc="${CC}" --cxx="${CXX}" --ld="${CC}" --as="${CC}" \
        --ar="${AR}" --nm="${NM}" --ranlib="${RANLIB}" --pkg-config=pkg-config \
        --extra-cflags="-O3 -fasm -Wno-psabi -fno-short-enums -fno-strict-aliasing -finline-limit=300" \
        --extra-libs=-lgcc --disable-shared --enable-static --enable-zlib \
        --enable-pic --disable-everything --disable-avdevice --disable-filters \
        --disable-programs --disable-network --disable-avfilter --disable-postproc \
        --disable-encoders --disable-protocols --disable-hwaccels --disable-doc \
        --disable-stripping --disable-bzlib --disable-lzma --disable-sdl \
        --disable-xlib --disable-vaapi --disable-vdpau ${PSP_COMPONENTS}
    # FFmpeg embeds the full configure command, including sysroot paths.
    sed -i 's|^#define FFMPEG_CONFIGURATION .*|#define FFMPEG_CONFIGURATION "PPSSPP ${revision} static aarch64 ${PSP_COMPONENTS}"|' config.h
    for flag in ARCH_AARCH64 HAVE_NEON CONFIG_ZLIB CONFIG_STATIC CONFIG_PIC \
            CONFIG_H264_DECODER CONFIG_ATRAC3_DECODER CONFIG_ATRAC3P_DECODER; do
        grep -Fxq "#define $flag 1" config.h || bbfatal "Missing $flag"
    done
    for flag in CONFIG_SHARED CONFIG_NETWORK CONFIG_GPL CONFIG_NONFREE; do
        grep -Fxq "#define $flag 0" config.h || bbfatal "Unexpected $flag"
    done
}
do_compile() {
    oe_runmake
}
do_install() {
    oe_runmake DESTDIR="${D}" install-libs install-headers
    dest="${D}${PSP_PREFIX}"
    rm -f "$dest"/lib/pkgconfig/*.pc
    for lib in avcodec avformat avutil swresample swscale; do
        file="$dest/lib/lib$lib.a"
        cmp "lib$lib/lib$lib.a" "$file"
        ${READELF} -h "$file" > "${T}/headers"
        awk '/Machine:/ { seen++; if ($NF != "AArch64") exit 1 } END { if (!seen) exit 1 }' "${T}/headers" \
            || bbfatal "Invalid $lib archive"
    done
    ${NM} --defined-only "$dest/lib/libavcodec.a" > "${T}/codec-symbols"
    for codec in ff_h264_decoder ff_atrac3_decoder ff_atrac3p_decoder; do
        grep -q " $codec$" "${T}/codec-symbols" || bbfatal "Missing $codec"
    done
    install -Dm0644 "${S}/COPYING.LGPLv2.1" "$dest/COPYING.LGPLv2.1"
}
