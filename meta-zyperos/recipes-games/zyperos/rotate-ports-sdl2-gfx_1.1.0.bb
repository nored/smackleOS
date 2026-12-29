SUMMARY = "SDL2 graphics primitives and image transforms for standalone ports"
HOMEPAGE = "https://www.ferzkopp.net/Software/SDL2_gfx/"
LICENSE = "Zlib"
LIC_FILES_CHKSUM = "file://COPYING;md5=e04e1feb331457e9da15e0c88d0e8097 file://SDL2_gfxPrimitives.h;beginline=1;endline=28;md5=23c80b3636da5e1d13c072032b1f22f1"
SRC_URI = "https://www.ferzkopp.net/Software/SDL2_gfx/SDL2_gfx-${PV}.tar.gz"
SRC_URI[sha256sum] = "9843924d46eacbabba685a239cf2284b948766a20ef2caa48cb18462a3295caf"
# The 1.1.0 archive contains a 1.0.0 tree with a 1.0 SONAME.
S = "${WORKDIR}/SDL2_gfx-1.0.0"
COMPATIBLE_MACHINE = "^rg-rotate$"
DEPENDS = "libsdl2"
inherit autotools pkgconfig
EXTRA_OECONF = "--disable-static --enable-shared --disable-mmx --disable-sdltest"

# The OE SDL recipe disables its binconfig utility. Keep the upstream
# configure checks pointed at our patched target SDL2 via pkg-config.
export SDL2_CONFIG = "${B}/sdl2-config"
export SDL_CONFIG = "${B}/sdl2-config"
do_configure:prepend() {
    cat >"${B}/sdl2-config" <<'EOF'
#!/bin/sh
set -eu
for option in "$@"; do
    case "$option" in
        --version) exec pkg-config --modversion sdl2 ;;
        --cflags) exec pkg-config --cflags sdl2 ;;
        --libs) exec pkg-config --libs sdl2 ;;
        --prefix=*|--exec-prefix=*) ;;
        *) exit 1 ;;
    esac
done
exit 1
EOF
    chmod 0755 "${B}/sdl2-config"
}
# The shipped configure uses SDL_CFLAGS and SDL_LIBS. Keep that macro
# version, as newer SDL2 autotools macros use different variable names.
do_configure() {
    # The 2012 config.sub does not know aarch64.
    install -m0755 ${STAGING_DATADIR_NATIVE}/gnu-config/config.sub ${STAGING_DATADIR_NATIVE}/gnu-config/config.guess ${S}/
    oe_runconf
}
do_install:append() {
    so=${D}${libdir}/libSDL2_gfx-1.0.so.0
    ${READELF} -h "$so" | grep -q 'Machine:.*AArch64' || bbfatal "Wrong SDL2_gfx architecture"
    ${READELF} -d "$so" | grep -F 'Library soname: [libSDL2_gfx-1.0.so.0]' || bbfatal "Unexpected SDL2_gfx ABI"
    ${READELF} -d "$so" | grep -F 'Shared library: [libSDL2-2.0.so.0]' || bbfatal "Missing target SDL2 dependency"
    ${NM} -D --defined-only "$so" | grep -qw pixelRGBA || bbfatal "Missing drawing API"
    ${NM} -D --defined-only "$so" | grep -qw rotozoomSurface || bbfatal "Missing transforms"
    install -Dm0644 ${S}/COPYING ${D}${datadir}/licenses/${PN}/COPYING
}
FILES:${PN} += "${datadir}/licenses/${PN}"

# Keep our own package names. The library naming class would call these libjpeg,
# libicu or similar and collide with the regular packages.
AUTO_LIBNAME_PKGS = ""
