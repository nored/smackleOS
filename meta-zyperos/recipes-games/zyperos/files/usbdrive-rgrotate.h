/* SPDX-License-Identifier: GPL-3.0-or-later */
/* The RG Rotate's facts for plastron's usbdrive (its device.h). */
#define DEV_PART          "/dev/mmcblk0p4"
#define DEV_PART_STAT     "/sys/class/block/mmcblk0p4/stat"
#define DEV_GADGET        "/sys/kernel/config/usb_gadget/rotate"
#define DEV_VBUS_IN       "/sys/class/power_supply/aw32257-0/online"
#define DEV_TURNED        false
#define DEV_KEY_FN        BTN_MODE
#define DEV_PANEL_SCALED  1
#define DEV_CARD_SCRIPT   "/etc/init.d/rotate-games"
#define DEV_SERIAL        "acm.serial"
#define DEV_SESSION       "/run/rotate-session"
#define DEV_SLEEP_LOCK    "/run/rotate-recovery.lock"
#define DEV_POWER_HOLD_MS 1000
