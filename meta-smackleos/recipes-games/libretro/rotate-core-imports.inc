# Mirror the per-core exceptions in smackleOS. The G4 loader performs
# immediate binding against the image providers.
do_install:append() {
    ${NM} -D -u "${CORE_OUTPUT}" > "${T}/core-imports"
    # zlib's original ABI includes unversioned exports. Check imports
    # against the target provider for consumers using system zlib.
    case "${CORE_ID}" in
        mgba|ppsspp|mednafen_pce_fast|picodrive|genesis_plus_gx|bluemsx|opera|fbneo|mame2003_plus)
            ${NM} -D --defined-only "${STAGING_LIBDIR}/libz.so" > "${T}/core-provider" ;;
        *) : > "${T}/core-provider" ;;
    esac
    awk -v core="${CORE_ID}" '
        FILENAME == ARGV[1] {
            if ($2 == "T") { sub(/@@.*/, "", $3); provided[$3] = 1 }
            next
        }
        $1 == "U" && $2 !~ /@/ {
            if ($2 in provided) next
            if ((core == "mupen64plus_next" || core == "yabasanshiro" || core == "ppsspp") && $2 ~ /^egl[A-Z]/) next
            if (core ~ /^(mupen64plus_next|parallel_n64|yabasanshiro|flycast2021|ppsspp)$/ && $2 ~ /^gl[A-Z]/) next
            print
            bad = 1
        }
        END { exit bad+0 }
    ' "${T}/core-provider" "${T}/core-imports" || bbfatal "Unexpected imports in ${CORE_ID}"
    for doc in ${CORE_LICENSES}; do
        install -Dm0644 "${S}/$doc" "${D}${datadir}/licenses/${PN}/$doc"
    done
}
