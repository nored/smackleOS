SUMMARY = "Private Opera, blueMSX, mGBA, fake08 and TIC-80 state and input checks"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/COPYING.MIT;md5=3da9cfbcb788c80a0384361b4de20420"
SRC_URI = "file://rotate-handheld-check.c file://rotate-msx-check.c file://rotate-tic80-fixtures.py"
require rotate-disc-tests.inc
inherit nopackages python3native
S = "${WORKDIR}"
SYSROOT_DIRS = "/sysroot-only/rotate-handheld"
do_compile() {
    ${CC} ${CFLAGS} -std=gnu11 -Wall -Wextra -Werror -I"${DISC_TESTS}/diatom/src" \
        -o msx-check rotate-msx-check.c ${LDFLAGS} -ldl
    "${PYTHON}" "${WORKDIR}/rotate-tic80-fixtures.py"
    ${CC} ${CFLAGS} -std=gnu11 -Wall -Wextra -Werror -I"${DISC_TESTS}/diatom/src" \
        -o check rotate-handheld-check.c ${LDFLAGS} -ldl
}
do_install() {
    install -Dm0755 msx-check "${D}/sysroot-only/rotate-handheld/msx-check"
    install -Dm0755 check "${D}/sysroot-only/rotate-handheld/check"
}
