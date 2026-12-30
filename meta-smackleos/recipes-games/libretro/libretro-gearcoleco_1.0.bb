# smackleOS mk/build-small-cores.sh
CORE_ID = "gearcoleco"
LICENSE = "GPL-3.0-only"
LIC_FILES_CHKSUM = "file://${WORKDIR}/gearcoleco.notice;md5=f0d1e7918082d4493515fed27b4e2a8d"
CORE_REPO = "drhelius/Gearcoleco"
SRCREV = "063fa52151581b356f466905c74a79f9df8d19d7"
SRC_URI[sha256sum] = "00c6e98f504141961aec63bb26c3e8f21533b65f5c91eb489e8565d5856a8baa"
CORE_SUBDIR = "platforms/libretro"
CORE_MAKE = "platform=unix GIT_VERSION=063fa52"
CORE_LICENSES = "LICENSE"
LIC_FILES_CHKSUM:append = " file://LICENSE;md5=1ebbd3e34237af26da5dc08a4e440464"
require rotate-small.inc
