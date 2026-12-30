require rotate-core-imports.inc
# fake08 uses CXX with CFLAGS for every translation unit, including Lua.
CFLAGS:append = " -U_FORTIFY_SOURCE -D_FORTIFY_SOURCE=2 -fstack-protector-strong"
LDFLAGS:append = " -Wl,--no-undefined"
CORE_CHECKED_IMPORTS ?= "9"
do_compile:append() {
    for obj in ${CORE_OBJECTS}; do
        test -s "${CORE_OBJDIR}/$obj" || bbfatal "Missing ${CORE_ID} object $obj"
        ${READELF} -h "${CORE_OBJDIR}/$obj" | grep -q 'Machine:.*AArch64' ||
            bbfatal "Wrong architecture in $obj"
    done
}
do_install:append() {
    # The pinned ZyperOS builders require at least nine checked imports.
    # A core may lower this only after its import list was reviewed.
    test "$(grep -Ec ' U (__stack_chk[^ ]*|[^ ]*_chk)@' "${T}/core-imports")" -ge ${CORE_CHECKED_IMPORTS} ||
        bbfatal "Review hardening in ${CORE_ID}"
    if grep -Eq 'NEEDED.*\[(lib(EGL|GL|GLES|SDL|Qt|lua|zip|avcodec)|libmgba)' "${T}/needed"; then
        bbfatal "Unexpected frontend or external runtime in ${CORE_ID}"
    fi
}
