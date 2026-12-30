SUMMARY = "Check AArch64 coroutine register preservation under QEMU"
LICENSE = "GPL-3.0-only & PD"
LIC_FILES_CHKSUM = "file://tools/libco-check.c;md5=b60f5aa63386671720a8b1020753c6a3 \
                    file://mk/libco-aarch64.sh;md5=cb2e0ce87329f27349221fb2993463c3"
COMPATIBLE_MACHINE = "^rg-rotate$"
SRC_URI = "file://libco"
S = "${WORKDIR}/libco"
B = "${WORKDIR}/build"
inherit qemu python3native nopackages
DEPENDS += "qemu-native"
# The T618's small core. QEMU's default CPU has BTI, which this SoC lacks, and
# faults on the old co_switch's return before it can lose a register.
QEMU_OPTIONS:append = " -cpu cortex-a55"
do_configure[noexec] = "1"

# Both programs remain in the task work directory. A crash or failure
# to start QEMU cannot stand in for the expected register loss.
do_compile() {
    script="${S}/mk/libco-aarch64.sh"
    sh "$script" sides "${B}"
    for side in before after; do
        ${CC} ${CFLAGS} -O2 -DHAVE_POSIX_MEMALIGN=1 -I"${S}/tools" \
            "${S}/tools/libco-check.c" "$side/aarch64.c" ${LDFLAGS} -o "$side/check"
        rc=0
        timeout 30 env ${@qemu_wrapper_cmdline(d, d.getVar('RECIPE_SYSROOT'), [d.getVar('STAGING_LIBDIR'), d.getVar('STAGING_BASELIBDIR')])} \
            "$side/check" > "$side/run.log" 2>&1 || rc=$?
        scan=0
        sh "$script" scan "$side/check" > "$side/scan.log" 2>&1 || scan=$?
        cat "$side/run.log" "$side/scan.log"
        if [ "$side" = before ]; then
            test "$rc" = 1 && test "$scan" = 1 || bbfatal "Invalid libco negative control"
            grep -Fxq "  lost d8-d15 across co_switch: frontend side mask 0xff, core side mask 0xff" "$side/run.log"
            grep -Fq "libco's old co_switch at 0x" "$side/scan.log"
        else
            test "$rc" = 0 && test "$scan" = 0 || bbfatal "Fixed libco failed"
            grep -Fxq "  co_switch kept d8-d15 on both sides (3 switches back from the core)" "$side/run.log"
            grep -Fq "1 with the one that keeps d8-d15" "$side/scan.log"
        fi
    done
}
