# smackleOS mk/fetch-vendor.sh
CORE_ID = "neocd"
LICENSE = "LGPL-3.0-only & MIT & LicenseRef-neocd-z80-noncommercial"
NO_GENERIC_LICENSE[LicenseRef-neocd-z80-noncommercial] = "Z80-NOTICE"
LIC_FILES_CHKSUM = "file://${WORKDIR}/neocd.notice;md5=bc5b3f7606e1f657f977e5263c2a46ac"
CORE_REFERENCE_SHA256 = "684caf31de3f1efe3c7fa583d0d5db61ce00097c6e8311fa34d3069a0ddd17fa"
CORE_REPO = "libretro/neocd_libretro"
SRCREV = "b1e04c738cb48a1dae0574b8877f6a116d270ca1"
SRC_URI[sha256sum] = "fac1ec580812ce7aa962498450e1b1cc8896a786eeb2f16cfe28807dc13d2418"
CORE_LICENSES = "LICENSE.md MIT-NOTICES Z80-NOTICE YM2610-NOTICE"
LIC_FILES_CHKSUM:append = " file://LICENSE.md;md5=f839e273ca0906304c90b406662bf17a file://MIT-NOTICES;md5=e21c24b482862338358e00cb73152a57 file://Z80-NOTICE;md5=c0e8d692fe23687fe0d033485671e77b file://YM2610-NOTICE;md5=f6b74000d07be16f5995089ead459acb"
CORE_OPTIONS = "USE_LTO=1 VIDEO_STATS=0"
require rotate-rebuilt.inc
