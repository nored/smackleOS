# smackleOS mk/fetch-vendor.sh and THIRD-PARTY-LICENSES.md
CORE_ID = "opera"
LICENSE = "LicenseRef-opera-noncommercial & LGPL-2.1-only & GPL-2.0-only & MIT & MIT-0"
NO_GENERIC_LICENSE[LicenseRef-opera-noncommercial] = "FREEDO-NOTICE"
LIC_FILES_CHKSUM = "file://${WORKDIR}/opera.notice;md5=31032ceafe8fcc17bf2df02f6544c669"
CORE_REFERENCE_SHA256 = "6d849ed4e515663601a4518f1dbe66a9af9cb82f9e8d7a7bcf73042d8e0947f2"
CORE_REPO = "libretro/opera-libretro"
SRCREV = "370d9a25c030bb9de4aade371b31045691c40a95"
SRC_URI[sha256sum] = "cb7176d654861502e7bef1b3d1914393522dfdf94abb9e80a6b61cc8796804ba"
CORE_LICENSES = "MIT-NOTICES FREEDO-NOTICE OPERA-BOOT-NOTICE"
LIC_FILES_CHKSUM:append = " file://MIT-NOTICES;md5=74d096b3953701c7eddea85109b68cb9 file://FREEDO-NOTICE;md5=ff7b7f2ffa7fc3b9bc219cc94b5018c8 file://OPERA-BOOT-NOTICE;md5=963f0b765cac4e5efa71750134c64bb6"
require rotate-rebuilt.inc
SRC_URI += "file://rotate-opera-cross.patch"
CORE_OPTIONS = "HAVE_CHD=1 HAVE_CDROM=0 SYSTEM_ZLIB=1 THREADED_DSP=1"
do_compile:append() {
    for object in formats/chd/rchd formats/flac/rflac formats/7z/r7z_lzma encodings/encoding_rzstd \
                  encodings/encoding_deflate rthreads/rthreads rthreads/retro_eventcount queues/retro_spsc; do
        test -s "${S}/libretro-common/$object.o" || bbfatal "Opera missing $object"
    done
}
do_install:append() {
    grep -Fq '[libz.so.1]' "${T}/needed" || bbfatal "Opera requires target zlib"
}
