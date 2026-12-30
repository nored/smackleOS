SUMMARY = "JPEG 8 ABI for PortMaster Westonpack on RG Rotate"
LICENSE = "IJG & BSD-3-Clause & Zlib"
LIC_FILES_CHKSUM = "file://LICENSE.md;md5=2a8e0d8226a102f07ab63ed7fd6ce155"
COMPATIBLE_MACHINE = "^rg-rotate$"
# Keep our own package names. The library naming class would call these libjpeg,
# libicu or similar and collide with the regular packages.
AUTO_LIBNAME_PKGS = ""
# Same source as OE-Core libjpeg-turbo. Only ship the additional ABI.
SRC_URI = "${SOURCEFORGE_MIRROR}/libjpeg-turbo/libjpeg-turbo-${PV}.tar.gz"
SRC_URI[sha256sum] = "22429507714ae147b3acacd299e82099fce5d9f456882fc28e252e4579ba2a75"
S = "${WORKDIR}/libjpeg-turbo-${PV}"
inherit cmake
EXTRA_OECMAKE = "-DWITH_JPEG8=ON -DENABLE_SHARED=ON -DENABLE_STATIC=OFF -DWITH_TURBOJPEG=OFF"
do_install() {
    install -d ${D}${libdir}
    cp -P ${B}/libjpeg.so.8* ${D}${libdir}/
    ${READELF} -d ${D}${libdir}/libjpeg.so.8 | grep -F 'Library soname: [libjpeg.so.8]' || bbfatal "Expected JPEG 8 ABI"
}
