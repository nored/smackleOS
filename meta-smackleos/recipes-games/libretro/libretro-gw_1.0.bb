# smackleOS mk/fetch-vendor.sh and THIRD-PARTY-LICENSES.md
CORE_ID = "gw"
LICENSE = "Zlib & MIT & bzip2-1.0.6"
LIC_FILES_CHKSUM = "file://${WORKDIR}/gw.notice;md5=708193e698c915bd0c3904ed7c056bf4"
CORE_REFERENCE_SHA256 = "56bc41f0e49565ed84d35e7a92949bffa075b4ab6be0f0dc84118ab4fd16b815"
CORE_REPO = "libretro/gw-libretro"
SRCREV = "dddc9d553f7503f17c3dfd1906bc94c07eff8515"
SRC_URI[sha256sum] = "86e41fbc9afb5e22bd8c37faf781547415b2fa7a4a70b8374dc4968565e06e94"
CORE_LICENSES = "LICENSE gwlua/LICENSE gwrom/LICENSE retroluxury/LICENSE bzip2/LICENSE MIT-NOTICES"
LIC_FILES_CHKSUM:append = " file://LICENSE;md5=04e3156d1bba43f54e5930e75a5271aa file://gwlua/LICENSE;md5=0e43e77832263e3517ea09c860eeac2d file://gwrom/LICENSE;md5=0e43e77832263e3517ea09c860eeac2d file://retroluxury/LICENSE;md5=04e3156d1bba43f54e5930e75a5271aa file://bzip2/LICENSE;md5=ddeb76cd34e791893c0f539fdab879bb file://MIT-NOTICES;md5=90d9d2a8f6b5c7629d5eb08b3e364ba0"
CORE_MAKEFILE = "Makefile.libretro"
require rotate-rebuilt.inc
SRC_URI += "file://rotate-gw-cross.patch"

# Keep the version visible to Lua identical to the release template.
rotate_stamp_revision() {
    sed -e 's/VERSION/1.6.3/g' -e 's/HASH/${SRCREV}/g' \
        "${S}/etc/version.c.templ" > "${S}/src/version.c"
    grep -Fxq 'const char* gw_githash = "${SRCREV}";' "${S}/src/version.c" ||
        bbfatal "Missing Game & Watch revision"
}
