# smackleOS mk/fetch-vendor.sh and THIRD-PARTY-LICENSES.md
CORE_ID = "bluemsx"
LICENSE = "GPL-2.0-only & BSD-2-Clause & MIT & Zlib & LicenseRef-blueMSX-V9938 & LicenseRef-blueMSX-databases"
NO_GENERIC_LICENSE[LicenseRef-blueMSX-V9938] = "V9938-NOTICE"
NO_GENERIC_LICENSE[LicenseRef-blueMSX-databases] = "MSX-DATABASE-NOTICES"
LIC_FILES_CHKSUM = "file://${WORKDIR}/bluemsx.notice;md5=122f72369be121f6d1c46fd6fb97f6b6"
CORE_REFERENCE_SHA256 = "cb6a7d33d93a23e4089f5cf3d44406b6e45dadc2d0ba429fa7157012d2ac301b"
CORE_REPO = "libretro/blueMSX-libretro"
SRCREV = "e3086eb5d36d77fa11704cf53dc176686e70127d"
SRC_URI[sha256sum] = "55d7f4feed17592d2c726469b00ec239cb4b8f2093a29b912931f25035838b9b"
CORE_LICENSES = "license.txt MIT-NOTICES V9938-NOTICE CBIOS-NOTICE MSX-DATABASE-NOTICES"
LIC_FILES_CHKSUM:append = " file://license.txt;md5=7e47935857eb320b159bf6ec4114c655 file://MIT-NOTICES;md5=309a225e72f33f10df77d8728776f51d file://V9938-NOTICE;md5=296069ffaf7206df9eca5da43416dd11 file://CBIOS-NOTICE;md5=86065454ad150f78acb1ea3d2b4659c0 file://MSX-DATABASE-NOTICES;md5=3c17761df240a671f2c3e1e9220687d1"
CORE_MAKEFILE = "Makefile.libretro"
require rotate-rebuilt.inc
SRC_URI += "file://rotate-bluemsx-cross.patch file://rotate-bluemsx-data.sha256"
FILES:${PN} += "/mnt/SDCARD/Bios/Machines /mnt/SDCARD/Bios/Databases ${datadir}/rotate/bluemsx.sha256"

do_install:append() {
    grep -Fq '[libz.so.1]' "${T}/needed" || bbfatal "blueMSX requires target zlib"
    install -Dm0644 "${WORKDIR}/rotate-bluemsx-data.sha256" "${D}${datadir}/rotate/bluemsx.sha256"
    # Only the named MSX profiles, cartridge C-BIOS and database files.
    # Shared Roms is for owner-supplied firmware and starts empty.
    (
        cd "${S}/system/bluemsx"
        sha256sum -c "${WORKDIR}/rotate-bluemsx-data.sha256"
        install -d "${D}/mnt/SDCARD/Bios/Machines/Shared Roms"
        while read -r digest file; do
            install -Dm0644 "$file" "${D}/mnt/SDCARD/Bios/$file"
        done < "${WORKDIR}/rotate-bluemsx-data.sha256"
    )
}
