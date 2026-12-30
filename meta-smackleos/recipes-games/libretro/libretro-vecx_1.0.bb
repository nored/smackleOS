# smackleOS mk/build-small-cores.sh
CORE_ID = "vecx"
LICENSE = "GPL-3.0-only"
LIC_FILES_CHKSUM = "file://${WORKDIR}/vecx.notice;md5=a91f7a4ab0e5937c28afce9fc9c69279"
CORE_REPO = "libretro/libretro-vecx"
SRCREV = "dccff5402a16d1ea7c112095a8e42632bf149506"
SRC_URI[sha256sum] = "684808db7e9d3a81647e25e8a7e34df3e0f62ed317df578143055c6536d23a32"
CORE_SUBDIR = "."
CORE_MAKE = "platform=unix HAS_GPU=0 GIT_VERSION=dccff54 -f Makefile.libretro"
CORE_LICENSES = "LICENSE.md"
LIC_FILES_CHKSUM:append = " file://LICENSE.md;md5=86be7c1121127c4ab250ab6043117e46"
require rotate-small.inc
