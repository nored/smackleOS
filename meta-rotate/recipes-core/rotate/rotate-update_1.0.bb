SUMMARY = "Signed system updates from the games partition"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/COPYING.MIT;md5=3da9cfbcb788c80a0384361b4de20420"
SRC_URI = "file://rotate-update file://rotate-update.init file://update-keys"
S = "${WORKDIR}"
RDEPENDS:${PN} = "python3-core python3-compression python3-fcntl tar zstd openssl-bin rotate-games rotate-runtime util-linux-mount"
inherit allarch update-rc.d
INITSCRIPT_NAME = "rotate-update"
# After the games partition, before every service that reads settings.
INITSCRIPT_PARAMS = "start 39 S ."
do_install() {
    install -Dm0755 rotate-update ${D}${sbindir}/rotate-update
    install -Dm0755 rotate-update.init ${D}${sysconfdir}/init.d/rotate-update
    install -d ${D}/usr/lib/rotate ${D}${datadir}/rotate/update-keys
    echo "${ROTATE_RELEASE}" > ${D}/usr/lib/rotate/release
    ls update-keys/*.pem > /dev/null || bbfatal "No public key to check updates with"
    for key in update-keys/*.pem; do
        if grep -q PRIVATE "$key"; then bbfatal "$key is a private key"; fi
        install -m0644 "$key" ${D}${datadir}/rotate/update-keys/
    done
}
FILES:${PN} += "/usr/lib/rotate/release ${datadir}/rotate/update-keys"
