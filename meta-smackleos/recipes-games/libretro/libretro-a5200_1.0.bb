# smackleOS mk/fetch-vendor.sh
CORE_ID = "a5200"
LICENSE = "GPL-2.0-only & MIT"
LIC_FILES_CHKSUM = "file://${WORKDIR}/a5200.notice;md5=582e08ce66bb6b116499ebf7dc56d9cc"
CORE_REFERENCE_SHA256 = "7998a4b8c9592efd29502da9f9739e4cbcc58e3ffd6ca2495ca46fe78f630c11"
CORE_REPO = "libretro/a5200"
SRCREV = "40c6f2f1ad4a3145b328d5baaf010fae6c7e752b"
SRC_URI[sha256sum] = "1b1c382028a188f58f3e1cb7e0f62c926c754824659612703647ce81b9fd4d9e"
CORE_LICENSES = "License.txt MIT-NOTICES"
LIC_FILES_CHKSUM:append = " file://License.txt;md5=3fda58c5e738c73adc5ed7bf1f97b383 file://MIT-NOTICES;md5=3d0df61b470f9c18e755a73e495bddd4"
require rotate-rebuilt.inc
SRC_URI += "file://rotate-a5200-ldflags.patch"
