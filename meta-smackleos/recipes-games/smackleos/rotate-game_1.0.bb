SUMMARY = "Local smackleOS game diagnostics for provisioned Rotate test units"
LICENSE = "GPL-3.0-only & MIT"
LIC_FILES_CHKSUM = "file://LICENSE;md5=1ebbd3e34237af26da5dc08a4e440464 \
                    file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
FILESEXTRAPATHS:prepend := "/work/sources:${ROTATE_INPUT_DIR}:"
SRC_URI = "file://zyperos-test-tools-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar \
           file://rotate-game.patch file://rotate-evdev.h file://rotate-panel.h file://rotate-game"
S = "${WORKDIR}/zyperos-test-tools"
DEPENDS = "libdrm"
inherit smackle-rename
RDEPENDS:${PN} = "python3-core python3-io python3-json python3-crypt python3-threading coreutils diffutils busybox"

do_compile() {
    for tool in shot input perf perf-check; do
        ${CC} ${CFLAGS} -std=gnu11 -I${WORKDIR} -I${STAGING_INCDIR}/libdrm \
            tools/px2-$tool.c ${LDFLAGS} -o px2-$tool -lm
    done
    ${CC} ${CFLAGS} -std=gnu11 tools/px2-open.c src/ctl.c ${LDFLAGS} -o px2-open
}

do_install() {
    install -Dm0755 ${WORKDIR}/rotate-game ${D}${bindir}/rotate-game
    tools=${D}${libexecdir}/rotate/game
    install -d -m0700 "$tools"
    install -m0700 px2-open px2-shot px2-input px2-perf px2-perf-check "$tools/"
    install -m0700 tools/px2-snap.sh "$tools/px2-snap"
}
FILES:${PN} += "${libexecdir}/rotate/game"
