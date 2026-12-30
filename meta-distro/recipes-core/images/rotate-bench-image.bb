require rotate-image.bb
SUMMARY = "RG Rotate SD bench system, controlled over USB or SSH"
# Never a release. The board stack is the release one. Applications arrive
# later as packages over the cable, so none of them can block this image.
ROTATE_ENROLL_PACKAGE = ""
ROTATE_DEVELOPER_DEFAULT = "1"
IMAGE_INSTALL = "packagegroup-core-boot rotate-firmware rotate-firmware-radio rotate-runtime-watchdogs \
    rotate-power rotate-display rotate-access rotate-bench packagegroup-rotate-diagnostics \
    kernel-modules kmod mesa-megadriver libegl-mesa libglvnd hostapd \
    strace gdb fio memtester stress-ng iperf3 tcpdump i2c-tools dtc e2fsprogs-resize2fs util-linux-sfdisk"
IMAGE_INSTALL:remove = "diatom-save-check diatom-rumble-check diatom-pad-check smackleos-eq-check smackleos-input-check"
PACKAGE_EXCLUDE:remove = "gdb fio memtester stress-ng tcpdump iperf3 strace"
IMAGE_FEATURES = "package-management"
IMAGE_ROOTFS_EXTRA_SPACE = "2097152"
ROOTFS_POSTPROCESS_COMMAND:remove = "rotate_seed"
deltask do_rotate_smoke
ROTATE_IMAGE_DEPS = ""
ROTATE_IMAGE_FINISH = "rotate_disk;rotate_bench_name;"
ROTATE_DTB_FINISH = "rotate_emmc_off $tmp/ums512-rg-rotate.dtb"

# Android stays on the eMMC. Remove the controller from Linux entirely.
rotate_emmc_off() {
    fdtput -t s "$1" /soc/apb@70000000/mmc@1400000 status disabled
    test "$(fdtget -t s "$1" /soc/apb@70000000/mmc@1400000 status)" = disabled || bbfatal "eMMC still enabled"
    test "$(fdtget -t s "$1" /soc/apb@70000000/mmc@1100000 status)" = okay || bbfatal "SD controller unavailable"
}
rotate_bench_name() {
    mv "${IMGDEPLOYDIR}/rotate-sd.img" "${IMGDEPLOYDIR}/rotate-bench-sd.img"
    mv "${IMGDEPLOYDIR}/rotate-boot.fat" "${IMGDEPLOYDIR}/rotate-bench-boot.fat"
    mv "${IMGDEPLOYDIR}/rotate-uboot.img" "${IMGDEPLOYDIR}/rotate-bench-uboot.img"
}

# Sleep is started by a test, never by an idle bench.
rotate_bench_services() {
    rm -f ${IMAGE_ROOTFS}${sysconfdir}/rc[2345].d/S*rotate-power
    if ls ${IMAGE_ROOTFS}${sysconfdir}/ssh/ssh_host_*_key ${IMAGE_ROOTFS}${sysconfdir}/ssh/rotate_authorized_keys >/dev/null 2>&1; then
        bbfatal "Private or enrolled key in the bench image"
    fi
}
ROOTFS_POSTPROCESS_COMMAND:append = " rotate_bench_services;"
