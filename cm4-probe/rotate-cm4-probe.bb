SUMMARY = "RAM-only RG Rotate boot test that starts the CM4 from Linux"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://probe.c;beginline=1;endline=1;md5=6ec41034e04432ee375d0e14fba596f4"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
inherit deploy
FILESEXTRAPATHS:prepend := "/probe:/work/sources:/work/meta-distro/recipes-core/images/files:/work/meta-rotate/recipes-core/rotate/files:"
SRC_URI = "file://probe.c file://pack.py file://rotate_disk.py file://rotate-evdev.h file://pm_sys-1.44.bin"
DEPENDS += "rotate-pm-bootcode"
S = "${WORKDIR}"
DEPENDS += "dosfstools-native mtools-native dtc-native"
PROBE_REFERENCE ??= "0"
DEPENDS += "${@'gptfdisk-native' if d.getVar('PROBE_REFERENCE') == '1' else ''}"
SRC_URI += "${@'file://reference.bin' if d.getVar('PROBE_REFERENCE') == '1' else ''}"
do_compile() {
    ${CC} ${CFLAGS} ${LDFLAGS} -static -Wall -Wextra -Werror ${S}/probe.c -o probe
    ${STRIP} probe
    ./probe ping > ping.log
    printf 'RGSD/1\nEND\n' | cmp - ping.log
}
do_deploy[depends] += "linux-rotate:do_deploy"
do_deploy() {
    export TZ=UTC
    base=${DEPLOYDIR}/cm4-probe
    tree=$base/boot
    mkdir -p "$tree/extlinux"
    install -m0644 ${DEPLOY_DIR_IMAGE}/Image "$tree/Image"
    dtb="$tree/ums512-rg-rotate.dtb"
    install -m0644 ${DEPLOY_DIR_IMAGE}/ums512-rg-rotate.dtb "$dtb"
    emmc=/soc/apb@70000000/mmc@1400000
    test "$(fdtget -t s "$dtb" "$emmc" compatible)" = "sprd,sdhci-r11"
    fdtput -t s "$dtb" "$emmc" status disabled
    test "$(fdtget -t s "$dtb" "$emmc" status)" = disabled
    test "$(fdtget -t s "$dtb" /soc/apb@70000000/mmc@1100000 status)" = okay
    # The flashed SPL clears the CM4 reset lock on an SD boot, so Linux owns
    # the controller here: load both images and release the reset itself.
    pm=/soc/pmsys@800000
    test "$(fdtget -t s "$dtb" $pm status)" = okay
    if fdtget -p "$dtb" $pm | grep -qx sprd,firmware-managed; then bbfatal "PM still firmware managed"; fi
    test "$(fdtget -t s "$dtb" $pm firmware-name)" = "sprd/pm_bootcode.bin sprd/pm_sys.bin"
    fw=${WORKDIR}/fw
    install -D -m0644 ${WORKDIR}/pm_sys-1.44.bin $fw/pm_sys.bin
    install -D -m0644 ${RECIPE_SYSROOT}${nonarch_base_libdir}/firmware/sprd/pm_bootcode.bin $fw/pm_bootcode.bin
    printf '%s  %s\n' 2a408c4e2721bb57480bf512a8615da70153e62a663f7d3b3681fbc929a37e9d $fw/pm_sys.bin \
        8788afcc77bf80b6fd710bc36b1e58cb6974ea8aeeda3873b71f623e107f864f $fw/pm_bootcode.bin | sha256sum -c -
    printf '%s\n' 'DEFAULT probe' 'TIMEOUT 0' 'LABEL probe' '    KERNEL /Image' \
        '    INITRD /initramfs.cpio.gz' '    FDT /ums512-rg-rotate.dtb' \
        '    APPEND console=tty0 rdinit=/init ro panic=0' > "$tree/extlinux/extlinux.conf"
    python3 ${S}/pack.py probe "$tree" $fw/pm_bootcode.bin $fw/pm_sys.bin
    boot=$base/probe.fat
    truncate -s 128M "$boot"
    mkfs.vfat --invariant -F 32 -n RGSD_PROBE "$boot"
    mcopy -s -i "$boot" "$tree"/* ::/
    python3 -c 'from rotate_disk import normalize_fat; import sys; normalize_fat(open(sys.argv[1], "r+b"), int(sys.argv[2]))' "$boot" "${REPRODUCIBLE_TIMESTAMP_ROOTFS}"
    fsck.fat -n "$boot"
    for f in Image ums512-rg-rotate.dtb initramfs.cpio.gz extlinux/extlinux.conf; do
        mcopy -i "$boot" "::$f" - | cmp - "$tree/$f"
    done
    cd "$base"
    sha256sum probe.fat boot/Image boot/*.dtb boot/*.gz boot/extlinux/extlinux.conf > SHA256SUMS
    if [ "${PROBE_REFERENCE}" = 1 ]; then
        # Separate local hardware candidate. The firmware may log to eMMC.
        # Nothing here installs an SPL or writes to a device.
        ref=${S}/reference.bin
        printf '%s  %s\n' cf366daae763f8927b5c68825bb6d2a486a5bd32ccb9a9d0b6d3179542f08304 "$ref" | sha256sum -c -
        disk=probe-reference.staging
        id=7247dc8e-0588-431d-8a5e-b00cf000000
        truncate -s 146M "$disk"
        sgdisk -o -U ${id}0 -n 1:2048:34815 -t 1:8DA63339-0007-60C0-C436-083AC8230908 -c 1:uboot -u 1:${id}1 \
            -n 2:34816:296959 -t 2:BC13C2FF-59E6-4262-A352-B275FD6F7172 -c 2:bootfs -u 2:${id}2 "$disk"
        dd if="$ref" of="$disk" bs=1M seek=1 conv=notrunc
        dd if=probe.fat of="$disk" bs=1M seek=17 conv=notrunc,sparse
        sgdisk -v "$disk" | grep 'No problems found'
        cmp -n 574464 -i 1048576:0 "$disk" "$ref"
        cmp -n 134217728 -i 17825792:0 "$disk" probe.fat
        sha256sum "$disk" >> SHA256SUMS
    fi
}
addtask deploy after do_compile before do_build
