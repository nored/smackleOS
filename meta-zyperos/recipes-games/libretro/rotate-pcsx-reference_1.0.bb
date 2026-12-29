# Build an independent compatibility reference with the same target tools,
# source, version strings and architecture, omitting only the card fix.
require libretro-pcsx-rearmed_1.0.bb
require rotate-disc-tests.inc
SUMMARY = "Private PlayStation state compatibility test and reference core"
inherit nopackages
SRC_URI:remove = "file://pcsx_rearmed-memcard-resume.patch"
SYSROOT_DIRS = "/sysroot-only/rotate-psx"

do_compile:append() {
    if grep -q 'MCD_MAGIC' "${S}/libpcsxcore/misc.c"; then
        bbfatal "Reference already contains card patch"
    fi
    ${CC} ${CFLAGS} -std=gnu11 -O1 -Wall -Wextra -Werror -I"${DISC_TESTS}/diatom/src" \
        -o "${B}/card-check" "${DISC_TESTS}/tools/pcsx-memcard-check.c" ${LDFLAGS} -ldl
}

do_install:append() {
    install -Dm0755 "${B}/card-check" "${D}/sysroot-only/rotate-psx/card-check"
    install -Dm0755 "${CORE_OUTPUT}" "${D}/sysroot-only/rotate-psx/before.so"
}
