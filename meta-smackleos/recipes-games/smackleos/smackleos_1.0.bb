SUMMARY = "smackleOS launcher, a fork of ZyperOS with a native RG Rotate platform backend"
LICENSE = "GPL-3.0-only & OFL-1.1 & MIT"
LIC_FILES_CHKSUM = "file://LICENSE;md5=1ebbd3e34237af26da5dc08a4e440464"
# After smackle-brand.py and smackle-art.py, which know the old names
SMACKLE_RENAME_IN = "do_configure"
require rotate-app.inc
RDEPENDS:${PN}:append = " tzdata"
SRC_URI += "file://rotate-rtc.patch"
SRC_URI += "file://rotate-sleep.h file://rotate-media-sleep.patch"
inherit python3native
SRC_URI += "file://rotate-routes.patch file://rotate-routes.tsv"
DEPENDS += "virtual/libgles2 libsdl2-image libsdl2-ttf sqlite3 wpa-supplicant dbus ffmpeg"
SRC_URI += "file://zyperos-ui-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar"
SRC_URI += "file://zyperos-shelves-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar"
SRC_URI += "file://zyperos-helpers-22d0ad57ac97797904abb437bc1980e31f6f6fd1.tar \
            file://rotate-helpers.patch;patchdir=../zyperos-helpers file://rotate-overlay-input.patch;patchdir=../zyperos-helpers \
            file://rotate-port-display.patch;patchdir=../zyperos-helpers \
            file://rotate-exit.patch;patchdir=../zyperos-helpers file://rotate-exit.sh \
            file://rotate-port-storage.patch;patchdir=../zyperos-helpers file://rotate-port-check \
            file://rotate-ports-ext4.patch;patchdir=../zyperos-helpers \
            file://rotate-vmu.patch;patchdir=../zyperos-helpers file://rotate-vmu.py \
            file://rotate-battery.h file://device.sh file://portmaster.txt file://pkdev_rgrotate.c file://rgrotate_levels.h"
SRC_URI += "file://rotate-wifi.patch file://rotate-shutdown.patch file://rotate-tour-power.patch file://rotate-zones.patch file://rotate-pico.patch file://rgrotate.c file://rgrotate.mk file://rgrotate_profile.c"
SRC_URI += "file://rotate-home.patch;patchdir=../zyperos-helpers file://rotate-home.h file://rotate-input-check.c file://rotate-nav.h"
SRC_URI += "file://rotate-settings.patch file://rotate-library.patch"
SRC_URI += "file://rotate-ipc-client.patch"
SRC_URI += "file://rotate-bt.patch;patchdir=../zyperos-helpers file://rotate-bt-menu.patch"
SRC_URI += "file://rotate-bt-check.c"
SRC_URI += "file://rotate-ssh.h file://rotate-ssh.patch file://rotate-port-ssh.patch;patchdir=../zyperos-helpers"
SRC_URI += "file://rotate-first.patch;patchdir=../zyperos-helpers file://rotate-import.py"
SRC_URI += "file://rotate-awake.h file://rotate-sleep-notice.h file://rotate-sleep-notice.patch \
            file://rotate-port-plane.patch;patchdir=../zyperos-helpers \
            file://rotate-port-notice.patch;patchdir=../zyperos-helpers"
