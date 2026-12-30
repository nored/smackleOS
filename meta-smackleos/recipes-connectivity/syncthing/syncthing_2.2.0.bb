SUMMARY = "Peer-to-peer file synchronization, the engine of smackleOS Sync"
HOMEPAGE = "https://syncthing.net"
# The binary contains the Go runtime and the vendored modules. Their license
# files are installed next to Syncthing's own.
LICENSE = "MPL-2.0 & BSD-3-Clause & BSD-2-Clause & MIT & Apache-2.0"
LIC_FILES_CHKSUM = "file://LICENSE;md5=f75d2927d3c1ed2414ef72048f5ad640"
COMPATIBLE_HOST = "aarch64.*-linux"

# go.mod requires Go 1.26.2. Poky 5.0 has 1.22.12, which can neither build
# this release nor bootstrap a newer compiler. Use the Go project's own
# toolchain for this recipe only. It cross-compiles its standard library, and
# the OE compiler handles SQLite and the final link.
GO_RELEASE = "1.26.12"
GO_HOST = "${@{'aarch64': 'arm64', 'x86_64': 'amd64'}[d.getVar('BUILD_ARCH')]}"
SRC_URI = "https://github.com/syncthing/syncthing/releases/download/v${PV}/syncthing-source-v${PV}.tar.gz;name=source \
           https://dl.google.com/go/go${GO_RELEASE}.linux-${GO_HOST}.tar.gz;name=${GO_HOST};subdir=toolchain"
SRC_URI[source.sha256sum] = "52c5d17cb293e491485f284f4148cb9d0379c68c087179d350ee7bbb993b5540"
SRC_URI[amd64.sha256sum] = "625e6b3f7170876645a980a9c5813c1bba8b3182ba2d06f002b8dcbb599b9f1f"
SRC_URI[arm64.sha256sum] = "f9d17b1a3568a74cf5ff519f43de64dd6b90460fb0fc875324b3df8aba991428"
S = "${WORKDIR}/syncthing"
B = "${WORKDIR}/build"

GO_TAGS = "noupgrade,sqlite_omit_load_extension,sqlite_dbstat,netgo,osusergo"
# The release date used by the pinned ZyperOS package. It keeps the binary
# independent of the build time.
GO_STAMP = "1796725053"

do_compile[cleandirs] = "${B}"
do_compile() {
    export GOROOT="${WORKDIR}/toolchain/go" GOTOOLCHAIN=local GOENV=off
    export GOPATH="${B}/path" GOCACHE="${B}/cache" GOPROXY=off GOSUMDB=off GOFLAGS=-mod=vendor GOTELEMETRY=off
    export GOOS=linux GOARCH=arm64 CGO_ENABLED=1
    export CC="${CC}" CGO_CFLAGS="${CFLAGS}" CGO_LDFLAGS="${LDFLAGS}"
    test "$("$GOROOT/bin/go" env GOVERSION)" = "go${GO_RELEASE}" || bbfatal "Wrong Go toolchain"
    pkg=github.com/syncthing/syncthing/lib/build
    cd ${S}
    "$GOROOT/bin/go" build -p ${@oe.utils.parallel_make(d) or 1} -trimpath -tags "${GO_TAGS}" \
        -ldflags "-w -buildid= -linkmode=external -X $pkg.Version=v${PV} -X $pkg.Stamp=${GO_STAMP} -X $pkg.User=smackleos -X $pkg.Host=rotate -X $pkg.Tags=${GO_TAGS}" \
        -o ${B}/syncthing ./cmd/syncthing
}

do_install() {
    ${READELF} -h ${B}/syncthing | grep -q 'Machine:.*AArch64' || bbfatal "Wrong Syncthing architecture"
    install -Dm0755 ${B}/syncthing ${D}${bindir}/syncthing
    lic=${D}${datadir}/licenses/syncthing
    install -Dm0644 ${S}/LICENSE $lic/LICENSE
    install -Dm0644 ${WORKDIR}/toolchain/go/LICENSE $lic/go/LICENSE
    cd ${S}/vendor
    find . -type f \( -name 'LICENSE*' -o -name 'COPYING*' -o -name 'NOTICE*' \) | while read -r file; do
        install -Dm0644 "$file" "$lic/vendor/$file"
    done
}
FILES:${PN} += "${datadir}/licenses/syncthing"
RDEPENDS:${PN} = "ca-certificates"
