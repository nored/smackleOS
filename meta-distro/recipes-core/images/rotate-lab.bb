SUMMARY = "Separate ARM64 root for offline RG Rotate board diagnostics"
LICENSE = "MIT"
COMPATIBLE_MACHINE = "^rg-rotate$"
# A tool archive only. No kernel, disk assembly or service startup.
PACKAGE_INSTALL = "base-files base-passwd busybox packagegroup-rotate-lab ${ROOTFS_BOOTSTRAP_INSTALL}"
IMAGE_FEATURES = ""
IMAGE_LINGUAS = ""
IMAGE_FSTYPES = "tar.gz"
inherit core-image
IMAGE_VERSION_SUFFIX = "-${DISTRO_VERSION}"

python rotate_check_lab() {
    import os
    root = d.getVar("IMAGE_ROOTFS")
    for tool in ("gdb", "strace", "pip3", "fio", "stress-ng", "memtester", "tcpdump", "iperf3"):
        for directory in ("usr/bin", "usr/sbin", "bin", "sbin"):
            try:
                path = oe.path.realpath(os.path.join(root, directory, tool), root)
            except FileNotFoundError:
                continue
            if os.path.isfile(path) and os.stat(path).st_mode & 0o111:
                break
        else:
            bb.fatal("Missing offline diagnostic " + tool)
}
ROOTFS_POSTPROCESS_COMMAND:append = " rotate_check_lab;"
