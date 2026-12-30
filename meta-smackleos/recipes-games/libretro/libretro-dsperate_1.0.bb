# smackleOS mk/build-dsperate.sh. Keep wrapper and emulator pins independent.
CORE_ID = "dsperate"
LICENSE = "GPL-3.0-or-later"
LIC_FILES_CHKSUM = "file://${WORKDIR}/dsperate.notice;md5=bcfae9e7feff91dcee868a2bf7d8a728"
LR_PIN = "27b9d76fb4c900d29f9629806f316527b5da90c2"
DS_PIN = "ecb27c96a80dd2c4bf31a0316f9eef9354d73e04"
SRC_URI = "https://codeload.github.com/thwonp/dsperate-lr/tar.gz/${LR_PIN};name=wrapper;downloadfilename=dsperate-lr-27b9d76.tar.gz \
           https://codeload.github.com/beebono/DSperate/tar.gz/${DS_PIN};name=engine;downloadfilename=DSperate-ecb27c9.tar.gz"
SRC_URI[wrapper.sha256sum] = "a40032e5e3bddb3f67fc26f62ceeaf5001b1216e3799e8404a34db393f944593"
SRC_URI[engine.sha256sum] = "7cf3eefc3acb325629026afccc338f9e7a38b688b229833ff444f1a53d4514d8"
S = "${WORKDIR}/dsperate-lr-${LR_PIN}"
python do_unpack:append() {
    import os
    target = os.path.join(d.getVar("S"), "DSperate")
    if os.path.isdir(target):
        os.rmdir(target)
    os.rename(os.path.join(d.getVar("WORKDIR"), "DSperate-" + d.getVar("DS_PIN")), target)
}
inherit cmake python3native
SRC_URI += "file://ds-build-check.py"
DEPENDS += "git-native zlib vulkan-headers gcc-cross-ds-${TARGET_ARCH}"
B = "${WORKDIR}/build"
CORE_OUTPUT = "${B}/lr/${CORE_FILE}"
require rotate-core.inc
SRC_URI += "file://dsperate-lr-pgo-v341.patch"
SRC_URI += "file://dsperate-lr-threads.patch"
SRC_URI += "file://dsperate-lr-language.patch"
SRC_URI += "file://dsperate-lr-rtc.patch"
SRC_URI += "file://dsperate-lr-ext-bg.patch"
SRC_URI += "file://dsperate-lr-frame-direct.patch"
SRC_URI += "file://dsperate-lr-bands.patch"
SRC_URI += "file://dsperate-lr-zip-cache.patch"
SRC_URI += "file://dsperate-lr-unload-jit.patch"
# Apply each nested engine change at patch time, with no silent skips.
do_patch[depends] += "git-native:do_populate_sysroot"
python do_patch:append() {
    import subprocess
    from pathlib import Path
    root = Path(d.getVar("S"))
    # quilt links our own dsperate-lr patches into the same folder.
    patches = sorted((root / "patches").glob("[0-9]*.patch"))
    if [p.name for p in patches] != ["0001-pgo-fingerprint-without-tune.patch",
                                    "0003-ext-bg-run.patch", "0004-two-bands-under-layout.patch"]:
        bb.fatal("Unexpected DSperate engine patch set")
    for patch in patches:
        subprocess.run(["git", "apply", str(patch)], cwd=root / "DSperate", check=True)
    # The source archive has no .git tags. Use the reviewed engine ID.
    cmake = root / "CMakeLists.txt"
    text = cmake.read_text()
    start = text.index("execute_process(COMMAND git ")
    end = text.index("ERROR_QUIET)", start) + len("ERROR_QUIET)")
    cmake.write_text(text[:start] + 'set(DSPERATE_DESCRIBE "v3.4.1-ecb27c9")' + text[end:])
}

