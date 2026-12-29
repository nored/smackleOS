require rotate-image.bb
SUMMARY = "RG Rotate installed Linux root filesystem, without SD disk assembly"
ROTATE_ROOT_UUID = "${ROTATE_INTERNAL_ROOT_UUID}"
ROTATE_ENROLL_PACKAGE = ""
IMAGE_ROOTFS_ALIGNMENT = "1024"
ROTATE_IMAGE_FINISH = "rotate_internal_staging;"

rotate_internal_staging() {
    deploy=${DEPLOY_DIR_IMAGE}
    base="$deploy/ums512-rg-rotate.dtb"
    overlay="${T}/rotate-internal.dtbo"
    merged="${T}/rotate-internal-merged.dtb"
    dtc -I dts -O dtb -o "$overlay" "${ROTATE_INTERNAL_OVERLAY}"
    if fdtget "$base" /chosen anbernic,rotate-internal >/dev/null 2>&1; then
        bbfatal "Unexpected internal marker on the shared board DTB"
    fi
    fdtoverlay -i "$base" -o "$merged" "$overlay"
    test "$(fdtget -t s "$merged" /chosen anbernic,rotate-internal)" = linux-v4 || bbfatal "Internal overlay mismatch"
    ${PYTHON} -B "${ROTATE_MEMORY_CHECK}" --dtb "$base" || bbfatal "Internal firmware memory mismatch"
    ${PYTHON} -B "${ROTATE_MEMORY_CHECK}" --dtb "$merged" || bbfatal "Overlay firmware memory mismatch"
    ${PYTHON} -B "${ROTATE_INTERNAL_TOOL}" "$deploy/Image" "$deploy/ums512-rg-rotate.dtb" \
        "$deploy/rotate-internal-initramfs-${MACHINE}.cpio.gz" \
        "${IMGDEPLOYDIR}/${IMAGE_NAME}.ext4" "${ROTATE_ROOT_UUID}" "${IMGDEPLOYDIR}" "$overlay" "$deploy/rotate-cboot-entry.bin"
}
ROTATE_IMAGE_DEPS = "rotate-internal-initramfs:do_image_complete"
ROTATE_FSTAB_ROOT = "UUID=${ROTATE_ROOT_UUID}"

python rotate_set_internal_root() {
    from pathlib import Path
    root = Path(d.getVar("IMAGE_ROOTFS"))
    table = root / "etc/fstab"
    src = table.read_text()
    if src.count("/dev/mmcblk0p3 / ext4 ") != 1:
        bb.fatal("Unexpected base root mount")
    table.write_text(src.replace("/dev/mmcblk0p3 / ext4 ", d.getVar("ROTATE_FSTAB_ROOT") + " / ext4 "))
    with (root / "etc/rotate-internal").open("x") as marker:
        marker.write(d.getVar("ROTATE_ROOT_UUID") + "\n")
}
ROOTFS_POSTPROCESS_COMMAND:append = " rotate_set_internal_root;"
