# SPDX-License-Identifier: MIT
# smackleOS mk/core-stamp.sh SHARED. This is a whole-file replacement
# with two known input hashes. Parallel's old file differs from the diff.
SRC_URI += "file://libco"
ROTATE_LIBCO_PATH ?= "${S}/libretro-common/libco/aarch64.c"
do_patch[postfuncs] += "rotate_fix_libco"
rotate_fix_libco() {
    sh "${WORKDIR}/libco/mk/libco-aarch64.sh" install "${ROTATE_LIBCO_PATH}"
    printf '%s  %s\n' 158cfc481a6012461e5e06387d952aa637e71d9d41007ea2f9c53e47233c7e4c \
        "${ROTATE_LIBCO_PATH}" | sha256sum -c -
}

require rotate-core-imports.inc
