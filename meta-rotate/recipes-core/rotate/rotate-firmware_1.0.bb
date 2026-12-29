SUMMARY = "Pinned RG Rotate DSP, radio and CM4 power firmware"
LICENSE = "CLOSED"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
FILESEXTRAPATHS:prepend := "/work/sources:"
SRC_URI = "file://rotate-94d2d273c20aeabec2b4c6b160e33e0c2d26dd41.tar"
SRC_URI += "file://pm_sys-1.44.bin"
RDEPENDS:${PN} += "rotate-pm-bootcode"
S = "${WORKDIR}/rotate/src/initramfs/overlay/lib/firmware"
# Exact board payloads cross-checked against the V1.44 recovery PAC.
# The WCN request_firmware path transfers the file size without zero padding.
# The BSP probes early. Keep WCN firmware unavailable until switch_root.
PACKAGES =+ "${PN}-radio"
FILES:${PN}-radio = "${nonarch_base_libdir}/firmware/wcnmodem.bin ${nonarch_base_libdir}/firmware/gnssmodem.bin ${nonarch_base_libdir}/firmware/sprd/*.ini"
do_install() {
    install -d ${D}${nonarch_base_libdir}/firmware/sprd
    install -m 0644 agdsp.bin gnssmodem.bin wcnmodem.bin ${D}${nonarch_base_libdir}/firmware/
    install -m 0644 sprd/*.ini ${D}${nonarch_base_libdir}/firmware/sprd/
    install -m 0644 ${WORKDIR}/pm_sys-1.44.bin ${D}${nonarch_base_libdir}/firmware/sprd/pm_sys.bin
}
FILES:${PN} = "${nonarch_base_libdir}/firmware"

# This is a separate ALSA profile, not the AGDSP executable in the overlay.
SRC_URI += "${@'file://dsp_vbc' if d.getVar('ROTATE_DSP_VBC_SHA256') else ''}"
python do_verify_vbc() {
    import hashlib, os, struct
    expected = d.getVar('ROTATE_DSP_VBC_SHA256')
    if expected == '':
        return
    if not expected:
        bb.fatal('Missing Rotate VBC policy')
    with open(os.path.join(d.getVar('WORKDIR'), 'dsp_vbc'), 'rb') as f:
        data = f.read()
    if hashlib.sha256(data).hexdigest() != expected or len(data) < 24:
        bb.fatal('Incorrect Rotate dsp_vbc profile')
    magic, count, size = struct.unpack_from('<16sII', data)
    if (magic.rstrip(b'\0') != b'audio_profile' or count <= (961216512 >> 24)
            or not 0 < size <= 0x1400 or count * size != len(data) - 24
            or count * size > 0x7fffffff):
        bb.fatal('Invalid VBC table for the Rotate speaker mode')
}
addtask verify_vbc after do_unpack before do_install
do_install:append() {
    if [ -n "${ROTATE_DSP_VBC_SHA256}" ]; then
        install -m 0644 ${WORKDIR}/dsp_vbc ${D}${nonarch_base_libdir}/firmware/
    fi
}
