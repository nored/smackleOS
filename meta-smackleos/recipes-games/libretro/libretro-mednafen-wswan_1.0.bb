# smackleOS mk/fetch-vendor.sh
CORE_ID = "mednafen_wswan"
LICENSE = "GPL-2.0-only & MIT & LicenseRef-v30mz"
NO_GENERIC_LICENSE[LicenseRef-v30mz] = "V30MZ-NOTICE"
LIC_FILES_CHKSUM = "file://${WORKDIR}/mednafen_wswan.notice;md5=21893ab6ff732f61abaf54424666428c"
CORE_REFERENCE_SHA256 = "700b6eb5678a3283db9818cf22c68783d0d7f1607142b1d069c366eab81dfbaa"
CORE_REPO = "libretro/beetle-wswan-libretro"
SRCREV = "4b01295838ea89e3f1355bbe4cb5cf98aa6108cd"
SRC_URI[sha256sum] = "bce15c0e2505e15b7b55fa1d51b4a12219d07a67be62bbca5c26678d0d89c659"
CORE_LICENSES = "COPYING MIT-NOTICES V30MZ-NOTICE"
LIC_FILES_CHKSUM:append = " file://COPYING;md5=6e233eda45c807aa29aeaa6d94bc48a2 file://MIT-NOTICES;md5=5acf6b74aa1bf43ba3c65a00ee704c2e file://V30MZ-NOTICE;md5=f096aa3d35cb099b066492a44046d8c8"
require rotate-rebuilt.inc
