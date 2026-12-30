SUMMARY = "Continuous ALSA playback for Rotate standalone games"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/COPYING.MIT;md5=3da9cfbcb788c80a0384361b4de20420"
COMPATIBLE_MACHINE = "^rg-rotate$"
SRC_URI = "file://rotate-port-audio.c file://rotate-port-audio-check.c file://rotate-dac.h"
S = "${WORKDIR}"
DEPENDS = "alsa-lib"
FILES:${PN} += "${libdir}/alsa-lib/libasound_module_pcm_rotateport.so"

do_compile() {
    ${CC} ${CFLAGS} -std=gnu11 -Wall -Wextra -DPIC -fPIC -shared \
        -o libasound_module_pcm_rotateport.so rotate-port-audio.c ${LDFLAGS} -pthread -lasound
    ${CC} ${CFLAGS} -std=gnu11 -Wall -Wextra -DPIC \
        -o port-audio-check rotate-port-audio-check.c ${LDFLAGS} -pthread -lasound
}

do_install() {
    install -Dm0755 libasound_module_pcm_rotateport.so \
        "${D}${libdir}/alsa-lib/libasound_module_pcm_rotateport.so"
}

SYSROOT_PREPROCESS_FUNCS += "rotate_stage_audio_check"
rotate_stage_audio_check() {
    install -Dm0755 "${B}/port-audio-check" "${SYSROOT_DESTDIR}/sysroot-only/rotate-port-audio/check"
}
