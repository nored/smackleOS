require rotate-initramfs.bb
SUMMARY = "Early UMS512 firmware, watchdogs and eMMC handoff"
PACKAGE_INSTALL:remove = "rotate-init"
PACKAGE_INSTALL:append = " rotate-init-internal"
ROTATE_ROOT_UUID = "${ROTATE_INTERNAL_ROOT_UUID}"
# Updates change the SD card only.
ROTATE_SYSTEM_SWITCH = "0"

python rotate_check_internal_initramfs() {
    import os
    root = d.getVar("IMAGE_ROOTFS")
    path = oe.path.realpath(os.path.join(root, "bin/umount"), root)
    if not os.path.isfile(path) or not os.stat(path).st_mode & 0o111:
        bb.fatal("Internal root inspection requires umount")
    with open(os.path.join(root, "init")) as init:
        body = init.read()
    if "mmcblk0" in body or "PARTNAME=userdata" not in body or "ro,noload" not in body:
        bb.fatal("Incorrect eMMC initramfs policy")
}
ROOTFS_POSTPROCESS_COMMAND:append = " rotate_check_internal_initramfs;"
