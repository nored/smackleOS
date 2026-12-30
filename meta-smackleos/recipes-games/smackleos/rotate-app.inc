COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
FILESEXTRAPATHS:prepend := "/work/sources:${ROTATE_INPUT_DIR}:"
SRC_URI = "file://zyperos-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar file://rgrotate_input.h file://rotate-evdev.h file://rotate-gamepad.h file://rotate-dac.h file://rotate-panel.h file://rotate-gain.h file://rgrotate_thermal.h"
S = "${WORKDIR}/zyperos"
inherit pkgconfig smackle-rename
DEPENDS = "libsdl2 libdrm zlib xz alsa-lib"
APPDIR = "/mnt/SDCARD/smackleOS"
FILES:${PN} += "${APPDIR}"
do_configure() {
    install -m 0644 ${WORKDIR}/rotate-gamepad.h ${WORKDIR}/rotate-dac.h ${S}/src/device/
    install -m 0644 ${WORKDIR}/rotate-gain.h ${WORKDIR}/rgrotate_thermal.h ${WORKDIR}/rotate-panel.h ${WORKDIR}/rotate-evdev.h ${WORKDIR}/rgrotate_input.h ${S}/src/device/
}
