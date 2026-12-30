SUMMARY = "Diatom libretro core for ${CORE_ID}"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
CORE_DIR = "/mnt/SDCARD/smackleOS/cores"
CORE_FILE = "${CORE_ID}_libretro.so"
CORE_OUTPUT ?= "${B}/${CORE_FILE}"
# Keep the release's attribution and license statement with the package.
# Full notices and corresponding source must be reconciled before distribution.
SRC_URI += "file://${CORE_ID}.notice"
FILES:${PN} += "${CORE_DIR}/${CORE_FILE} ${datadir}/licenses/${PN}"
do_install() {
    so="${CORE_OUTPUT}"
    ${READELF} -h "$so" | grep -q 'Machine:.*AArch64' || bbfatal "Wrong core architecture"
    ${READELF} -h "$so" | grep -q 'Type:.*DYN' || bbfatal "Expected shared object"
    ${READELF} -d "$so" > ${T}/needed
    if grep -q 'NEEDED.*\[libGL\.' ${T}/needed; then
        bbfatal "Desktop GL dependency in ${CORE_ID}"
    fi
    ${NM} -D --defined-only "$so" > ${T}/exports
    # Match bind_core() in the pinned Diatom frontend plus the version probe.
    for api in api_version set_environment set_video_refresh set_audio_sample set_audio_sample_batch \
            set_input_poll set_input_state set_controller_port_device init deinit get_system_info \
            get_system_av_info load_game unload_game run reset serialize_size serialize unserialize \
            get_memory_data get_memory_size; do
        grep -q " retro_$api\$" ${T}/exports || bbfatal "Missing retro_$api in ${CORE_ID}"
    done
    install -Dm0755 "$so" "${D}${CORE_DIR}/${CORE_FILE}"
    install -Dm0644 "${WORKDIR}/${CORE_ID}.notice" "${D}${datadir}/licenses/${PN}/NOTICE"
}
