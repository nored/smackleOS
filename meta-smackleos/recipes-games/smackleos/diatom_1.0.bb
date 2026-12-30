SUMMARY = "Diatom resident libretro frontend for RG Rotate"
LICENSE = "MPL-2.0 & MIT & BSD-2-Clause & GPL-3.0-only"
LIC_FILES_CHKSUM = "file://diatom/LICENSE;md5=f75d2927d3c1ed2414ef72048f5ad640 file://LICENSE;md5=1ebbd3e34237af26da5dc08a4e440464"
require rotate-app.inc
DEPENDS += "virtual/egl virtual/libgles2 virtual/libgbm"
SRC_URI += "file://rotate-save-tests.patch file://rotate-save-exit.patch file://rotate-save-check file://rotate-save-owner.c file://rotate-resume.c"
PACKAGES =+ "${PN}-save-check"
PACKAGES =+ "${PN}-rumble-check"
FILES:${PN}-rumble-check = "${libexecdir}/rotate/rumble-check"
FILES:${PN}-save-check = "${bindir}/rotate-save-check ${libexecdir}/rotate/save"
RDEPENDS:${PN}-save-check = "coreutils libretro-fake08-save-check"
SRC_URI += "file://rotate-trace.patch file://rotate-diatom-input.patch file://rotate-diatom-display.patch file://rotate-hud.patch file://rotate-usb-mixer.patch file://rotate-touch.patch file://rotate-stylus.h file://rotate-touch.h file://rotate-trace.h file://diatom-rotate.c file://drmcard.h"
SRC_URI += "file://rotate-sleep.h file://rotate-sleep.patch"
SRC_URI += "file://rotate-dvfs.patch"
SRC_URI += "file://rotate-ipc-server.patch"
SRC_URI += "file://rotate-game-handoff.patch"
SRC_URI += "file://rotate-owner-server.patch"
SRC_URI += "file://rotate-autosave.h file://rotate-snapshot-server.patch"
SRC_URI += "file://rotate-dac-game.patch"
SRC_URI += "file://rotate-gamepad.patch file://rotate-guest.h file://rotate-pad-check.c"
SRC_URI += "file://rotate-sleep-state.patch"
SRC_URI += "file://pokedaisy-diatom.patch file://pokedaisy-requests.patch"
PACKAGES =+ "${PN}-pad-check"
FILES:${PN}-pad-check = "${libexecdir}/rotate/pad-check"
do_configure:append() {
    install -m0644 ${WORKDIR}/rotate-guest.h ${WORKDIR}/rotate-gamepad.h ${S}/diatom/src/
    install -m0644 ${WORKDIR}/rotate-pad-check.c ${S}/diatom/test/
    install -m0644 ${WORKDIR}/rotate-autosave.h ${S}/diatom/src/
    install -m 0644 ${WORKDIR}/rotate-sleep.h ${S}/diatom/src/
    install -m 0644 ${WORKDIR}/rotate-resume.c ${S}/diatom/test/resume_test.c
    install -m 0644 ${WORKDIR}/rotate-stylus.h ${WORKDIR}/rotate-touch.h ${WORKDIR}/rotate-trace.h ${S}/diatom/src/
    install -m 0644 ${WORKDIR}/diatom-rotate.c ${S}/diatom/port/rgrotate.c
    install -Dm0644 ${WORKDIR}/drmcard.h ${S}/plastron/buildroot/package/splash/src/drmcard.h
    echo 'include port/pixel2.mk' > ${S}/diatom/port/rgrotate.mk
}
do_compile() {
    oe_runmake -C diatom PORT=rgrotate CC="${CC}" all
    # Match the source lists of check-savegames, check-savetail and
    # check-statefile. The first two directly include src/save.c.
    cd diatom
    ${CC} ${CFLAGS} -std=gnu11 -Wall -Wextra -Werror -Isrc -Iinclude \
        -o rotate-pad-check test/rotate-pad-check.c ${LDFLAGS}
    # Match check-rumble. Redirect the evdev calls only in the model object.
    ${CC} ${CFLAGS} -std=gnu11 -Wall -Wextra -Wno-unused-parameter -O1 -g \
        -Itest/fakeinc -Iinclude -Iport -include test/rumble_fake.h \
        -c -o rotate-rumble-model.o port/rumble_evdev.c
    ${CC} ${CFLAGS} -std=gnu11 -Wall -Wextra -Wno-unused-parameter -O1 -g \
        -Itest/fakeinc -Iinclude -Iport ${LDFLAGS} -o rotate-rumble \
        test/rumble_test.c rotate-rumble-model.o -lpthread
    ${CC} ${CFLAGS} -std=gnu11 -Wall -Wextra -Werror ${LDFLAGS} -o rotate-owner ${WORKDIR}/rotate-save-owner.c
    for name in statefile savegames savetail resume; do
        set --
        if [ "$name" != statefile ]; then set -- src/gbclock.c -lpthread -lz; fi
        ${CC} ${CFLAGS} -std=gnu11 -Wall -Wextra -Wno-unused-parameter \
            -Isrc -Iinclude -Ivendor/lz4 ${LDFLAGS} -o "rotate-$name" \
            "test/$name"_test.c src/statefile.c vendor/lz4/lz4.c "$@"
    done
}
do_install() {
    install -Dm0755 diatom/rotate-pad-check ${D}${libexecdir}/rotate/pad-check
    install -Dm0755 diatom/rotate-rumble ${D}${libexecdir}/rotate/rumble-check
    install -Dm0755 ${WORKDIR}/rotate-save-check ${D}${bindir}/rotate-save-check
    for name in statefile savegames savetail resume; do
        install -Dm0755 "diatom/rotate-$name" "${D}${libexecdir}/rotate/save/$name"
    done
    install -Dm4755 diatom/rotate-owner ${D}${libexecdir}/rotate/save/owner
    install -Dm0755 diatom/build/rgrotate/diatom ${D}${APPDIR}/diatom
    install -Dm0644 diatom/LICENSE ${D}${datadir}/licenses/diatom/LICENSE
    install -m 0644 diatom/THIRD-PARTY.md ${D}${datadir}/licenses/diatom/
}
FILES:${PN} += "${datadir}/licenses/diatom"
