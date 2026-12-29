inherit pkgconfig
DEPENDS += "zlib"
CORE_SUBDIR ?= "."
CORE_PRODUCT ?= "${CORE_FILE}"
CORE_OUTPUT = "${S}/${CORE_SUBDIR}/${CORE_PRODUCT}"
CORE_FLAGS ?= ""
do_configure[noexec] = "1"
rotate_core_make() {
    oe_runmake -C "${S}/${CORE_SUBDIR}" ${CORE_MAKE} \
        CC="${CC} ${CORE_FLAGS}" CXX="${CXX} ${CORE_FLAGS}" \
        AR="${AR}" RANLIB="${RANLIB}" STRIP="${STRIP}" \
        HOST_CC="${BUILD_CC}" HOST_CXX="${BUILD_CXX}" "$@"
}
do_compile() {
    rotate_core_make
}
require rotate-core.inc
