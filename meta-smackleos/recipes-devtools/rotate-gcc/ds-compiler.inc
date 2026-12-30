# SPDX-License-Identifier: MIT
# Keep the pinned Poky compiler policy and paths. The two 13.3 backports
# are from OE-Core 6c3344ba51a42252e347db2f6013c49d35413ea0.
require recipes-devtools/gcc/gcc-13.5.inc
PV = "13.3.0"
BINV = "13.3.0"
BASEURI = "https://gcc.gnu.org/pub/gcc/releases/gcc-${PV}/gcc-${PV}.tar.xz"
SRC_URI[sha256sum] = "0845e9621c9543a13f484e94584a49ffc0129970e9914624235fc1d061a0c083"
FILESEXTRAPATHS:prepend := "${THISDIR}/gcc:${COREBASE}/meta/recipes-devtools/gcc/gcc:"
SRC_URI += "file://0028-gcc-Fix-c-tweak-for-Wrange-loop-construct.patch \
            file://gcc.git-ab884fffe3fc82a710bea66ad651720d71c938b8.patch"
