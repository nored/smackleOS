SUMMARY = "On-device DSperate regression checks against the installed Diatom core"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
LICENSE = "GPL-3.0-only & MPL-2.0 & MIT & BSD-2-Clause"
LIC_FILES_CHKSUM = "file://LICENSE;md5=1ebbd3e34237af26da5dc08a4e440464 \
                    file://diatom/LICENSE;md5=f75d2927d3c1ed2414ef72048f5ad640 \
                    file://diatom/src/libretro.h;beginline=10;endline=27;md5=9e3866076cdb881c8bec21d5743095e6 \
                    file://diatom/vendor/lz4/LICENSE;md5=5cd5f851b52ec832b10eedb3f01f885a"
FILESEXTRAPATHS:prepend := "${THISDIR}/../smackleos/files:/work/sources:"
SRC_URI = "file://zyperos-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar \
           file://zyperos-ds-tests-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar \
           file://rotate-ds-check file://rotate-stylus.h file://rotate-stylus-check.c"
S = "${WORKDIR}/zyperos"
inherit smackle-rename
DS_CHECKS = "rtc extbg state bios zipcache unload mic"
DS_STATE_SHA256 = "9345c20d9a735040b049ded9b60e3b047dc46a5816cd98ddcbadcbda16b1df79"
RDEPENDS:${PN} = "libretro-dsperate rotate-core-check coreutils"

python do_configure() {
    import gzip, hashlib, pathlib, shutil
    src = pathlib.Path(d.getVar("WORKDIR")) / "zyperos-ds-tests/tools"
    tools = pathlib.Path(d.getVar("S")) / "tools"
    tools.mkdir(exist_ok=True)
    for check in d.getVar("DS_CHECKS").split():
        shutil.copyfile(src / ("dsperate-%s-check.c" % check), tools / ("dsperate-%s-check.c" % check))
    # This is upstream's self-generated counter fixture, independent of user saves.
    data = gzip.decompress((src / "dsperate-state-v305.state.gz").read_bytes())
    if hashlib.sha256(data).hexdigest() != d.getVar("DS_STATE_SHA256"):
        bb.fatal("Unexpected DSperate v3.0.5 fixture")
    (tools / "v305.state").write_bytes(data)
}

do_compile() {
    ${CC} ${CFLAGS} -std=gnu11 -Wall -Wextra -Wno-unused-parameter -Idiatom/src -Idiatom/include \
        ${LDFLAGS} -o ds-check-stylus ${WORKDIR}/rotate-stylus-check.c diatom/src/screens.c diatom/src/scale.c
    for name in ${DS_CHECKS}; do
        optimize=-O1
        set --
        case "$name" in
            bios) set -- src/dsbios.c src/statepeek.c diatom/src/statefile.c diatom/vendor/lz4/lz4.c ;;
            mic) optimize=-O2; set -- diatom/src/mic.c ;;
        esac
        ${CC} ${CFLAGS} -std=gnu11 "$optimize" -Wall -Wextra -Werror \
            -Idiatom/src -Idiatom/vendor/lz4 ${LDFLAGS} -o "ds-check-$name" \
            "tools/dsperate-$name-check.c" "$@" -ldl
    done
}

do_install() {
    install -Dm0755 ${WORKDIR}/rotate-ds-check ${D}${bindir}/rotate-ds-check
    for name in stylus ${DS_CHECKS}; do
        install -Dm0755 "ds-check-$name" "${D}${libexecdir}/rotate/ds/$name"
    done
    install -Dm0644 tools/v305.state ${D}${datadir}/rotate/ds/v305.state
    install -Dm0644 diatom/vendor/lz4/LICENSE ${D}${datadir}/licenses/${PN}/lz4
    sed -n '10,27p' diatom/src/libretro.h > ${D}${datadir}/licenses/${PN}/libretro
}
FILES:${PN} += "${datadir}/rotate/ds ${datadir}/licenses/${PN}"
