# smackleOS mk/build-fake08.sh
CORE_ID = "fake08"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${WORKDIR}/fake08.notice;md5=892f45fdfa0a162edbfa8dc71e63e53b"
SRCREV = "814991a2571ad3970e386cef48f3b148aa1c27b9"
Z8LUA_REV = "e6928578d46b61fd5ea30cfcf547e855a30a0553"
SRC_URI = "https://codeload.github.com/jtothebell/fake-08/tar.gz/${SRCREV};downloadfilename=libretro-fake08-${SRCREV}.tar.gz;name=core \
           https://codeload.github.com/jtothebell/z8lua/tar.gz/${Z8LUA_REV};downloadfilename=libretro-z8lua-${Z8LUA_REV}.tar.gz;name=lua"
SRC_URI[core.sha256sum] = "c3ac9b0b93c0e4caa473128a48585e16c4304f8a1aa1b170f8622985202a852c"
SRC_URI[lua.sha256sum] = "e9fadd5bcc17bce83d242831c55a2b57a32b6997934278b1d960b3d13367b3a4"
S = "${WORKDIR}/fake-08-${SRCREV}"
python do_unpack:append() {
    from pathlib import Path
    dest = Path(d.getVar("S")) / "libs/z8lua"
    dest.rmdir()
    (Path(d.getVar("WORKDIR")) / ("z8lua-" + d.getVar("Z8LUA_REV"))).rename(dest)
}
CORE_MAKE = "platform=unix DEBUG=0"
CORE_SUBDIR = "platform/libretro"
require rotate-make.inc
CORE_OBJDIR = "${S}"
# Reviewed with GCC 13: both stack protector imports and the checked fprintf,
# memcpy, printf, snprintf, sprintf and vfprintf. CC and CXX carry the flags.
CORE_CHECKED_IMPORTS = "8"
CORE_OBJECTS = "libs/z8lua/eris.o libs/z8lua/lvm.o libs/z8lua/lpico8lib.o platform/libretro/libretro.o platform/libretro/libretrohost.o source/hostCommonFunctions.o source/vm.o source/Input.o source/Audio.o"
require rotate-handheld.inc
LICENSE:append = " & WTFPL & CC-BY-SA-3.0 & Zlib & LicenseRef-ConvertUTF"
NO_GENERIC_LICENSE[LicenseRef-ConvertUTF] = "libs/simpleini/ConvertUTF.c"
CORE_LICENSES = "LICENSE.MD libs/lodepng/LICENSE libs/miniz/LICENSE"
LIC_FILES_CHKSUM:append = " file://LICENSE.MD;md5=a382a7e446335d3ea20f85a21a5846ec \
    file://libs/lodepng/LICENSE;md5=0a21ed93a5d78a5a771d718fe4a4ebc5 \
    file://libs/miniz/LICENSE;md5=c41ee907cd38d2dac24eda44bd95ce35 \
    file://libs/z8lua/lua.h;beginline=495;endline=516;md5=5b312e2177353b48deb339d9b10a896f \
    file://libs/simpleini/SimpleIni.h;beginline=191;endline=209;md5=cc1cddecd847bfe3010adecbaa95e7ce \
    file://libs/simpleini/ConvertUTF.c;beginline=1;endline=21;md5=da6f386158089c9d77f1f86c307488fb"
LIC_FILES_CHKSUM:append = " file://${COREBASE}/meta/files/common-licenses/CC-BY-SA-3.0;md5=3248afbd148270ac7337a6f3e2558be5"
do_install:append() {
    install -m0644 "${COREBASE}/meta/files/common-licenses/CC-BY-SA-3.0" "${D}${datadir}/licenses/${PN}/CC-BY-SA-3.0"
    sed -n '495,516p' "${S}/libs/z8lua/lua.h" > "${D}${datadir}/licenses/${PN}/Lua"
    sed -n '191,209p' "${S}/libs/simpleini/SimpleIni.h" > "${D}${datadir}/licenses/${PN}/SimpleIni"
    sed -n '1,21p' "${S}/libs/simpleini/ConvertUTF.c" > "${D}${datadir}/licenses/${PN}/ConvertUTF"
}

SRC_URI += "file://fake08-load.patch"
SRC_URI += "file://fake08-states.patch"
SRC_URI += "file://fake08-bound-lua.patch"
SRC_URI += "file://fake08-input-taps.patch"

# Apply the Rotate save policy after the four pinned ZyperOS patches.
SRC_URI += "file://rotate-fake08-storage.patch file://rotate-fake08-resume.patch file://rotate-cartdata.h file://rotate-cartdata-test.cpp"
PACKAGES =+ "${PN}-save-check"
FILES:${PN}-save-check = "${libexecdir}/rotate/save/cartdata"
do_compile:prepend() {
    install -m0644 ${WORKDIR}/rotate-cartdata.h ${S}/source/
}
do_compile:append() {
    ${CXX} ${CXXFLAGS} -std=gnu++17 ${WORKDIR}/rotate-cartdata-test.cpp \
        ${LDFLAGS} -o ${B}/rotate-cartdata-test
}
do_install:append() {
    install -Dm0755 ${B}/rotate-cartdata-test ${D}${libexecdir}/rotate/save/cartdata
}
