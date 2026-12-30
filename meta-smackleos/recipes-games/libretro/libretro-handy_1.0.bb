# smackleOS mk/fetch-vendor.sh
CORE_ID = "handy"
LICENSE = "Zlib & MIT"
LIC_FILES_CHKSUM = "file://${WORKDIR}/handy.notice;md5=9a7508f790903a6df32ae9b61357dc3b"
CORE_REFERENCE_SHA256 = "3efb38b73e44b561d89f4877e9ac86a1fe99bcb23a1ad0843204d2dd254d892e"
CORE_REPO = "libretro/libretro-handy"
SRCREV = "bc55d462f0b2d6b073ea93dc552ebd73cec60fd1"
SRC_URI[sha256sum] = "65ad333df22aab7f3c8156c21ffd0b8da1ef09c7a7f1775df964b89986aa7324"
CORE_LICENSES = "lynx/license.txt MIT-NOTICES"
LIC_FILES_CHKSUM:append = " file://lynx/license.txt;md5=79e740318fa817fd77c119393656df93 file://MIT-NOTICES;md5=4af629fc4317705e423797305e7e8b71"
require rotate-rebuilt.inc
