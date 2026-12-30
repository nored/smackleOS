SUMMARY = "ICU 78 runtime for smackleOS .NET ports"
HOMEPAGE = "https://icu.unicode.org/"
LICENSE = "Unicode-3.0"
LIC_FILES_CHKSUM = "file://../LICENSE;md5=e531a388be7c1df9a0fb7b4010c9c1d7"
NO_GENERIC_LICENSE[Unicode-3.0] = "../LICENSE"
SRC_URI = "https://github.com/unicode-org/icu/releases/download/release-${PV}/icu4c-${PV}-sources.tgz"
SRC_URI[sha256sum] = "3a2e7a47604ba702f345878308e6fefeca612ee895cf4a5f222e7955fabfe0c0"
S = "${WORKDIR}/icu/source"
SPDX_S = "${WORKDIR}/icu"
COMPATIBLE_MACHINE:class-target = "^rg-rotate$"
BBCLASSEXTEND = "native"

# Keep the cross tools and data generation at exactly the runtime revision.
# The separate native directory follows Poky's recipes-support/icu layout.
inherit autotools pkgconfig
DEPENDS:append:class-target = " rotate-ports-icu-native"
ICU_CROSS_DIR = "${datadir}/${BPN}/${PV}"
PREPROCESS_RELOCATE_DIRS:class-native = "${ICU_CROSS_DIR}"
ASNEEDED = ""
EXTRA_OECONF = "--disable-samples --disable-tests --disable-icu-config --with-data-packaging=library"
EXTRA_OECONF:append:class-target = " --with-cross-build=${STAGING_DATADIR_NATIVE}/${BPN}/${PV}"

# Use the release configure script, including its platform checks.
do_configure() {
    oe_runconf
}
do_install:class-native() {
    dst=${D}${ICU_CROSS_DIR}
    install -d "$dst/config"
    install -m0644 ${B}/config/icucross.mk ${B}/config/icucross.inc "$dst/config/"
    cp -a ${B}/lib ${B}/bin ${B}/tools "$dst/"
}

# Only the versioned shared objects go to the target. Leave the existing
# ICU development links, headers, utilities and other consumers untouched.
do_install:class-target() {
    install -d ${D}${libdir}
    for lib in icudata icuuc icui18n; do
        so="lib$lib.so.78"
        ${READELF} -h "${B}/lib/$so" | grep -q 'Machine:.*AArch64' || bbfatal "Wrong architecture for $so"
        ${READELF} -d "${B}/lib/$so" | grep -F "Library soname: [$so]" || bbfatal "Invalid $so"
        install -m0755 "${B}/lib/$so" "${D}${libdir}/$so"
    done
    ${NM} -D --defined-only ${D}${libdir}/libicuuc.so.78 | grep -qw u_getVersion_78 || bbfatal "Missing ICU 78 API"
    ${NM} -D --defined-only ${D}${libdir}/libicui18n.so.78 | grep -qw ucol_open_78 || bbfatal "Missing ICU 78 collation"
    install -Dm0644 ${S}/../LICENSE ${D}${datadir}/licenses/${PN}/LICENSE
}
FILES:${PN} += "${datadir}/licenses/${PN}"

# Keep our own package names. The library naming class would call these libjpeg,
# libicu or similar and collide with the regular packages.
AUTO_LIBNAME_PKGS = ""
