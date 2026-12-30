# SPDX-License-Identifier: MIT
# Isolated PGO compiler. Keep the system compiler, C++ headers, libgcc
# and C++ runtime at the Poky pin. Never offer the default gcc provider.
require ds-compiler.inc
require recipes-devtools/gcc/gcc-cross.inc
PN = "gcc-cross-ds-${TARGET_ARCH}"
PROVIDES = ""
CROSS_TARGET_SYS_DIR = "${TARGET_SYS}-ds"
LANGUAGES = "c,c++"
# Publish only the three namespaced trees. The normal compiler supplies
# shared data and the default linker plugin to other recipes.
SYSROOT_DIRS = "${bindir} ${libdir} ${libexecdir}"
SYSROOT_DIRS_NATIVE = ""
EXTRA_OECONF_PATHS = "\
    --with-gxx-include-dir=/not/exist${target_includedir}/c++/13.5.0 \
    --with-sysroot=/not/exist \
    --with-build-sysroot=${STAGING_DIR_TARGET} \
"
# No runtime recipe consumes this private compiler's build tree.
do_gcc_stash_builddir[noexec] = "1"
do_gcc_stash_builddir[sstate-outputdirs] = "${COMPONENTS_DIR}/${BUILD_ARCH}/gcc-stashed-builddir-${CROSS_TARGET_SYS_DIR}"
do_gcc_stash_builddir[sstate-fixmedir] = "${COMPONENTS_DIR}/${BUILD_ARCH}/gcc-stashed-builddir-${CROSS_TARGET_SYS_DIR}"
do_install:append() {
    # Binutils links keep pointing at the main toolchain. GCC's own
    # subprograms and LTO helpers must resolve to this version.
    dest=${D}${libexecdir}/gcc/${TARGET_SYS}/${BINV}
    for t in gcc cpp; do
        ln -sfn ${BINRELPATH}-ds/${TARGET_PREFIX}$t "$dest/$t"
        ln -sfn ${BINRELPATH}-ds/${TARGET_PREFIX}$t "$dest/${TARGET_PREFIX}$t"
    done
    for t in cc1 cc1plus collect2 lto-wrapper lto1; do
        test -x "$dest/$t" || bbfatal "Missing DS compiler component $t"
    done
    test "$dest/liblto_plugin.so" -ef "${D}${libdir}/bfd-plugins/liblto_plugin.so" || bbfatal "DS LTO plugin link"
    for t in gcc g++ cpp gcc-ar gcc-ranlib gcc-nm; do
        test -x ${D}${bindir}/${TARGET_PREFIX}$t || bbfatal "Missing private $t"
    done
}
