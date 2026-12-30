SUMMARY = "Check that the target loader resolves Diatom's complete libretro API"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/COPYING.MIT;md5=3da9cfbcb788c80a0384361b4de20420 \
                    file://zyperos/diatom/src/libretro.h;beginline=10;endline=27;md5=9e3866076cdb881c8bec21d5743095e6"
FILESEXTRAPATHS:prepend := "/work/sources:"
SRC_URI = "file://rotate-core-check.c file://zyperos-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar"
S = "${WORKDIR}"
DEPENDS += "virtual/egl virtual/libgles2"
do_compile() {
    ${CC} ${CFLAGS} ${LDFLAGS} -Izyperos/diatom/src rotate-core-check.c -o rotate-core-check \
        -ldl -Wl,--no-as-needed -lEGL -lGLESv2 -Wl,--as-needed
}
do_install() {
    install -Dm0755 rotate-core-check ${D}${bindir}/rotate-core-check
}
