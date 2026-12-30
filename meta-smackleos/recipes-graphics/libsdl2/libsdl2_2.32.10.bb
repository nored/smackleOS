require recipes-graphics/libsdl2/libsdl2_2.30.1.bb
FILESEXTRAPATHS:prepend := "/work/sources:/work/sources/plastron/buildroot/board/zyperos/patches/sdl2:"
SRC_URI = "file://SDL2-${PV}.tar.gz"
SRC_URI[sha256sum] = "5f5993c530f084535c65a6879e9b26ad441169b3e25d789d83287040a9ca5165"
EXTRA_OECMAKE:remove = "-DSDL_DUMMYVIDEO=OFF"
EXTRA_OECMAKE:append = " -DSDL_DUMMYVIDEO=ON"
SRC_URI:append:class-target = " file://0001-evdev-buttons-only-gamepad-is-a-joystick.patch"
SRC_URI:append:class-target = " file://0002-kmsdrm-turn-the-output-for-a-panel-mounted-turned.patch"
SRC_URI:append:class-target = " file://0003-evdev-scan-for-keyboards-without-udev.patch"
SRC_URI:append:class-target = " file://0004-kmsdrm-no-default-arrow-on-a-handheld.patch"
SRC_URI:append:class-target = " file://0005-kmsdrm-a-surface-format-the-display-s-plane-takes.patch"
SRC_URI:append:class-target = " file://0005-kmsdrm-ask-for-the-display-as-the-first-frame-goes-up.patch"
SRC_URI:append:class-target = " file://0006-kmsdrm-keep-the-drawn-frame-when-the-mode-stays.patch"
SRC_URI:append:class-target = " file://0007-kmsdrm-a-turned-panel-shows-the-last-frame.patch"
SRC_URI:append:class-target = " file://rotate-kms-timing.patch"
# The upstream copyright year changed from 2024 to 2025.
LIC_FILES_CHKSUM:remove = "file://LICENSE.txt;md5=25231a5b96ccdd8f39eb53c07717be64"
LIC_FILES_CHKSUM:append = " file://LICENSE.txt;md5=cbf0e3161523f9a9315b6b915c5c4457"

# KMSDRM is conditional on successful EGL detection. The inherited
# recipe otherwise pulls virtual/egl only with its desktop GL option.
DEPENDS:append:class-target = " virtual/egl libglvnd"
do_configure:append:rg-rotate:class-target() {
    for feature in VIDEO_DRIVER_KMSDRM VIDEO_OPENGL_EGL VIDEO_OPENGL VIDEO_OPENGL_ES VIDEO_OPENGL_ES2 VIDEO_RENDER_OGL VIDEO_RENDER_OGL_ES VIDEO_RENDER_OGL_ES2 JOYSTICK_LINUX; do
        grep -Eq "^#define SDL_$feature[[:space:]]+1$" ${B}/SDL_config.h.intermediate ||
            bbfatal "SDL omitted $feature"
    done
}
