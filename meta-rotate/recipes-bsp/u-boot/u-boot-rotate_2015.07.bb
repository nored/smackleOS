SUMMARY = "RG Rotate vendor U-Boot with the board control DTB for SD boot"
LICENSE = "GPL-2.0-only"
LIC_FILES_CHKSUM = "file://Licenses/README;md5=0507cd7da8e7ad6d6701926ec9b84c95"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
PROVIDES += "virtual/bootloader"
inherit deploy

SRCREV = "34afab15d051a89ebfc4d2dd1c8cda8e1ce56ea9"
# The boot picture is shared with rotate-splash.
FILESEXTRAPATHS:prepend := "/work/sources:${THISDIR}/../../recipes-core/rotate/files:"
SRC_URI = "file://uboot-${SRCREV}.tar \
           file://rotate-kbuild.patch \
           file://rotate-dtc-version.patch \
           file://rotate-fdt-iterator.patch \
           file://rotate-relocations.patch \
           file://rotate-sd-width.patch \
           file://rotate-emmc-access.patch \
           file://rotate-handoff.patch \
           file://rotate-cable-reboot.patch \
           file://rotate-pm-layout.patch \
           file://rotate-gpt.patch \
           file://rotate-initrd.patch \
           file://rotate-fast-boot.patch \
           file://rotate-boot-animation.patch \
           file://rotate-logo.h"
S = "${WORKDIR}/uboot"
B = "${WORKDIR}/build"
DEPENDS = "bc-native bison-native flex-native dtc-native openssl-native"

# Same options as build_vendor_uboot_img.sh in the board tree. No secure boot
# or Trusty client: the SPL accepts an unsigned loader and Linux starts the CM4.
# KCFLAGS on the command line replaces the vendor Makefile's append, so supply
# AVB_COMPILATION explicitly.

# The sysroot in CC lets the compiler name the libgcc.a for the final link.
# This vendor tree selects ARM64 under ARCH=arm. Never run its bundled dtc.
EXTRA_OEMAKE = '-C ${S} O=${B} ARCH=arm DEVICE_TREE=ums512_rg_rotate \
                CROSS_COMPILE=${TARGET_PREFIX} \
                CC="${TARGET_PREFIX}gcc ${TOOLCHAIN_OPTIONS}" DTC=${STAGING_BINDIR_NATIVE}/dtc \
                HOSTCC="${BUILD_CC}" HOSTCFLAGS="${BUILD_CFLAGS} -fcommon" \
                HOSTLDFLAGS="${BUILD_LDFLAGS}" KCFLAGS="-fcommon -DAVB_COMPILATION ${DEBUG_PREFIX_MAP}" \
                SOURCE_DATE_EPOCH=${REPRODUCIBLE_TIMESTAMP_ROOTFS} LOCALVERSION='

rotate_make() {
    unset CFLAGS CPPFLAGS LDFLAGS AS LD CC CPP AR STRIP OBJCOPY OBJDUMP NM RANLIB
    export LC_ALL=C TZ=UTC SOURCE_DATE_EPOCH=${REPRODUCIBLE_TIMESTAMP_ROOTFS}
    oe_runmake "$@"
}

do_configure[cleandirs] = "${B}"
do_configure() {
    install -m0644 ${WORKDIR}/rotate-logo.h ${S}/board/spreadtrum/ums512_1h10/rotate-logo.h
    rotate_make ${UBOOT_MACHINE}
    for opt in ARM64 ARCH_SPRD TARGET_UMS512_1H10 RG_ROTATE OF_CONTROL DM_DSPBOOT; do
        grep -Fx "CONFIG_$opt=y" ${B}/.config || bbfatal "Missing $opt"
    done
    grep -Fx 'CONFIG_SYS_CONFIG_NAME="ums512_rg_rotate"' ${B}/.config
    grep -Fix 'CONFIG_SYS_TEXT_BASE=0x9f000000' ${B}/.config
}

