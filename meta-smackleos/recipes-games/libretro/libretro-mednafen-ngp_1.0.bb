# smackleOS mk/fetch-vendor.sh
CORE_ID = "mednafen_ngp"
LICENSE = "GPL-2.0-only & MIT"
LIC_FILES_CHKSUM = "file://${WORKDIR}/mednafen_ngp.notice;md5=ad52f8f4054181999c04bcadb1df8864"
CORE_REFERENCE_SHA256 = "b8fb0ae8ce8ae7677c6898d7e5adb484de6d1ebe014ea34e6183db552420327b"
CORE_REPO = "libretro/beetle-ngp-libretro"
SRCREV = "a50d5ac288a81f2104ddf43195a4efdd15c72227"
SRC_URI[sha256sum] = "ffeabf2a357548f3a55423d542c31bb1e08571d81d7104f8213df3bfa2eb9c9f"
CORE_LICENSES = "COPYING MIT-NOTICES"
LIC_FILES_CHKSUM:append = " file://COPYING;md5=6e233eda45c807aa29aeaa6d94bc48a2 file://MIT-NOTICES;md5=16661965332bcc33a964c89bf8e8bdcc"
require rotate-rebuilt.inc