SRC_URI += "file://rotate-owner-client.patch file://rotate-owner-port.patch;patchdir=../zyperos-helpers"
SRC_URI += "file://rotate-owner-home.patch;patchdir=../zyperos-helpers"
SRC_URI += "file://rotate-autosave.h file://rotate-snapshot-client.patch"
SRC_URI += "file://rotate-snapshot-pico.patch;patchdir=../zyperos-helpers"
SRC_URI += "file://rotate-segacd.patch"
SRC_URI += "file://rotate-opera.patch"
SRC_URI += "file://rotate-port-sleep.patch;patchdir=../zyperos-helpers"
SRC_URI += "file://rotate-dac.c file://rotate-dac.patch file://rotate-dac-port.patch;patchdir=../zyperos-helpers"
SRC_URI += "file://rotate-port-audio.patch;patchdir=../zyperos-helpers"
SRC_URI += "file://rotate-port-order.h file://rotate-port-order.patch;patchdir=../zyperos-helpers"
SRC_URI += "file://rotate-timing.h file://rotate-timing-check.h file://rotate-timing.txt file://rotate-timing.patch"
SRC_URI += "file://rotate-shape.patch"
SRC_URI += "file://rotate-flash-drive.patch"
SRC_URI += "file://rotate-cable.patch"
SRC_URI += "file://rotate-developer.patch"
SRC_URI += "file://rotate-port-unmount.patch;patchdir=../zyperos-helpers"
SRC_URI += "file://rotate-port-lock.patch;patchdir=../zyperos-helpers"
SRC_URI += "file://pokedaisy.txt file://pokedaisy.patch"
# pokedaisy-icon.py draws the two pictures
SRC_URI += "file://pokedaisy-shelf.patch file://POKEDAISY.png file://POKEDAISY-still.png"
# After every other launcher patch
SRC_URI += "file://smackle-name.patch file://smackle-brand.py file://smackle-art.patch file://smackle-art.py file://smackle"
FILES:${PN} += "${libexecdir}/rotate/dac"
PACKAGES =+ "${PN}-input-check"
FILES:${PN}-input-check = "${libexecdir}/rotate/input-check ${libexecdir}/rotate/bt-check"
RDEPENDS:${PN} += "rotate-usbdrive smackle-meshnet diatom rotate-ports rotate-port-audio smackleos-eq rotate-gauge bash curl ca-certificates python3-core openbor flycast util-linux-setsid bluealsa bluealsa-aplay bluez5 util-linux-flock smackleos-init smackleos-cableid hostapd busybox syncthing"
do_configure:append() {
    install -m0644 ${WORKDIR}/rotate-timing.h ${WORKDIR}/rotate-timing-check.h ${S}/src/
    install -m0644 ${WORKDIR}/rotate-sleep.h ${S}/src/mp4d/
    install -m0644 ${WORKDIR}/rotate-autosave.h ${S}/src/
    cp -R ${WORKDIR}/zyperos-helpers/tools/. ${S}/tools/
    install -m 0644 ${WORKDIR}/zyperos-ui/tools/btplayer.c ${S}/tools/
    cp -R ${WORKDIR}/zyperos-helpers/res/. ${S}/res/
    install -m0644 ${WORKDIR}/rotate-timing.txt ${WORKDIR}/pokedaisy.txt ${S}/res/strings/
    install -d ${S}/sd
    cp -R ${WORKDIR}/zyperos-helpers/sd/. ${S}/sd/
    # OE ships the DRM UAPI under libdrm instead of drm.
    sed -i -e 's@<drm/drm.h>@<libdrm/drm.h>@' -e 's@<drm/drm_mode.h>@<libdrm/drm_mode.h>@' tools/portkeys.c
    install -m 0644 ${WORKDIR}/pkdev_rgrotate.c tools/
    install -m 0644 ${WORKDIR}/rotate-port-order.h ${WORKDIR}/rotate-home.h ${WORKDIR}/rotate-input-check.c tools/
    install -m 0644 ${WORKDIR}/rotate-bt-check.c ${WORKDIR}/rotate-dac.c tools/
    install -m 0644 ${WORKDIR}/rotate-ssh.h src/
    install -m 0644 ${WORKDIR}/rotate-battery.h ${WORKDIR}/rgrotate_levels.h src/device/
    install -m 0644 ${WORKDIR}/rotate-awake.h ${WORKDIR}/rotate-sleep-notice.h src/device/
    install -m 0644 ${WORKDIR}/rgrotate.mk config/device/
    install -m 0644 ${WORKDIR}/rotate-nav.h src/device/
    install -m 0644 ${WORKDIR}/rgrotate.c ${WORKDIR}/rgrotate_profile.c src/device/
    grep -qx rgrotate config/handhelds || printf '\nrgrotate\n' >> config/handhelds
    ${PYTHON} tools/handhelds.py header > src/device/handhelds.h
    # Reads the texts and web pages of this tree and of the pinned web pages
    ${PYTHON} ${WORKDIR}/smackle-brand.py ${S}
    ${PYTHON} ${WORKDIR}/smackle-brand.py ${WORKDIR}/zyperos-ui
    ${PYTHON} ${WORKDIR}/smackle-art.py ${WORKDIR}/smackle ${S} ${WORKDIR}/zyperos-ui
    ${PYTHON} ${SMACKLE_RENAME_TOOL} ${S} ${WORKDIR}/zyperos-ui
    printf '#define SMACKLE_VERSION "%s"\n' '${DISTRO_VERSION}' > src/smackle-version.h
    ${PYTHON} tools/i18n.py
    cp res/web/i18n/*.js ${WORKDIR}/zyperos-ui/res/web/i18n/
}
# Pinned ZyperOS Makefile version. Also keys the saved-library format.
ROTATE_UI_VERSION = "1.1.2-rotate"
do_compile() {
    # Writes the header for the ScreenScraper developer login, empty here. The
    # makefile has no file rule for it, so it must exist before the objects.
    oe_runmake -f mk/cross.mk DEVICE=rgrotate creds
    oe_runmake -f mk/cross.mk DEVICE=rgrotate VERSION=${ROTATE_UI_VERSION} MCPU= \
        SYSROOT="${RECIPE_SYSROOT}" CC="${CC} ${CFLAGS} -I${STAGING_INCDIR}/libdrm" \
        LDFLAGS="${LDFLAGS} -Wl,-rpath-link,${STAGING_LIBDIR}" \
        LDLIBS="-lSDL2 -lSDL2_image -lSDL2_ttf -lsqlite3 -lz -llzma -lasound -lpthread -ldrm ${STAGING_LIBDIR}/libwpa_client.a -lm" \
        build/smackleos.elf build/portroot build/portkeys build/smacklehome build/p8fx.so build/p2d \
        build/mp4d build/btplayer
    # Use the same input engine, board profile and overlay state machine.
    # Discard the unrelated database, mixer and UI functions from pkkeys.c.
    ${CC} ${CFLAGS} -std=gnu11 -ffunction-sections -fdata-sections \
        -Isrc -Idiatom/src -Idiatom/include -Idiatom/port \
        ${LDFLAGS} -Wl,--gc-sections -o build/rotate-input-check \
        tools/rotate-input-check.c tools/pkkeys.c src/device/rgrotate_profile.c \
        src/inengine.c src/stickpad.c src/menubutton.c -lm
    ${CC} ${CFLAGS} -std=gnu11 -ffunction-sections -fdata-sections -Isrc \
        ${LDFLAGS} -Wl,--gc-sections -o build/rotate-bt-check tools/rotate-bt-check.c
    ${CC} ${CFLAGS} -std=gnu11 -Wall -Wextra -Werror -Isrc \
        ${LDFLAGS} -o build/rotate-dac tools/rotate-dac.c -lasound
}
do_install() {
    app=${D}${APPDIR}
    install -Dm0755 build/rotate-input-check ${D}${libexecdir}/rotate/input-check
    install -Dm0755 build/rotate-dac ${D}${libexecdir}/rotate/dac
    install -Dm0755 build/rotate-bt-check ${D}${libexecdir}/rotate/bt-check
    install -Dm0644 ${WORKDIR}/rotate-routes.tsv ${D}${datadir}/rotate/routes.tsv
    install -Dm0755 build/smackleos.elf $app/smackleos.elf
    install -Dm0755 build/portroot ${D}${libdir}/smackleos/portroot
    install -m0755 build/mp4d build/btplayer $app/
    install -m0644 ${WORKDIR}/rotate-vmu.py ${WORKDIR}/rotate-import.py ${D}${libdir}/smackleos/
    install -Dm0755 ${WORKDIR}/rotate-port-check ${D}${sbindir}/rotate-port-check
    printf '%s\n' '${ROTATE_UI_VERSION}' > $app/VERSION
    # The launcher and its settings stay on the root. rotate-games adds the
    # games partition. No inactive root or upstream update agent.
    install -d ${D}${sysconfdir}/smackleos
    printf '%s\n' 'version ${ROTATE_UI_VERSION}' 'update 0' 'device rgrotate' \
        'table gpt' 'part-boot 2' 'part-root-a 3' 'has hostapd syncthing usbdrive meshnet' > ${D}${sysconfdir}/smackleos/system
    install -m0755 build/smacklehome build/portkeys build/p2d sd/smackleos/launch.sh $app/
    install -m0644 ${WORKDIR}/rotate-exit.sh ${WORKDIR}/device.sh sd/smackleos/eq-port.sh sd/smackleos/bt-alsa.sh $app/
    install -Dm0755 sd/smackleos/OpenBOR.sh $app/openbor/OpenBOR.sh
    install -Dm0755 sd/smackleos/PICO-8.sh $app/pico8/PICO-8.sh
    install -Dm0755 sd/smackleos/PICO-8-wget.sh $app/pico8/bin/wget
    install -m0755 build/p8fx.so $app/pico8/
    install -Dm0644 ${WORKDIR}/portmaster.txt $app/portmaster/device.txt
    install -m0644 res/portmaster/*.txt res/portmaster/*.py $app/portmaster/
    art=${WORKDIR}/zyperos-shelves/design
    for name in cover-light cover-dark icon; do
        install -m0644 "$art/systems/original/utility/portmaster-$name.png" "$app/portmaster/$name.png"
        install -m0644 "$art/illustrations/pico8/$name.png" "$app/pico8/$name.png"
    done
    install -m 0644 config/systems.cfg config/coreopts-show.cfg design/fonts/*.ttf design/fonts/*.otf $app/
    install -d $app/system-icons $app/res/tour $app/res/loading
    install -m 0644 design/systems/system-icons/*.png $app/system-icons/
    install -m 0644 ${WORKDIR}/POKEDAISY.png ${WORKDIR}/POKEDAISY-still.png $app/system-icons/
    install -m 0644 design/illustrations/tour/*.png $app/res/tour/
    install -m 0644 design/illustrations/loading/smackle-*.png $app/res/loading/
    install -m 0644 design/illustrations/singles.png $app/
    install -m 0644 design/brand/smackle-photo.png $app/smackle.png
    ui=${WORKDIR}/zyperos-ui
    install -m 0644 "$ui/res/ssl/cacert.pem" "$app/"
    for sub in design/sounds res/web res/shaderdemo; do
        dest=$app/res/$(basename "$sub")
        install -d "$dest"
        cp -R --no-preserve=ownership "$ui/$sub/." "$dest/"
    done
    for sub in web web/play; do
        install -m 0644 design/fonts/menu.ttf design/fonts/title.ttf "$app/res/$sub/"
    done
    install -m 0644 "$ui/res/web/smackle.svg" "$app/res/web/play/"
    lic=${D}${datadir}/licenses/smackleos
    install -d $lic
    install -m 0644 LICENSE NOTICE TRADEMARK.md THIRD-PARTY-LICENSES.md LICENSES/*.txt design/fonts/OFL*.txt $lic/
}
FILES:${PN} += "${datadir}/licenses/smackleos ${libdir}/smackleos/portroot ${libdir}/smackleos/rotate-vmu.py ${libdir}/smackleos/rotate-import.py"
do_install:append() {
    install -Dm0644 config/prboom.cfg ${D}/mnt/SDCARD/Bios/prboom/prboom.cfg
}
FILES:${PN} += "/mnt/SDCARD/Bios/prboom"
FILES:${PN} += "${datadir}/rotate/routes.tsv"