do_compile() {
    rotate_make ${UBOOT_BINARY} u-boot.cfg checkarmreloc
    if grep -Eq '^#define (CONFIG_(SECBOOT|SPRD_SECBOOT|VBOOT_V2|TRUSTY_QL_TIPC|SPRD_WRITE_RPMB_KEY|ANDROID_AB|MMC_TEST)|TOS_TRUSTY|PROJECT_SEC_CM4)([[:space:]]|$)' ${B}/u-boot.cfg; then
        bbfatal "Secure boot, provisioning, storage test or slot mutation selected in the SD loader"
    fi
    for opt in CMD_PXE GZIP CMD_BOOTM CMD_BOOTI CMD_FAT FS_FAT EFI_PARTITION OF_LIBFDT \
               SUPPORT_RAW_INITRD SYS_BOOT_RAMDISK_HIGH LMB BOOTM_LINUX EMMC_VERSION_R11P0 ENV_IS_NOWHERE \
               KERNEL_BOOT_CP SP_DDR_BOOT MEM_LAYOUT_DECOUPLING ADIE_SC2730 SUPPORT_LOWPOWER \
               AON_LPC_EN AP_LPC_EN CLOCK_AUTO_GATE_EN; do
        grep -Eq "^#define CONFIG_$opt([[:space:]]|$)" ${B}/u-boot.cfg || bbfatal "Missing $opt"
    done
    # Keep the board PMIC and CSP sequence active on the vendor path.
    if grep -Eq '^#define CONFIG_(DEBUG_DCDCLDO_FORCE_ON|FPGA)([[:space:]]|$)' ${B}/u-boot.cfg; then
        bbfatal "Unexpected board power override"
    fi
    for rail in CORE:600 SRAM:700 MODEM:700 GPU:550; do
        rotate_power_macro=CONFIG_DCDC${rail%:*}_DEEP_DROP
        grep -Fx "#define ${rotate_power_macro}_EN 1" ${B}/u-boot.cfg || bbfatal "Disabled sleep setting for $rail"
        grep -Fx "#define ${rotate_power_macro}_VOL ${rail#*:}" ${B}/u-boot.cfg || bbfatal "Changed sleep setting for $rail"
    done
    grep -Fx '#define CONFIG_BOOTCOMMAND "extlinux_scan"' ${B}/u-boot.cfg
    if grep -q '^#define CONFIG_ARCH_FIXUP_FDT_MEMORY' ${B}/u-boot.cfg; then
        bbfatal "The U-Boot working bank must not replace the Linux DRAM map"
    fi
    if grep -Eq '^#define CONFIG_LOG_2_(EMMC|UFS)' ${B}/u-boot.cfg; then
        bbfatal "Persistent firmware logging enabled"
    fi
    ${TARGET_PREFIX}readelf -h ${B}/u-boot > ${B}/elf-header
    grep -Eq 'Machine: +AArch64$' ${B}/elf-header
    grep -Eiq 'Entry point address: +0x9f000000$' ${B}/elf-header
    test "$(fdtget ${B}/dts/dt.dtb / compatible)" = "sprd,ums512_1h10"
    # Stock 1H10 copies a short stub to IRAM and reserves DDR for pm_sys.
    # Keep the protected firmware, shared IPC and verification workspace apart.
    grep -Fx '#define SP_IRAM_ADDR 0x800000' ${B}/u-boot.cfg
    grep -Fx '#define DFS_ADDR 0x88040000' ${B}/u-boot.cfg
    grep -Fx '#define DFS_SIZE (1*1024*1024)' ${B}/u-boot.cfg
    for spec in secboot-arg-mem@92450000:92450000:f00000 \
                secboot-vbmeta-mem@93350000:93350000:800000 \
                sml-mem@94000000:94000000:40000 \
                teecfg-mem@94040000:94040000:20000 \
                tos-mem@94060000:94060000:5fa0000 \
                secboot-verify-mem@0x9a000000:9a000000:3000000; do
        node=${spec%%:*}
        cells=${spec#*:}
        actual=$(fdtget -t x ${B}/dts/dt.dtb "/reserved-memory/$node" reg) || bbfatal "Missing $node"
        test "$actual" = "0 ${cells%:*} 0 ${cells#*:}" || bbfatal "Wrong U-Boot reservation for $node"
    done
    cat ${B}/u-boot.bin ${B}/dts/dt.dtb | cmp - ${B}/${UBOOT_BINARY}
    # The SPL reads 1024 bytes past the payload within its 1 MiB budget.
    test "$(stat -c %s ${B}/${UBOOT_BINARY})" -le 1047552 || bbfatal "Payload exceeds SPL limit"
}

# The image task adds the DHTB header the SPL reads.
do_deploy() {
    install -Dm0644 ${B}/${UBOOT_BINARY} ${DEPLOYDIR}/${UBOOT_BINARY}
}
addtask deploy after do_compile before do_build
