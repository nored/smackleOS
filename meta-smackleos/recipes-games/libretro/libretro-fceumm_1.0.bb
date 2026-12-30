# smackleOS mk/fetch-vendor.sh
CORE_ID = "fceumm"
LICENSE = "GPL-2.0-or-later & LGPL-2.1-or-later & MIT"
LIC_FILES_CHKSUM = "file://${WORKDIR}/fceumm.notice;md5=7af74ac18a0c56cf913accdf499c725f"
CORE_REFERENCE_SHA256 = "94203b0be9c3a28acb32f2086415a01f20ab0e3b035a8fce5f079e64048d7123"
CORE_REPO = "libretro/libretro-fceumm"
SRCREV = "236ccdfc911e84c60fea6b9d0699c2d440a8de14"
SRC_URI[sha256sum] = "dd002cde9b5271979e0394bb9e696bd37e149ced473ff1e3629cc7fed502381f"
CORE_LICENSES = "Copying src/ntsc/license.txt MIT-NOTICES"
LIC_FILES_CHKSUM:append = " file://Copying;md5=6e233eda45c807aa29aeaa6d94bc48a2 file://src/ntsc/license.txt;md5=7266a93b753b03bc5f00522e65722b79 file://MIT-NOTICES;md5=2cff53df756d8f00ab35bf55be4e35a0"
CORE_MAKEFILE = "Makefile.libretro"
require rotate-rebuilt.inc
