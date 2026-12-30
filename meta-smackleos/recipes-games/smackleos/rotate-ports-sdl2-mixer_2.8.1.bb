SUMMARY = "SDL2_mixer for standalone ports"
HOMEPAGE = "https://github.com/libsdl-org/SDL_mixer"
LICENSE = "Zlib"
LIC_FILES_CHKSUM = "file://LICENSE.txt;md5=fbb0010b2f7cf6e8a13bcac1ef4d2455"
# 139 PortMaster ports expect this library from the system. meta-oe has 2.0.4,
# where Mix_PlayChannel and others are macros. Ports built against 2.6 and
# later look them up as functions and would not start.
SRC_URI = "https://github.com/libsdl-org/SDL_mixer/releases/download/release-${PV}/SDL2_mixer-${PV}.tar.gz"
SRC_URI[sha256sum] = "cb760211b056bfe44f4a1e180cc7cb201137e4d1572f2002cc1be728efd22660"
S = "${WORKDIR}/SDL2_mixer-${PV}"
COMPATIBLE_MACHINE = "^rg-rotate$"
DEPENDS = "libsdl2 fluidsynth libmodplug"
inherit autotools pkgconfig
# The decoders in the source for Ogg, FLAC and MP3. Opus stays out, as in smackleOS.
# The other libraries are linked, so package dependencies follow from the file.
EXTRA_OECONF = "--disable-static --enable-shared --disable-sdltest \
    --enable-music-ogg-stb --enable-music-flac-drflac --enable-music-mp3-minimp3 \
    --enable-music-mod-modplug --disable-music-mod-modplug-shared --disable-music-mod-xmp \
    --enable-music-midi-fluidsynth --disable-music-midi-fluidsynth-shared --enable-music-midi-timidity \
    --disable-music-opus --disable-music-wavpack --disable-music-gme"
do_configure() {
    # Use the release's own configure. It finds SDL2 through pkg-config.
    oe_runconf
}
do_install:append() {
    so=${D}${libdir}/libSDL2_mixer-2.0.so.0
    ${READELF} -h "$so" | grep -q 'Machine:.*AArch64' || bbfatal "Wrong SDL2_mixer architecture"
    ${READELF} -d "$so" | grep -F 'Library soname: [libSDL2_mixer-2.0.so.0]' || bbfatal "Unexpected SDL2_mixer ABI"
    for api in Mix_OpenAudioDevice Mix_PlayChannel Mix_LoadWAV Mix_MusicDuration Mix_LoadMUS_RW; do
        ${NM} -D --defined-only "$so" | grep -qw $api || bbfatal "Missing SDL2_mixer function $api"
    done
    for lib in libmodplug libfluidsynth; do
        ${READELF} -d "$so" | grep -q "NEEDED.*$lib" || bbfatal "SDL2_mixer lacks $lib"
    done
    install -Dm0644 ${S}/LICENSE.txt ${D}${datadir}/licenses/${PN}/LICENSE.txt
}
FILES:${PN} += "${datadir}/licenses/${PN}"
AUTO_LIBNAME_PKGS = ""
