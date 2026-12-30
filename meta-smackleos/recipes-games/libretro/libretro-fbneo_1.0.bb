# smackleOS mk/fetch-vendor.sh and THIRD-PARTY-LICENSES.md
CORE_ID = "fbneo"
LICENSE = "LicenseRef-fbneo-noncommercial & MIT & BSD-3-Clause & OFL-1.1 & PD"
LIC_FILES_CHKSUM = "file://${WORKDIR}/fbneo.notice;md5=7cccb61a3d0d31af9eace321131fd243"
NO_GENERIC_LICENSE[LicenseRef-fbneo-noncommercial] = "src/license.txt"
CORE_REFERENCE_SHA256 = "f3140935e6c5396675b542b3396a9d107f5453d22df658f067ac1866f94e7616"
CORE_REPO = "libretro/FBNeo"
SRCREV = "da14132bab6683980b1ad7e4d0d6fd47bf06dce7"
SRC_URI[sha256sum] = "4dda7c871e9b1a47fe279f20e681fb78c0fb1ab71e3f69b1d07c4ad41e406d01"
CORE_LICENSES = "src/license.txt src/burn/drv/gba/license.txt src/burn/drv/snes/license.txt src/burner/libretro/deps/ugui/LICENSE.md src/dep/libs/dr_libs/LICENSE.txt src/dep/libs/libchdr/LICENSE.txt src/dep/libs/lzma/LICENSE MIT-NOTICES"
LIC_FILES_CHKSUM:append = " file://src/license.txt;md5=f61de60ada8817f1957a71b82dd3091f file://src/burn/drv/gba/license.txt;md5=c5f4a3f37eff4fe2396459a3b7e4c250 file://src/burn/drv/snes/license.txt;md5=d2b7848f499d73171b7c54aa91e518ef file://src/burner/libretro/deps/ugui/LICENSE.md;md5=46d116dc922d479cc8ec0a86d2b666c5 file://src/dep/libs/dr_libs/LICENSE.txt;md5=e72738c34d7259ee6cf57771ec5e9dec file://src/dep/libs/libchdr/LICENSE.txt;md5=bbefe6d56c3df4080ce1f8e0541c2b34 file://src/dep/libs/lzma/LICENSE;md5=3d1ec3e25748dcd6bbe8f0fb938a4fcf file://MIT-NOTICES;md5=d589be834f633a35e119229addfda2aa"
require rotate-rebuilt.inc
SRC_URI += "file://rotate-fbneo.mk file://rotate-fbneo-inputs.sha256"
CORE_SUBDIR = "src/burner/libretro"
# Use Makefile.all. Command-line assignments take precedence over Git
# discovery. The date and revision agree with both release object markers.
CORE_OPTIONS = "-f ${WORKDIR}/rotate-fbneo.mk SUBSET= REGEN_HEADERS=0 AUTOGEN_DATS=0 \
    GIT_VERSION=${CORE_SHORT_REV} GIT_DATE=261103 EXTERNAL_ZLIB=1 INCLUDE_7Z_SUPPORT=1 \
    INCLUDE_CHD_SUPPORT=1 CHD_LIBRETRO=0 USE_CYCLONE=0 USE_X64_DRC=0 USE_SPEEDHACKS=1 \
    FASTMATH=1 USE_EXPERIMENTAL_FLAGS=0 fbneo_libretro.so"
FILES:${PN} += "/mnt/SDCARD/Bios/fbneo/hiscore.dat"

rotate_stamp_revision() {
    export GIT_CEILING_DIRECTORIES="${WORKDIR}"
    (cd "${S}" && sha256sum -c "${WORKDIR}/rotate-fbneo-inputs.sha256")
}

do_compile:append() {
    for object in burn/burn burner/un7z burner/libretro/libretro cpu/m68k/m68kops \
                  burn/drv/neogeo/d_neogeo dep/libs/libchdr/libchdr_chd dep/libs/zstd/zstddeclib; do
        test -s "${S}/src/$object.o" || bbfatal "FBNeo missing $object"
    done
}
do_install:append() {
    grep -Fq '[libz.so.1]' "${T}/needed" || bbfatal "FBNeo requires target zlib"
    install -Dm0644 "${S}/metadata/hiscore.dat" "${D}/mnt/SDCARD/Bios/fbneo/hiscore.dat"
}
