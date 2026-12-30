SUMMARY = "On-device loader checks and generated gpSP and SuperGrafx workloads"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
LICENSE = "GPL-3.0-only & MIT"
LIC_FILES_CHKSUM = "file://LICENSE;md5=1ebbd3e34237af26da5dc08a4e440464 \
                    file://diatom/src/libretro.h;beginline=10;endline=27;md5=9e3866076cdb881c8bec21d5743095e6"
FILESEXTRAPATHS:prepend := "/work/sources:"
SRC_URI = "file://zyperos-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar \
           file://zyperos-small-tests-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar \
           file://rotate-small-check"
S = "${WORKDIR}/zyperos"
inherit smackle-rename
RDEPENDS:${PN} = "rotate-core-check coreutils libretro-mednafen-vb libretro-vecx \
    libretro-gearcoleco libretro-gambatte libretro-prboom libretro-snes9x \
    libretro-gpsp libretro-mednafen-supergrafx"

do_compile() {
    for name in gpsp sgx; do
        ${CC} ${CFLAGS} -std=gnu11 -O1 -Wall -Wextra -Werror -Idiatom/src \
            ${LDFLAGS} -o "small-check-$name" \
            "${WORKDIR}/zyperos-small-tests/tools/$name-check.c" -ldl
    done
}

do_install() {
    install -Dm0755 ${WORKDIR}/rotate-small-check ${D}${bindir}/rotate-small-check
    for name in gpsp sgx; do
        install -Dm0755 "small-check-$name" "${D}${libexecdir}/rotate/small/$name"
    done
}
FILES:${PN} += "${libexecdir}/rotate/small"