# The upstream engine hashes CMAKE_CXX_FLAGS and the selected configuration
# flags. Use its exact optimization profile and put reproducible path maps
# on the target options beside the wrapper's PIC settings.
DS_TOOLS = "${STAGING_BINDIR_NATIVE}/${TARGET_SYS}-ds/${TARGET_PREFIX}"
DS_LIBEXEC = "${STAGING_LIBEXECDIR_NATIVE}/${TARGET_SYS}-ds/gcc/${TARGET_SYS}/13.3.0"
DS_RUNTIME = "${STAGING_LIBDIR}/${TARGET_SYS}/13.5.0"
DS_FINGERPRINT = "5a357cba9a84869594347146ebb46e538689469a"
OECMAKE_C_COMPILER = "${DS_TOOLS}gcc"
OECMAKE_CXX_COMPILER = "${DS_TOOLS}g++"
OECMAKE_C_COMPILER_LAUNCHER = ""
OECMAKE_CXX_COMPILER_LAUNCHER = ""
OECMAKE_AR = "${DS_TOOLS}gcc-ar"
OECMAKE_C_FLAGS = ""
OECMAKE_CXX_FLAGS = ""
OECMAKE_C_LINK_FLAGS = "-B${DS_RUNTIME}/ ${LDFLAGS}"
OECMAKE_CXX_LINK_FLAGS = "${OECMAKE_C_LINK_FLAGS}"

ds_cmake() {
    cmake ${OECMAKE_GENERATOR_ARGS} ${OECMAKE_ARGS} \
        -DCMAKE_BUILD_TYPE=RelWithDebInfo -DCMAKE_SYSROOT="${RECIPE_SYSROOT}" \
        -DCMAKE_C_FLAGS:STRING= -DCMAKE_CXX_FLAGS:STRING= \
        -DCMAKE_C_FLAGS_RELWITHDEBINFO:STRING="-O2 -g -DNDEBUG" \
        -DCMAKE_CXX_FLAGS_RELWITHDEBINFO:STRING="-O2 -g -DNDEBUG" \
        -DCMAKE_EXE_LINKER_FLAGS:STRING="${OECMAKE_C_LINK_FLAGS}" \
        -DCMAKE_SHARED_LINKER_FLAGS:STRING="${OECMAKE_CXX_LINK_FLAGS}" \
        -DCMAKE_AR:FILEPATH="${DS_TOOLS}gcc-ar" \
        -DCMAKE_C_COMPILER_AR="${DS_TOOLS}gcc-ar" -DCMAKE_CXX_COMPILER_AR="${DS_TOOLS}gcc-ar" \
        -DCMAKE_C_COMPILER_RANLIB="${DS_TOOLS}gcc-ranlib" -DCMAKE_CXX_COMPILER_RANLIB="${DS_TOOLS}gcc-ranlib" \
        -DCMAKE_RANLIB="${DS_TOOLS}gcc-ranlib" -DCMAKE_NM="${DS_TOOLS}gcc-nm" "$@"
}

# Inspect the relocated compiler before CMake does any test links.
ds_toolchain() {
    export LC_ALL=C
    for tool in gcc g++; do
        test "$(${DS_TOOLS}$tool -dumpfullversion)" = 13.3.0 || bbfatal "Wrong DS PGO compiler"
        test "$(${DS_TOOLS}$tool -dumpmachine)" = "${TARGET_SYS}" || bbfatal "Wrong DS target"
        for name in cc1 cc1plus collect2 lto-wrapper lto1 as ld; do
            case "$name" in
                as|ld) wanted="${STAGING_BINDIR_TOOLCHAIN}/${TARGET_PREFIX}$name" ;;
                *) wanted="${DS_LIBEXEC}/$name" ;;
            esac
            actual=$(${DS_TOOLS}$tool --sysroot="${RECIPE_SYSROOT}" -B${DS_RUNTIME}/ -print-prog-name="$name")
            test "$actual" -ef "$wanted" || bbfatal "DS $tool selected a different $name"
        done
        for name in crtbeginS.o crtendS.o libgcc.a; do
            actual=$(${DS_TOOLS}$tool --sysroot="${RECIPE_SYSROOT}" -B${DS_RUNTIME}/ -print-file-name="$name")
            test "$actual" -ef "${DS_RUNTIME}/$name" || bbfatal "DS $tool selected a different $name"
        done
    done
    test -s ${DS_RUNTIME}/crtbeginS.o || bbfatal "Missing target runtime"
    test -s ${STAGING_INCDIR}/c++/13.5.0/vector || bbfatal "Missing target C++ headers"
    test -s ${STAGING_INCDIR}/vulkan/vulkan.h || bbfatal "Missing DS profile headers"
    printf '#include <vector>\n' | ${DS_TOOLS}g++ --sysroot="${RECIPE_SYSROOT}" -x c++ -E -H - \
        >/dev/null 2>${T}/dsperate-headers.log || bbfatal "Cannot use target C++ headers"
    vector=$(sed -n 's/^\. \(.*\/vector\)$/\1/p' ${T}/dsperate-headers.log)
    test "$vector" -ef "${STAGING_INCDIR}/c++/13.5.0/vector" || bbfatal "DS C++ header selection"
}

