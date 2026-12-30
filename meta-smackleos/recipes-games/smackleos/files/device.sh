#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
export USERDATA_PATH=$SDCARD/.userdata/rgrotate
export SMACKLEOS_PANEL=720x720 SMACKLEOS_SDL_PAD_A=0
export SDL_VIDEODRIVER=kmsdrm SDL_AUDIODRIVER=alsa SDL_RENDER_DRIVER=opengles2
EQ_SLAVE=rotatevol
HAS_PORTS=1
HAS_PORTMASTER=1
HAS_PORTKEYS=1
HAS_SMACKLEHOME=1
HAS_USBDRIVE=1

# Called inside rotate-session's private mount namespace. Close the FAT
# mount before accepting launches. Never run or source anything from it.
rotate_import() (
    [ ! -e /etc/rotate-internal ] || exit 0
    umask 077
    boot=$(mktemp -d /run/rotate-import.XXXXXXXX) || exit 1
    if ! mount -t vfat -o ro,nosuid,nodev,noexec,umask=077 /dev/mmcblk0p2 "$boot"; then
        rmdir "$boot"
        exit 1
    fi
    trap 'umount "$boot" && rmdir "$boot" || exit 1' EXIT
    python3 -IB /usr/lib/smackleos/rotate-import.py "$boot" "$BIOS_PATH" "$USERDATA_PATH"
)

# Apply the owner's provisioned preference once, before launch.sh reads
# boot.env. Later boots honor the saved launcher setting, including Off.
device_log() {
    if [ -f /etc/rotate-wifi-first-start ]; then
        if "$SMACKLEOS_DIR/smackleos.elf" --set wifi=1 &&
           grep -qx "WIFI='1'" "$USERDATA_PATH/boot.env"; then
            rm -f /etc/rotate-wifi-first-start
        else
            echo "rotate: Wi-Fi preference pending retry" >&2
            : > /run/rotate-session.storage-error
        fi
    elif ! "$SMACKLEOS_DIR/smackleos.elf" --rotate-boot; then
        # A full card should still reach the UI for file management.
        echo "rotate: settings or radio cache unavailable" >&2
        : > /run/rotate-session.storage-error
    fi
}

. "$SMACKLEOS_DIR/bt-alsa.sh"
device_resident() {
    # Watch the bond PCMs even when the first pairing happens mid-session.
    # Keep the speaker config usable if the card is full.
    export ROTATE_BT_SESSION=1
    if bt_write_asoundrc; then
        export ALSA_CONFIG_PATH=/usr/share/alsa/alsa.conf:$USERDATA_PATH/.asoundrc
    else
        : > /run/rotate-session.storage-error
    fi
}
device_radios() {
    if [ "$BLUETOOTH" = 1 ]; then
        ( /etc/init.d/bluetooth start && bt_reconnect ) &
    fi
    if [ "$WIFI" = 1 ] || [ -f /etc/rotate-wifi-first-start ]; then wifi_on; fi
}
