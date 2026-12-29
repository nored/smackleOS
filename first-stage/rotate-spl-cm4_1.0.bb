SUMMARY = "RG Rotate first stage, SD boot with CM4 handoff to Linux, unsigned"
LICENSE = "CLOSED"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
inherit deploy python3native
FILESEXTRAPATHS:prepend := "/work/sources:"
SRC_URI = "file://spl-ed5b882070e5d9ff237b91420c076bb4a03688db.tar \
           file://cm4-sd-release.patch;patchdir=.. \
           file://cm4.config file://dhtb_pack.py"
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
    cat ${WORKDIR}/cm4.config >> ${B}/include/config.h
}
do_compile() {
    spl_make spl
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
    install -d ${DEPLOYDIR}/first-stage
    python3 ${WORKDIR}/dhtb_pack.py ${B}/nand_spl/u-boot-spl-16k.bin ${DEPLOYDIR}/first-stage/rotate-spl-cm4.img 4194304
    install -m0644 ${B}/nand_spl/u-boot-spl-16k.bin ${B}/spl.dis ${B}/symbols ${DEPLOYDIR}/first-stage/
}
addtask deploy after do_compile before do_build
