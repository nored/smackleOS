# The generated test workload and the one-track test disc stay in the
# build environment. The two check programs use the pinned libretro header where needed.
FILESEXTRAPATHS:prepend := "/work/sources:"
SRC_URI += "file://zyperos-disc-tests-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar"
inherit smackle-rename
DISC_TESTS = "${WORKDIR}/zyperos-disc-tests"
LIC_FILES_CHKSUM:append = " file://${DISC_TESTS}/LICENSE;md5=1ebbd3e34237af26da5dc08a4e440464 \
    file://${DISC_TESTS}/diatom/src/libretro.h;beginline=10;endline=27;md5=9e3866076cdb881c8bec21d5743095e6"
