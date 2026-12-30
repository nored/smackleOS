# The eight recipes from smackleOS mk/build-small-cores.sh.
require rotate-archive.inc

# Keep ordinary flags in the environment. These Makefiles append to them,
# including link scripts, thread support and per-core compiler definitions.
LDFLAGS:append = " -Wl,--no-undefined"
do_compile:append() {
    # Mirror the pinned release's check after linking. Versioned imports
    # are checked with RTLD_NOW against the assembled image at G4.
    ${NM} -D -u "${CORE_OUTPUT}" > "${T}/core-imports"
    awk '$1 == "U" && $2 !~ /@/ { print; bad=1 } END { exit bad+0 }' "${T}/core-imports" ||
        bbfatal "Check unversioned imports in ${CORE_ID}"
}

do_install:append() {
    for doc in ${CORE_LICENSES}; do
        install -Dm0644 "${S}/$doc" "${D}${datadir}/licenses/${PN}/$doc"
    done
}