ds_review() {
    # rm_work keeps temp. Retain the generated commands for local review
    # without putting build paths in the image or release manifest.
    case "$1" in
        dsperate|lr)
            for record in CMakeCache.txt compile_commands.json; do
                install -m0600 "${B}/$1/$record" "${T}/dsperate-$1-$record"
            done ;;
    esac
    ${PYTHON} -B "${WORKDIR}/ds-build-check.py" "$1" "${S}" "${B}" "${T}" \
        "${DS_TOOLS}" "${DS_LIBEXEC}" "${DS_RUNTIME}" "${RECIPE_SYSROOT}" || bbfatal "DSperate $1 check failed"
}

do_configure() {
    ds_toolchain
    grep -Fxq 'fingerprint ${DS_FINGERPRINT}' ${S}/DSperate/pgo/aarch64/MANIFEST || bbfatal "Wrong DS PGO input"
    printf 'add_compile_options(%s)\n' "${DEBUG_PREFIX_MAP}" >${B}/maps.cmake
    cat ${S}/cmake/dsperate-pic.cmake ${B}/maps.cmake >${B}/engine.cmake
    ds_cmake -S ${S}/DSperate -B ${B}/dsperate -DCMAKE_PROJECT_INCLUDE=${B}/engine.cmake \
        -DDSPERATE_PGO=use -DDSPERATE_PGO_STRICT=ON -DDSPERATE_TUNE= \
        -DDSPERATE_PGO_DIR=${S}/DSperate/pgo/aarch64 -DDSPERATE_HARDEN=OFF \
        -DDSPERATE_JIT=ON -DDSPERATE_NEON=ON -DDSPERATE_GLES=ON -DDSPERATE_VULKAN=ON \
        -DDSPERATE_VULKAN_INCLUDE=${STAGING_INCDIR} -DDSPERATE_TESTS=OFF -DDSPERATE_HEADLESS=OFF \
        -DDSPERATE_SDL=OFF -DDSPERATE_CHEEVOS=OFF -DDSPERATE_NET=OFF
    grep -Fxq '${DS_FINGERPRINT}' ${B}/dsperate/pgo-fingerprint || bbfatal "DS PGO fingerprint mismatch"
    ds_review dsperate
}

do_compile() {
    export LC_ALL=C
    log=${T}/dsperate-engine.log
    cmake --build ${B}/dsperate --target dsperate_core --verbose --parallel ${@oe.utils.parallel_make(d, False) or 1} >"$log" 2>&1 || {
        tail -40 "$log"
        bbfatal "DSperate engine failed"
    }
    ds_review profile
    # The wrapper checks libdsperate_core.a at configure time. Trace the
    # final link so the actual plugin and runtime inputs can be checked.
    ds_cmake -S ${S} -B ${B}/lr -DCMAKE_PROJECT_INCLUDE=${B}/maps.cmake -DDSPERATE_BUILD=${B}/dsperate \
        -DCMAKE_SHARED_LINKER_FLAGS:STRING="${OECMAKE_CXX_LINK_FLAGS} -v -Wl,-t"
    ds_review lr
    log=${T}/dsperate-link.log
    cmake --build ${B}/lr --target dsperate_libretro --verbose --parallel ${@oe.utils.parallel_make(d, False) or 1} >"$log" 2>&1 || {
        tail -40 "$log"
        bbfatal "DSperate wrapper failed"
    }
    ds_review link
}
