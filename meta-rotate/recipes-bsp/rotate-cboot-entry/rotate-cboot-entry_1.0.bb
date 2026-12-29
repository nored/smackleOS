SUMMARY = "RG Rotate aligned Linux entry for the fixed 1H10 cboot load address"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/COPYING.MIT;md5=3da9cfbcb788c80a0384361b4de20420"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
SRC_URI = "file://rotate-cboot-entry.S"
S = "${WORKDIR}"
inherit deploy

do_compile() {
    ${CC} ${CFLAGS} -g0 -fno-lto -c rotate-cboot-entry.S -o entry.o
    LC_ALL=C ${READELF} -r entry.o > relocations
    grep -Fxq 'There are no relocations in this file.' relocations || bbfatal "Unresolved cboot entry"
    ${OBJCOPY} -O binary --only-section=.text entry.o rotate-cboot-entry.bin
    test "$(stat -c %s rotate-cboot-entry.bin)" = 1572864 || bbfatal "Invalid cboot prefix length"
}

do_deploy() {
    install -Dm0644 rotate-cboot-entry.bin "${DEPLOYDIR}/rotate-cboot-entry.bin"
}
addtask deploy after do_compile before do_build
