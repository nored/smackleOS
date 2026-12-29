require rotate-init_1.0.bb
SUMMARY = "Early watchdog service and internal Linux root handoff"
SRC_URI += "file://rotate-internal-root"

# Replace the complete SD stanza at packaging time. Neither initramfs can
# select the other medium at runtime, even through kernel arguments.
do_install:append() {
    sed -e '/^# BEGIN SD ROOT$/r ${WORKDIR}/rotate-internal-root' \
        -e '/^# BEGIN SD ROOT$/,/^# END SD ROOT$/d' \
        ${D}/init > ${D}/init.internal
    sed 's/@ROOT_UUID@/${ROTATE_INTERNAL_ROOT_UUID}/g' ${D}/init.internal > ${D}/init
    grep -Fq 'PARTNAME=userdata' ${D}/init
    grep -Fq 'read -r root_at' ${D}/init
    if grep -Eq 'mmcblk0|@ROOT_UUID@|${ROTATE_ROOT_UUID}' ${D}/init; then
        bbfatal "Mixed internal and removable boot policies"
    fi
    rm ${D}/init.internal
}
