# smackleOS mk/fetch-vendor.sh
CORE_ID = "prosystem"
LICENSE = "GPL-2.0-only & Zlib & MIT"
LIC_FILES_CHKSUM = "file://${WORKDIR}/prosystem.notice;md5=014e85bdbd8efa793b769c8046f2ab95"
CORE_REFERENCE_SHA256 = "284a5c1390d47c00967bed8c8b83a14a04234508fff69ffac906d532f7db8a51"
CORE_REPO = "libretro/prosystem-libretro"
SRCREV = "8a88014287c7a01cd568067e5a557d0a2b2a051f"
SRC_URI[sha256sum] = "23401c8b104ef24db111bbc4b13e37f224ffe16febfb89c704c70cdb269603bc"
CORE_LICENSES = "License.txt bupboop/License.txt MIT-NOTICES"
LIC_FILES_CHKSUM:append = " file://License.txt;md5=ec2ee434a4ad8ef5c1eae190fff988a9 file://bupboop/License.txt;md5=5d2d02ad535e9b4d7e23e60a8ea6de8b file://MIT-NOTICES;md5=0739feeedf0fa23cbdd3b6935093065a"
require rotate-rebuilt.inc
