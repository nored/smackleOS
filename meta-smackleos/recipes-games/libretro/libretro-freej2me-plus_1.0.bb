# smackleOS mk/build-freej2me.sh
CORE_ID = "freej2me_plus"
LICENSE = "GPL-3.0-only & GPL-2.0-with-classpath-exception & BitstreamVera"
LIC_FILES_CHKSUM = "file://${WORKDIR}/freej2me_plus.notice;md5=bf879f608cbd4c41035a4864b6e06615"
CORE_REPO = "TASEmulators/freej2me-plus"
SRCREV = "bdd5edc75b3a83f92496b9aa0bf8ceded2538930"
SRC_URI[sha256sum] = "6be5365d26e93d91514627fb28370e478765de131362eeb282429370dea9ef08"
CORE_SUBDIR = "src/libretro"
CORE_MAKE = "platform=unix"
require rotate-archive.inc
require rotate-core-imports.inc
CORE_LICENSES = "LICENSE"
LICENSE:append = " & BSD-3-Clause & MIT"
FILESEXTRAPATHS:prepend := "/work/sources:"
J2ME_TESTS = "${WORKDIR}/zyperos-j2me-tests"
LIC_FILES_CHKSUM:append = " file://LICENSE;md5=768ee3e03623da01ee1f18abc086cc39 \
    file://src/org/objectweb/asm/ClassReader.java;beginline=1;endline=29;md5=9955e67fe88818429df27d91de939663 \
    file://${J2ME_TESTS}/LICENSE;md5=1ebbd3e34237af26da5dc08a4e440464 \
    file://${J2ME_TESTS}/diatom/src/libretro.h;beginline=10;endline=27;md5=9e3866076cdb881c8bec21d5743095e6 \
    file://${WORKDIR}/dejavu-fonts-ttf-2.37/LICENSE;md5=449b2c30bfe5fa897fe87b8b70b16cfa \
    file://${WORKDIR}/jdk-21.0.13+9/legal/java.base/LICENSE;md5=3e0b59f8fac05c3c03d4a26bbda13f8f \
    file://${WORKDIR}/jdk-21.0.13+9/legal/java.base/ASSEMBLY_EXCEPTION;md5=d54e5b1b11ce92d8abc22e8e756f54bd \
    file://${WORKDIR}/jdk-21.0.13+9/NOTICE;md5=0118abc27c1406bf05d7617cc4db30c9 \
    file://${WORKDIR}/apache-ant-1.10.15/LICENSE;md5=7cd02ed04f28a0d9ca0e13d9431b8367"
SRC_URI += "file://freej2me-plus-rumble.patch"
SRC_URI += "file://freej2me-plus-busybox-tar.patch"
SRC_URI += "file://freej2me-plus-close-pipes.patch"
SRC_URI += "file://freej2me-plus-key-repeat.patch"
SRC_URI += "file://freej2me-plus-ended-sounds.patch"
# The upstream jlink runtime and build JDK both target Linux ARM64.
COMPATIBLE_HOST = "aarch64.*-linux.*"
inherit python3native
DEPENDS += "tar-native gzip-native"
RDEPENDS:${PN} += "alsa-lib coreutils diffutils tar gzip"
SRC_URI += "file://rotate-freej2me-process.patch file://rotate-j2me-verify.py file://rotate-j2me-check \
            file://zyperos-j2me-tests-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar"
SRC_URI += "https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13%2B9/OpenJDK21U-jdk_aarch64_linux_hotspot_21.0.13_9.tar.gz;name=jdk \
            https://archive.apache.org/dist/ant/binaries/apache-ant-1.10.15-bin.tar.gz;name=ant \
            https://github.com/dejavu-fonts/dejavu-fonts/releases/download/version_2_37/dejavu-fonts-ttf-2.37.tar.bz2;name=font \
            file://normalize-jar.py"
