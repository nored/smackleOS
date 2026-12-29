SUMMARY = "Early UMS512 firmware, watchdogs and SD handoff"
LICENSE = "MIT"
PACKAGE_INSTALL = "rotate-init rotate-firmware wireless-regdb-static busybox base-passwd ${ROOTFS_BOOTSTRAP_INSTALL}"
ROTATE_EARLY_FIRMWARE = "1"
PACKAGE_EXCLUDE:append = " rotate-firmware-radio"
IMAGE_FEATURES = ""
IMAGE_LINGUAS = ""
IMAGE_FSTYPES = "cpio.gz"
IMAGE_NAME_SUFFIX = ""
IMAGE_ROOTFS_EXTRA_SPACE = "0"
inherit core-image rotate-firmware-check
IMAGE_VERSION_SUFFIX = "-${DISTRO_VERSION}"

# Check the actual early userspace before generating the cpio archive.
python rotate_check_initramfs() {
    import os
    root = d.getVar("IMAGE_ROOTFS")
    if os.path.isdir(os.path.join(root, "lib/modules")) and os.listdir(os.path.join(root, "lib/modules")):
        bb.fatal("Early boot must work without loadable modules in the initramfs")
    for path in ("init", "bin/busybox", "bin/mount", "bin/cp", "bin/mkdir", "bin/mv", "bin/rm", "bin/stat", "bin/chmod", "bin/chown", "bin/sync", "bin/umount", "sbin/reboot", "usr/bin/find", "usr/bin/cmp", "bin/sleep", "bin/usleep",
                 "sbin/switch_root", "sbin/blkid", "usr/sbin/chroot", "usr/sbin/rotate-keeper", "usr/sbin/rotate-splash"):
        target = oe.path.realpath(os.path.join(root, path), root)
        if not os.path.isfile(target) or not os.stat(target).st_mode & 0o111:
            bb.fatal("Missing initramfs executable " + path)
        if path == "sbin/blkid" and "util-linux" not in os.path.basename(target):
            bb.fatal("Root UUID check requires util-linux blkid with -p")
    with open(os.path.join(root, "init")) as init:
        body = init.read()
        if "/newroot/dev/.rotate-root" not in body or "selected_uuid=" not in body:
            bb.fatal("Missing early root selection record")
        if d.getVar("ROTATE_SYSTEM_SWITCH") != "0" and 'select_system /newroot "%s"' % d.getVar("ROTATE_RELEASE") not in body:
            bb.fatal("The initramfs does not know its release")
        if d.getVar("ROTATE_ROOT_UUID") not in body:
            bb.fatal("Expected root UUID missing from initramfs")
}
ROOTFS_POSTPROCESS_COMMAND:append = " rotate_check_initramfs;"
