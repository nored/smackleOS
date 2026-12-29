# Same source, patch and options as the loader flashed on 27 December 2026.
# See first-stage/ for the flash and restore tool.
SUMMARY = "RG Rotate first stage, SD boot with CM4 handoff to Linux, unsigned"
LICENSE = "CLOSED"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
inherit deploy python3native
FILESEXTRAPATHS:prepend := "/work/sources:"
SRC_URI = "file://spl-ed5b882070e5d9ff237b91420c076bb4a03688db.tar \
           file://rotate-cm4-release.patch;patchdir=.. \
           file://rotate-spl.config file://dhtb_pack.py"
S = "${WORKDIR}/spl/chipram"
B = "${WORKDIR}/build"
DEPENDS = "bc-native"
# mkconfig has no interpreter line, so run it through sh.
EXTRA_OEMAKE = '-C ${S} O=${B} CROSS_COMPILE=${TARGET_PREFIX} HOSTCC="${BUILD_CC}" MKCONFIG="sh ${S}/mkconfig" CC="${TARGET_PREFIX}gcc --sysroot=${STAGING_DIR_TARGET}"'
spl_make() {
    unset CFLAGS CPPFLAGS LDFLAGS AS LD CC CPP AR STRIP OBJCOPY OBJDUMP NM RANLIB
    export LC_ALL=C TZ=UTC
    oe_runmake "$@"
}
do_configure[cleandirs] = "${B}"
do_configure() {
    spl_make ums512_1h10_config
    grep -Fx '#include <configs/ums512_1h10.h>' ${B}/include/config.h
    cat ${WORKDIR}/rotate-spl.config >> ${B}/include/config.h
}
do_compile() {
    spl_make spl
    # No eMMC trace writes, no memory scrub, no second boot area handling.
    if grep -Eq '^CONFIG_(SPL_EMMC_TRACE|DUAL_BACKUP|SPL_DIAG_SKIP_SML|MOBILEVISOR|UFS_BOOT|SPL_DRAM_SCRUB)=' ${B}/include/autoconf.mk; then
        bbfatal "Unexpected SPL tracing or partition policy"
    fi
    for item in SPL_SKIP_IMG_VERIFY=y SPL_FW_CM4_DEFER=y SPL_FW_PARITY=y SPL_FW_SEG7=y \
                SML_LDADDR_START=0x94000000 TEECFG_LDADDR_START=0x94040000 TOS_LDADDR_START=0x94060000 \
                SYS_NAND_U_BOOT_DST=0x9f000000 UBOOT_MAX_SIZE=0x100000; do
        grep -Fix "CONFIG_$item" ${B}/include/autoconf.mk || bbfatal "Unexpected SPL setting for $item"
    done
    spl=${B}/nand_spl/u-boot-spl
    ${TARGET_PREFIX}nm "$spl" > ${B}/symbols
    for s in sprd_firewall_config_pre sprd_firewall_config sprd_firewall_cm4_release; do
        grep -Eq " T $s$" ${B}/symbols || bbfatal "Missing $s"
    done
    if grep -E ' U |__stack_chk_fail' ${B}/symbols; then bbfatal "Unexpected symbols"; fi
    # The SPL runs at its link address with no loader to relocate it.
    test -z "$(${TARGET_PREFIX}readelf -rW "$spl" | grep R_AARCH64)" || bbfatal "Unresolved relocations"
    ${TARGET_PREFIX}readelf -h "$spl" | grep -Eiq 'Entry point address: +0x5700$' || bbfatal "Wrong entry"
    test "$(stat -c %s "$spl-16k.bin")" -le 61968 || bbfatal "SPL exceeds the board limit"
    ${TARGET_PREFIX}objdump -d "$spl" > ${B}/spl.dis
}
do_deploy() {
    # rotate-spl.img is a complete 4 MiB splloader area. Nothing here flashes it.
    python3 ${WORKDIR}/dhtb_pack.py ${B}/nand_spl/u-boot-spl-16k.bin ${DEPLOYDIR}/rotate-spl.img 4194304
    install -Dm0644 ${B}/nand_spl/u-boot-spl-16k.bin ${DEPLOYDIR}/rotate-spl.bin
}
addtask deploy after do_compile before do_build
