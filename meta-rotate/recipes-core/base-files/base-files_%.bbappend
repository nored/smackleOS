# Keep the virtual filesystems from Poky. Match the removable SD root and
# error policy from the board's build_sdcard_debian.sh across SysV remounts.
do_install:append:rg-rotate() {
    table=${D}${sysconfdir}/fstab
    sed -i 's|^/dev/root[[:space:]].*|/dev/mmcblk0p3 / ext4 defaults,noatime,errors=remount-ro 0 1|' "$table"
    grep -Fx '/dev/mmcblk0p3 / ext4 defaults,noatime,errors=remount-ro 0 1' "$table"
}
