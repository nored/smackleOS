# smackleOS mk/fetch-vendor.sh
CORE_ID = "stella2014"
LICENSE = "GPL-2.0-only & MIT"
LIC_FILES_CHKSUM = "file://${WORKDIR}/stella2014.notice;md5=b5398f99ab8c178b4df4183492791e6a"
CORE_REFERENCE_SHA256 = "b237ddd54c534558552ff5951be46964a4b5fa9f32df87888e180757cb96a2d0"
CORE_REPO = "libretro/stella2014-libretro"
SRCREV = "7d1361e407e63f29e52892655069e5fb4096e691"
SRC_URI[sha256sum] = "c0f5e53f3c21e7760e434784634d44a02e57a30917da5279cfd3add4736afd82"
CORE_LICENSES = "stella/license.txt MIT-NOTICES"
LIC_FILES_CHKSUM:append = " file://stella/license.txt;md5=435d4178fd08b25f9cf911f1c3a0ce1d file://MIT-NOTICES;md5=de51dbd9493de114d603bf920c9ebfed"
require rotate-rebuilt.inc
