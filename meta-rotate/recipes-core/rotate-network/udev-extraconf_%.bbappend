# Keep autonet.rules for Ethernet. Do not mount arbitrary eMMC partitions
# or removable devices in response to a block-add event.
do_install:append:rg-rotate() {
    rm -f ${D}${sysconfdir}/udev/rules.d/automount.rules
}
