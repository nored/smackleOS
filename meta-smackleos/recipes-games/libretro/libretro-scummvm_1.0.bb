# smackleOS mk/build-scummvm.sh
CORE_ID = "scummvm"
LICENSE = "GPL-3.0-or-later"
LIC_FILES_CHKSUM = "file://${WORKDIR}/scummvm.notice;md5=aa2c76c13789ed9f695cd79df4b4a6c1"
CORE_REPO = "scummvm/scummvm"
SRCREV = "7d2709da5136866589f7602f5f5a7b17de03420e"
SRC_URI[sha256sum] = "99c7de379c652a913fa5ab2407086f71cdd015b0f87b2f18af253c83397e0907"
CORE_SUBDIR = "backends/platform/libretro"
CORE_MAKE = "platform=unix TARGET_64BIT=1 USE_LIBCO=1 FORCE_OPENGLNONE=1 DEPS_SUBMODULES="
require rotate-archive.inc
CORE_LICENSES = "COPYING COPYRIGHT"
LIC_FILES_CHKSUM:append = " file://COPYING;md5=1ebbd3e34237af26da5dc08a4e440464 file://COPYRIGHT;md5=25de23ffdae9b73f24fba1d6df1cf480"
require rotate-libco.inc
DEPS_PIN = "bab7d258c451c0e7cba4b6a79f1b062c13efff38"
COMMON_PIN = "879c8d507b0b52e77e27d759239c2b5df1e26dfd"
SRC_URI += "https://github.com/libretro/libretro-deps/archive/${DEPS_PIN}.tar.gz;name=deps \
            https://github.com/libretro/libretro-common/archive/${COMMON_PIN}.tar.gz;name=common"
SRC_URI[deps.sha256sum] = "5adffd4f94d21d7efb6c6a224e34f1921faeda3f46083f36d158493dd4c952dd"
SRC_URI[common.sha256sum] = "b464f796ff9752f9fb53c4ced9a0346e428fdbf7786032abac79d106d7170fcd"
SRC_URI += "file://rotate-scummvm-cross.patch"
LDFLAGS:append = " -Wl,--no-undefined"
DEPENDS += "zip-native unzip-native python3-native"
ROTATE_LIBCO_PATH = "${S}/${CORE_SUBDIR}/deps/libretro-common/libco/aarch64.c"
# Stage both reviewed sources before the libco post-patch hook. Never
# overwrite the corrected source when rerunning the compilation task.
python do_unpack:append() {
    from pathlib import Path
    dest = Path(d.getVar("S")) / d.getVar("CORE_SUBDIR") / "deps"
    dest.mkdir()
    for name, pin in (("libretro-deps", "DEPS_PIN"), ("libretro-common", "COMMON_PIN")):
        (Path(d.getVar("WORKDIR")) / (name+"-"+d.getVar(pin))).rename(dest/name)
}
do_compile[cleandirs] += "${WORKDIR}/scummvm-assets"
do_compile:append() {
    rotate_core_make datafiles
    unzip -oq "${S}/${CORE_SUBDIR}/scummvm.zip" -d "${WORKDIR}/scummvm-assets"
}
DATA_FOLDER = "scummvm"
DATA_SOURCE = "${WORKDIR}/scummvm-assets/scummvm"
DATA_SHA = "9963089b5a25d85d352e59aec90cfd7f9d6d286576a545106189bf057d797251"
require rotate-assets.inc
do_install:append() {
    if grep -Eq 'NEEDED.*\[lib(EGL|GL)' "${T}/needed"; then
        bbfatal "ScummVM must use software rendering"
    fi
}
