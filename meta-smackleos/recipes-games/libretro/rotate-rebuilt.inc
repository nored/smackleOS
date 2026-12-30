# The release object is reference evidence only. Build from the reviewed
# commit in the upstream notice with the target tools and sysroot.
require rotate-archive.inc
require rotate-core-imports.inc

CORE_MAKEFILE ?= "Makefile"
CORE_OPTIONS ?= ""
CORE_MAKE = "-f ${CORE_MAKEFILE} platform=unix ${CORE_OPTIONS}"
LDFLAGS:append = " -Wl,--no-undefined"
CORE_SHORT_REV = "${@d.getVar('SRCREV')[:7]}"
rotate_stamp_revision() {
    # GitHub archives have no .git. Keep upstream's quoted leading space.
    mf="${S}/${CORE_MAKEFILE}"
    sed -i 's/^GIT_VERSION [?:]= .*/GIT_VERSION := " ${CORE_SHORT_REV}"/' "$mf"
    grep -Fxq 'GIT_VERSION := " ${CORE_SHORT_REV}"' "$mf" ||
        bbfatal "Unrecognized ${CORE_ID} version assignment"
}

do_compile:prepend() {
    rotate_stamp_revision
}

require rotate-core-credits.inc
