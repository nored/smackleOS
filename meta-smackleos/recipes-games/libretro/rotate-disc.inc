# The target object names come from each pinned Makefile. Prevent a
# successful interpreter-only or wrong-architecture build from passing.
require rotate-core-imports.inc
do_compile:append() {
    for obj in ${CORE_OBJECTS}; do
        test -s "${S}/$obj" || bbfatal "Missing ${CORE_ID} backend object $obj"
        ${READELF} -h "${S}/$obj" | grep -q 'Machine:.*AArch64' ||
            bbfatal "Unexpected architecture in $obj"
    done
}

do_install:append() {
    if [ "${CORE_ID}" = pcsx_rearmed ]; then
        ${STRINGS} "${CORE_OUTPUT}" > "${T}/core-strings"
        grep -Fxq 'STv4 PCSXra r26l-137-g7b0e8f8' "${T}/core-strings" ||
            bbfatal "PlayStation save-state header changed"
    else
        grep -Eq 'NEEDED.*\[libGLESv2\.so(\.[0-9]+)*\]' "${T}/needed" ||
            bbfatal "Missing GLES provider for ${CORE_ID}"
    fi
}
