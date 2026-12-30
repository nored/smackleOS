SUMMARY = "smackleOS Private Network over NordVPN Meshnet"
HOMEPAGE = "https://github.com/NordSecurity/libtelio"
LICENSE = "GPL-3.0-only & MIT & Apache-2.0 & MPL-2.0 & BSD-3-Clause"
LIC_FILES_CHKSUM = "file://LICENSE;md5=1ebbd3e34237af26da5dc08a4e440464"
# The program, libtelio 6.2.6 and every crate of its lock file, vendored.
# libtelio names Rust 1.89. OE scarthgap has 1.75, so this recipe alone uses
# the Rust project's own compiler.
RUST = "rust-1.89.0-aarch64-unknown-linux-gnu"
FILESEXTRAPATHS:prepend := "/work/sources:"
SRC_URI = "file://zyper-meshnet-6.2.6-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar.xz \
           https://static.rust-lang.org/dist/${RUST}.tar.xz;name=rust \
           file://crate-notices.py"
SRC_URI[rust.sha256sum] = "ae6f35b027cb32339fa4ac94dab37a21194e9a5c680491d01e54aa61e9da4de7"
S = "${WORKDIR}/zyper-meshnet"
DEPENDS = "protobuf-native"
inherit smackle-rename
COMPATIBLE_HOST = "aarch64.*-linux"
python () {
    if d.getVar('BUILD_ARCH') != 'aarch64':
        raise bb.parse.SkipRecipe('the pinned Rust compiler is for an aarch64 build host')
}
RUST_TRIPLE = "aarch64-unknown-linux-gnu"
do_configure() {
    install -d ${WORKDIR}/cargo-home ${B}/meshnet/program/.cargo
    install -m0644 ${S}/vendor-config.toml ${B}/meshnet/program/.cargo/config.toml
    sed -i 's@^directory = .*@directory = "${S}/vendor"@' ${B}/meshnet/program/.cargo/config.toml
    # The compiler finds the standard library beside itself.
    rust=${WORKDIR}/${RUST}
    install -d $rust/rustc/lib/rustlib/${RUST_TRIPLE}/lib
    ln -sf $rust/rust-std-${RUST_TRIPLE}/lib/rustlib/${RUST_TRIPLE}/lib/* $rust/rustc/lib/rustlib/${RUST_TRIPLE}/lib/
    # Build scripts run here and the program on the handheld, both aarch64.
    printf '#!/bin/sh\nexec %s "$@"\n' '${CC} ${LDFLAGS}' > ${WORKDIR}/target-link
    printf '#!/bin/sh\nexec %s "$@"\n' '${CC} ${CFLAGS}' > ${WORKDIR}/target-cc
    chmod 0755 ${WORKDIR}/target-link ${WORKDIR}/target-cc
    printf '\n[host]\nlinker = "%s"\n[target.%s]\nlinker = "%s"\n' "${BUILD_PREFIX}gcc" \
        ${RUST_TRIPLE} ${WORKDIR}/target-link >> ${B}/meshnet/program/.cargo/config.toml
}
do_compile() {
    rust=${WORKDIR}/${RUST}
    # Cargo keeps the linkers of build scripts and program apart only with
    # these two unstable options.
    export RUSTC_BOOTSTRAP=1 CARGO_UNSTABLE_TARGET_APPLIES_TO_HOST=true CARGO_UNSTABLE_HOST_CONFIG=true
    export CARGO_TARGET_APPLIES_TO_HOST=false CARGO_HOME=${WORKDIR}/cargo-home
    export CC_aarch64_unknown_linux_gnu=${WORKDIR}/target-cc AR_aarch64_unknown_linux_gnu=${TARGET_PREFIX}ar
    export HOST_CC="${BUILD_CC}" TARGET_CC=${WORKDIR}/target-cc
    export PROTOC=${STAGING_BINDIR_NATIVE}/protoc BYPASS_LLT_SECRETS=1
    export RUSTFLAGS="--remap-path-prefix=${WORKDIR}=${TARGET_DBGSRC_DIR} -Ccodegen-units=1"
    export RUSTC=$rust/rustc/bin/rustc
    unset CFLAGS CXXFLAGS CPPFLAGS LDFLAGS CC CXX LD AR
    cd ${B}/meshnet/program
    $rust/cargo/bin/cargo build --frozen --release --target ${RUST_TRIPLE} ${@oe.utils.parallel_make_argument(d, '-j %d')}
}
do_install() {
    install -Dm0755 ${B}/meshnet/program/target/${RUST_TRIPLE}/release/smackle-meshnet ${D}${bindir}/smackle-meshnet
    # The program contains the crates and Rust's standard library.
    lic=${D}${datadir}/licenses/smackle-meshnet
    install -d $lic
    python3 -I ${WORKDIR}/crate-notices.py ${S}/vendor $lic/THIRD-PARTY.txt
    install -m0644 ${S}/LICENSE $lic/LICENSE
    install -m0644 ${WORKDIR}/${RUST}/rustc/share/doc/rust/COPYRIGHT-library.html $lic/rust-library.html
}
FILES:${PN} += "${datadir}/licenses/smackle-meshnet"
# The crate's own release profile leaves no symbols.
INSANE_SKIP:${PN} += "already-stripped"