SRC_URI[jdk.sha256sum] = "e3522e707fc7dbe2a72c30746b1e7068301a0213ecd213d4491f35a14eb55578"
SRC_URI[ant.sha256sum] = "71334d7e5d98cfe53d6c429a648a5021137a967378667306c5f613dff5180506"
SRC_URI[font.sha256sum] = "fa9ca4d13871dd122f61258a80d01751d603b4d3ee14095d65453b4e846e17d7"
# The helper checks both tree digests pinned in mk/build-freej2me.sh.
J2ME_RUNTIME_SHA = "73dc97a543d942b4ad40f569e41d82e2bbb85011c459ae9f51a46fab172b4e23"
do_compile[cleandirs] = "${T}/runtime ${T}/kp ${T}/java-home"
do_compile:prepend() {
    test "${BUILD_ARCH}" = aarch64 || bbfatal "ARM64 JDK required by jlink"
    printf '#define ROTATE_RUNTIME_PIN "%s"\n' "${J2ME_RUNTIME_SHA}" > "${S}/src/libretro/rotate-runtime-pin.h"
    rm -f "${S}/src/libretro/bundled_jre.o"
    rm -rf "${S}/build"
}
do_compile:append() {
    cd "${S}"
    export HOME="${T}/java-home" LC_ALL=C
    unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS CLASSPATH
    export JAVA_HOME="${WORKDIR}/jdk-21.0.13+9" TZ=UTC
    export PATH="$JAVA_HOME/bin:${WORKDIR}/apache-ant-1.10.15/bin:$PATH"
    ant -nouserlib -noinput build-runtime -Dsource.version=8 -Dtarget.version=8 \
        -Dplatform=linux-arm64 -Druntime.jdk.home="$JAVA_HOME"
    jar=build/freej2me_plus-lr.jar
    rt=build/freej2me_plus_runtime_linux-arm64.tar.gz
    ${PYTHON} ${WORKDIR}/normalize-jar.py "$jar"
    mkdir -p ${T}/runtime
    tar -C ${T}/runtime -xzf "$rt"
    jre=${T}/runtime/freej2me_plus_runtime/linux-arm64
    install -m0644 "$jar" "$jre/bin/"
    fonts=${WORKDIR}/dejavu-fonts-ttf-2.37
    install -Dm0644 "$fonts/ttf/DejaVuSans.ttf" "$jre/lib/fonts/DejaVuSans.ttf"
    install -m0644 "$fonts/LICENSE" "$jre/lib/fonts/LICENSE-DejaVu"
    printf '%s\n' '# FreeJ2ME-Plus on plastron, which has no fontconfig (mk/build-freej2me.sh)' \
        'version=1' 'allfonts.latin-1=DejaVu Sans' 'sequence.allfonts=latin-1' \
        'filename.DejaVu_Sans=$JRE_LIB_FONTS/DejaVuSans.ttf' > "$jre/lib/fontconfig.properties"
    tar -C ${T}/runtime --mtime="@${SOURCE_DATE_EPOCH}" --sort=name --owner=0 --group=0 \
        --numeric-owner -cf ${T}/jre.tar freej2me_plus_runtime
    gzip -n -c ${T}/jre.tar > "$rt"
    "${PYTHON}" "${WORKDIR}/rotate-j2me-verify.py" "${S}/build"

    # Pinned MIDlet and the same tap / hold checks that upstream runs.
    javac -nowarn --release 8 -Xlint:-options -cp "$jar" -d "${T}/kp" \
        "${J2ME_TESTS}/tools/freej2me-repeat-check/KeyProbe.java"
    printf '%s\n' 'MIDlet-1: KeyProbe, , KeyProbe' 'MIDlet-Name: KeyProbe' 'MIDlet-Vendor: smackleOS' \
        'MIDlet-Version: 1.0' 'MicroEdition-Profile: MIDP-2.0' 'MicroEdition-Configuration: CLDC-1.1' > "${T}/manifest"
    jar cfm "${T}/KeyProbe.jar" "${T}/manifest" -C "${T}/kp" .
    "${PYTHON}" "${WORKDIR}/normalize-jar.py" "${T}/KeyProbe.jar"
    ${CC} ${CFLAGS} -std=gnu11 -O1 -Wall -Wextra -Werror -I"${J2ME_TESTS}/diatom/src" \
        ${LDFLAGS} -o "${T}/check" "${J2ME_TESTS}/tools/freej2me-repeat-check.c" -ldl
}
do_install:append() {
    doc="${D}${datadir}/licenses/${PN}"
    sed -n '1,29p' "${S}/src/org/objectweb/asm/ClassReader.java" > "$doc/ASM"
    sed -n '10,27p' "${J2ME_TESTS}/diatom/src/libretro.h" > "$doc/libretro"
    install -m0644 "${WORKDIR}/jdk-21.0.13+9/NOTICE" "$doc/Temurin-NOTICE"
    install -Dm0755 "${WORKDIR}/rotate-j2me-check" "${D}${bindir}/rotate-j2me-check"
    install -Dm0755 "${T}/check" "${D}${libexecdir}/rotate/j2me/check"
    install -m0644 "${T}/KeyProbe.jar" "${D}${libexecdir}/rotate/j2me/"
    dest="${D}/mnt/SDCARD/Bios"
    install -d "$dest"
    install -m0644 ${S}/build/freej2me_plus-lr.jar ${S}/build/freej2me_plus_runtime_linux-arm64.tar.gz "$dest/"
}
FILES:${PN} += "/mnt/SDCARD/Bios/freej2me_plus* ${libexecdir}/rotate/j2me"
