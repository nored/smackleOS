SUMMARY = "UMS512 kernel for the RG Rotate"
LICENSE = "GPL-2.0-only"
LIC_FILES_CHKSUM = "file://COPYING;md5=6bc538ed5bd9a7fc9398086aedcd7e46"

inherit kernel
COMPATIBLE_MACHINE = "^rg-rotate$"
LINUX_VERSION = "7.1.0-rc1"
PV = "7.1.0+rc1"
KERNEL_LOCALVERSION = ""
DEPENDS += "dtc-native libgcc openssl-native elfutils-native util-linux-native xz-native"
KERNEL_CC:append = " ${TOOLCHAIN_OPTIONS}"
KERNEL_LD:append = " ${TOOLCHAIN_OPTIONS}"

# The runner exports the pinned Git object without using macOS working files.
KERNEL_COMMIT = "464b3e7bf45bb300e190339977abba36c8078e1f"
FILESEXTRAPATHS:prepend := "/work/sources:${THISDIR}/../../recipes-core/rotate/files:"
SRC_URI = "file://linux-${KERNEL_COMMIT}.tar file://rotate-memory.patch file://rotate-pwm-levels.patch file://rotate-drm-sleep.patch file://rotate-vbc-profile.patch file://rotate-led-sleep.patch file://rotate-audio-pcm.patch file://rotate-audio-sleep.patch"
SRC_URI += "file://rotate-pcm-recovery.patch file://rotate-agdsp-recovery.patch file://rotate-fast-recovery.patch"
SRC_URI += "file://rotate-dpu-flip.patch"
SRC_URI += "file://rotate-stock-vbc.patch file://rotate-audcp-start.patch"
SRC_URI += "file://rotate-wake.patch file://rotate-usb-sleep.patch file://rotate-clock-probe.patch"
SRC_URI += "file://rotate-keyin0.patch file://rotate-check-keys"
SRC_URI += "file://rotate-vibra-sleep.patch"
SRC_URI += "file://rotate-pm-sipc.patch"
SRC_URI += "file://rotate-charge.patch file://rotate-fgu-clock.patch file://rotate-usb-dma.patch"
SRC_URI += "file://rotate-dvfs-policy.patch"
SRC_URI += "file://rotate-wifi-scan.patch file://rotate-wifi-ipv4.patch file://rotate-wifi-random.patch"
SRC_URI += "file://rotate-wcn-irq.patch file://rotate-wcn-retry.patch file://rotate-wcn-timeout.patch"
SRC_URI += "file://rotate-cpu-idle.patch"
SRC_URI += "file://rotate-host-sleep.patch file://rotate-vbus-state.patch"
SRC_URI += "file://rotate-dsi-power.patch"
SRC_URI += "file://rotate-wifi-sleep.patch file://rotate-bt-off.patch file://rotate-iommu-sleep.patch"
SRC_URI += "file://rotate-dpu-clocks.patch file://rotate-usb-idle.patch"
SRC_URI += "file://rotate-wifi-ap.patch file://rotate-wifi-sae.patch"
SRC_URI += "file://rotate-usb-tx.patch file://rotate-sdhci-late.patch file://rotate-codec-gain.patch file://rotate-fast-suspend.patch file://rotate-dma-order.patch file://rotate-usb-queue.patch"
SRC_URI += "file://rotate-wifi-off.patch file://rotate-lid-lock.patch"
SRC_URI += "file://rotate-domain-clocks.patch file://rotate-typec-role.patch file://rotate-drm-flips.patch file://rotate-reset-reason.patch"
SRC_URI += "file://rotate-logo.h"
S = "${WORKDIR}/linux"

# fbcon centres its logo. Cut the shared picture around the panel's middle so
# U-Boot, the kernel and rotate-splash all draw it at the same place.
python rotate_kernel_logo() {
    import re
    text = open(d.expand("${WORKDIR}/rotate-logo.h")).read()
    num = {k: int(v) for k, v in re.findall(r"(rotate_\w+) = (\d+)", text)}
    def mask(name):
        body = re.search(name + r"\[\] = \{(.*?)\};", text, re.S)[1]
        rle = [int(v) for v in body.replace(",", " ").split()]
        return [v for n, v in zip(rle[::2], rle[1::2]) for _ in range(n)]
    edge, wide, high = 720, 360, 320
    left, top = (edge - wide) // 2, (edge - high) // 2
    pix = [0] * (wide * high)
    def draw(cover, x, y, w, level):
        for i, v in enumerate(cover):
            # pnmtologo takes at most 224 colours.
            grey = v * level // 255 & ~3
            if grey:
                px, py = x + i % w - left, y + i // w - top
                if not (0 <= px < wide and 0 <= py < high):
                    bb.fatal("Boot picture leaves the kernel logo")
                pix[py * wide + px] = grey
    draw(mask("rotate_word"), num["rotate_word_x"], num["rotate_word_y"], num["rotate_word_w"], 235)
    spots = re.search(r"rotate_dot_at.*?= \{(.*?)\};", text, re.S)[1]
    for x, y in re.findall(r"\{(\d+), (\d+)\}", spots):
        draw(mask("rotate_dot"), int(x), int(y), num["rotate_dot_w"], 70)
    with open(d.expand("${S}/drivers/video/logo/logo_linux_clut224.ppm"), "w") as out:
        out.write("P3\n%d %d\n255\n" % (wide, high))
        out.writelines("%d %d %d\n" % (v, v, v) for v in pix)
}
do_configure[prefuncs] += "rotate_kernel_logo rotate_quiet_audio"

# The vendor sound driver reports every step of every sound. That pushed all
# else out of the record that survives a crash. Errors and warnings stay. For
# the rest: echo 'file sound/soc/sprd/* +p' > /sys/kernel/debug/dynamic_debug/control
rotate_quiet_audio() {
    find ${S}/sound/soc/sprd -name '*.[ch]' -exec sed -i 's/\bpr_info\b/pr_debug/g' {} +
    if grep -rqw pr_info ${S}/sound/soc/sprd; then bbfatal "Sound messages left at info level"; fi
}
do_configure:prepend() {
    install -m 0644 ${S}/arch/arm64/configs/ums512_defconfig ${B}/.config
    # portkeys uses /dev/uinput for its temporary pad and keyboard.
    # BlueZ controllers use UHID. PortMaster runtime images can use XZ/Zstd.
    ${S}/scripts/config --file ${B}/.config \
        --set-val PANIC_TIMEOUT 5 \
        --disable RAID6_PQ_BENCHMARK --enable LOGO --disable LOGO_LINUX_MONO --disable LOGO_LINUX_VGA16 --enable LOGO_LINUX_CLUT224 \
        --disable FW_LOADER_USER_HELPER_FALLBACK --enable PM_DEBUG --enable PM_SLEEP_DEBUG \
        --enable MODULES --module SC23XX_SDIO --module SC23XX_SIPC --enable INET --enable INET_DIAG --enable INET_TCP_DIAG --enable INET_DIAG_DESTROY --enable PACKET --enable IPV6 --enable NLS_UTF8 \
        --enable USB_MUSB_DUAL_ROLE --enable USB_NET_RNDIS_HOST --enable USB_CONFIGFS_MASS_STORAGE --enable EXFAT_FS --enable USB_HID --enable HID_GENERIC --module SND_USB_AUDIO \
        --enable INPUT_JOYSTICK --module JOYSTICK_XPAD --enable JOYSTICK_XPAD_FF --enable JOYSTICK_XPAD_LEDS \
        --module HID_PLAYSTATION --enable PLAYSTATION_FF --module HID_SONY --enable SONY_FF \
        --module HID_NINTENDO --enable NINTENDO_FF --module BT_HIDP \
        --enable DRM_PANFROST --enable DRM_SPRD --enable DRM_PANEL_GENERIC_DSI \
        --enable BACKLIGHT_PWM --enable PWM_SPRD --enable MAGIC_SYSRQ --enable PID_NS --enable SYSVIPC \
        --enable SND_PROC_FS --enable SND_VERBOSE_PROCFS \
        --enable CGROUPS --enable SUSPEND --enable HOTPLUG_CPU --enable CPU_IDLE --enable ARM_PSCI_CPUIDLE \
        --enable SPRD_COMMON_CLK --enable SPRD_UMS512_CLK --enable SPRD_PM_DOMAINS \
        --enable GPIO_SPRD --enable GPIO_PMIC_EIC_SPRD --enable SPRD_TIMER --enable GPIO_EIC_SPRD --enable PINCTRL_SPRD_UMS512 \
        --enable USB_MUSB_HDRC --enable USB_MUSB_SPRD --enable CONFIGFS_FS --enable USB_CONFIGFS --enable USB_CONFIGFS_ACM --enable USB_CONFIGFS_NCM --disable USB_G_SERIAL --disable MUSB_PIO_ONLY --disable U_SERIAL_CONSOLE \
        --enable UNIX --enable FILE_LOCKING --enable INOTIFY_USER --enable CFG80211_DEFAULT_PS --enable WATCHDOG_SYSFS --enable INPUT_UINPUT --enable UHID --enable HIDRAW \
        --enable TMPFS_XATTR --enable OVERLAY_FS --enable SQUASHFS_ZLIB --enable SQUASHFS_LZ4 --enable SQUASHFS_XZ --enable SQUASHFS_ZSTD
}

# Check the resolved configuration before compiling the kernel.
do_configure:append() {
    # The fallback waits 60 s for a missing file and holds umhelper_sem, which
    # blocks every suspend meanwhile. Goodix asks for a file this panel lacks.
    grep -Fxq '# CONFIG_FW_LOADER_USER_HELPER_FALLBACK is not set' ${B}/.config || bbfatal "The firmware fallback blocks suspend after boot"
    # pm_test runs a suspend up to one stage without entering low power
    # Btrfs selects RAID6. Its speed test costs 0.6 s of every start.
    grep -Fxq '# CONFIG_RAID6_PQ_BENCHMARK is not set' ${B}/.config || bbfatal "RAID6 benchmark delays the start"
    grep -qx "CONFIG_LOGO_LINUX_CLUT224=y" ${B}/.config || bbfatal "Missing boot picture"
    grep -qx "CONFIG_NULL_TTY=y" ${B}/.config || bbfatal "Missing the console that keeps boot text off the screen"
    grep -qx "CONFIG_PM_SLEEP_DEBUG=y" ${B}/.config || bbfatal "Missing pm_test for the suspend checks"
    grep -qx "CONFIG_PANIC_TIMEOUT=5" ${B}/.config || bbfatal "Expected a five-second panic restart on both boot paths"
    grep -qx "CONFIG_DYNAMIC_DEBUG=y" ${B}/.config || bbfatal "Sound messages could not be turned on"
    grep -Fxq '# CONFIG_FTRACE is not set' ${B}/.config || bbfatal "Tracing adds 7 MB to a kernel with 9 MB of room"
    grep -qx "CONFIG_MAGIC_SYSRQ=y" ${B}/.config || bbfatal "Launcher restart and watchdog diagnostics need SysRq"
    grep -qx "CONFIG_CGROUPS=y" ${B}/.config || bbfatal "Standalone suspend requires the v2 freezer"
    grep -qx "CONFIG_PID_NS=y" ${B}/.config || bbfatal "Missing procfs session IDs for shutdown"
    grep -qx "CONFIG_ARM64_4K_PAGES=y" ${B}/.config || bbfatal "Flycast requires the pinned 4 KiB page size"
    grep -qx "CONFIG_SND_PROC_FS=y" ${B}/.config || bbfatal "Missing ALSA procfs parameters"
    for opt in RELOCATABLE POWER_RESET_SC27XX MFD_SC27XX_PMIC SPI_SPRD_ADI BLK_DEV_INITRD RD_GZIP EFI_PARTITION DEVTMPFS PSTORE PSTORE_RAM PSTORE_CONSOLE MMC_SDHCI_SPRD EXT4_FS DRM_SPRD SPRD_WATCHDOG SC27XX_WATCHDOG WATCHDOG_SYSFS RFKILL CFG80211 CFG80211_DEFAULT_PS UNISOC_WCN_BSP SC2355 SDIOHAL WCN_SLP VFAT_FS SUSPEND PM_SLEEP KEYBOARD_GPIO INPUT_EVDEV UNIX FILE_LOCKING INOTIFY_USER EVENTFD RTC_DRV_SC27XX NAMESPACES TMPFS MEMFD_CREATE \
            MODULES ARCH_SPRD MMC_BLOCK REGULATOR_SC2730 NVMEM_SC27XX_EFUSE FW_LOADER PROC_FS SYSFS NET INET INET_DIAG INET_TCP_DIAG INET_DIAG_DESTROY PACKET IPV6 UNIX98_PTYS \
            PHY_SPRD_USB2 TYPEC TYPEC_TCPM TYPEC_SC27XX_PD USB_ROLE_SWITCH USB_MUSB_DUAL_ROLE USB_U_SERIAL USB_F_ACM CONFIGFS_FS USB_CONFIGFS USB_CONFIGFS_ACM USB_CONFIGFS_NCM USB_F_NCM \
            USB_STORAGE BLK_DEV_SD SCSI NLS_CODEPAGE_437 NLS_ISO8859_1 NLS_UTF8 EXFAT_FS USB_F_MASS_STORAGE USB_USBNET USB_NET_CDC_NCM USB_NET_CDCETHER USB_NET_RNDIS_HOST \
            BT HID HID_GENERIC USB_HID INPUT_JOYSTICK INPUT_FF_MEMLESS JOYSTICK_XPAD_FF JOYSTICK_XPAD_LEDS PLAYSTATION_FF SONY_FF NINTENDO_FF \
            KCMP DRM_PANFROST DRM_PANEL_GENERIC_DSI BACKLIGHT_PWM PWM_SPRD PM_DEVFREQ DEVFREQ_GOV_SIMPLE_ONDEMAND \
            SPRD_COMMON_CLK SPRD_UMS512_CLK SPRD_PM_DOMAINS PM_GENERIC_DOMAINS \
            GPIO_SPRD GPIO_PMIC_EIC_SPRD SPRD_TIMER GPIO_EIC_SPRD PINCTRL_SPRD_UMS512 \
            ARM_PSCI_FW ARM_PSCI_CPUIDLE CPU_IDLE CPU_IDLE_MULTIPLE_DRIVERS NO_HZ_IDLE CPU_IDLE_GOV_MENU \
            HOTPLUG_CPU CPU_FREQ USB_MUSB_HDRC USB_MUSB_SPRD \
            PROC_SYSCTL PROC_PAGE_MONITOR TRANSPARENT_HUGEPAGE ZRAM ZRAM_BACKEND_LZ4 ZSMALLOC \
            INPUT_UINPUT UHID HIDRAW BLK_DEV_LOOP OVERLAY_FS TMPFS_XATTR SWAP SQUASHFS SQUASHFS_ZLIB SQUASHFS_LZ4 SQUASHFS_XZ SQUASHFS_ZSTD \
            I2C_SPRD REGULATOR_FIXED_VOLTAGE INPUT_JOYDEV INPUT_SC27XX_VIBRA TOUCHSCREEN_GOODIX LEDS_SC27XX_BLTC BT_SPRDSDIO \
            RTC_HCTOSYS RTC_INTF_DEV RTC_INTF_SYSFS LEDS_TRIGGER_DEFAULT_ON \
            REMOTEPROC SPRD_PMSYS_REMOTEPROC RPMSG_SPRD_SIPC OF_RESERVED_MEM \
            SPRD_AUDCP_BOOT SPRD_DMA SPRD_MBOX MAILBOX SND_SOC_SPRD SYSVIPC SND_PCM SND_VERBOSE_PROCFS SND_SOC_AW87390 SND_SOC_UMS9230_DIGITAL SND_SOC_UNISOC_VBC_V4_SC2730 CHARGER_BQ2415X FUEL_GAUGE_SC27XX CPU_FREQ_DEFAULT_GOV_SCHEDUTIL CPU_FREQ_GOV_SCHEDUTIL THERMAL SPRD_THERMAL \
            ARM_SPRD_HW_CPUFREQ_NORMAL ARM_SPRD_HW_CPUFREQ_ARCH_UMS512 ARM_SPRD_CPUFREQ_PUBLIC ARM_SPRD_TOP_DVFS CPU_THERMAL DEVFREQ_THERMAL; do
        grep -qx "CONFIG_$opt=y" ${B}/.config || bbfatal "$opt must be built in"
    done
    for driver in SC23XX_CORE SC23XX_SDIO SC23XX_SIPC BT_HIDP BT_RFCOMM JOYSTICK_XPAD HID_PLAYSTATION HID_SONY HID_NINTENDO SND_USB_AUDIO; do
        grep -qx "CONFIG_$driver=m" ${B}/.config || bbfatal "$driver must be a module"
    done
    # A fixed gadget would take the only controller from rotate-gadget.
    grep -Fxq '# CONFIG_USB_G_SERIAL is not set' ${B}/.config || bbfatal "Competing USB gadget"
    # Reserve the raw ACM link for the authenticated userspace session.
    grep -Fxq '# CONFIG_U_SERIAL_CONSOLE is not set' ${B}/.config || bbfatal "Kernel console on SSH transport"
    grep -Fxq 'CONFIG_RTC_HCTOSYS_DEVICE="rtc0"' ${B}/.config || bbfatal "Expected timekeeping on rtc0"
    if grep -Eq '^CONFIG_(LOCALVERSION_AUTO|MODULE_COMPRESS|MUSB_PIO_ONLY)=y$' ${B}/.config; then
        bbfatal "Expected a stable kernel release, uncompressed modules and MUSB DMA"
    fi
}

# Linux 7.1 scripts/Makefile.build defines src as $(srcroot)/$(obj).
# With O=, prepending srctree again hides all six Marlin BSP header paths.
# Limit the correction to this Kbuild file and allow incremental compiles.
python rotate_wcn_includes() {
    from pathlib import Path
    directory = Path(d.getVar("S")) / "drivers/net/wireless/sprdwcn"
    makefile = directory / "Makefile"
    before = makefile.read_text()
    after = before.replace("-I $(srctree)/$(src)/", "-I $(src)/")
    if after.count("-I $(src)/") != 6 or not (directory / "include/misc/wcn_bus.h").is_file():
        bb.fatal("Unexpected Marlin header layout")
    if before != after:
        makefile.write_text(after)
}
do_compile[prefuncs] += "rotate_wcn_includes"

do_compile:append() {
    test "$(cat ${B}/include/config/kernel.release)" = "${LINUX_VERSION}-sprd-ums512" || bbfatal "Wrong UMS512 kernel release"
    tree=${B}/arch/arm64/boot/dts/${KERNEL_DEVICETREE}
    test -s "$tree"
    sh ${WORKDIR}/rotate-check-keys "$tree" || bbfatal "Wrong Rotate controller mapping"
    test "$(fdtget -t x "$tree" /memory@80000000 reg)" = "0 80000000 0 bffff000" || bbfatal "Wrong Rotate DRAM extent"
    # Keep the loader's SML, TEE configuration and TrustOS regions out of Linux.
    for region in sml-mem@94000000 tos-mem@94040000 sh-mem@9a000000 cp-mem@89600000 widevine-mem@e3800000 faceid-mem@fd270000; do
        node=/reserved-memory/$region
        fdtget -p "$tree" "$node" | grep -Fxq no-map || bbfatal "Missing no-map on $region"
    done
    test "$(fdtget -t x "$tree" /reserved-memory/sml-mem@94000000 reg)" = "0 94000000 0 40000" || bbfatal "Wrong SML reservation"
    test "$(fdtget -t x "$tree" /reserved-memory/tos-mem@94040000 reg)" = "0 94040000 0 5fc0000" || bbfatal "Wrong TEECFG and TrustOS reservation"
    test "$(fdtget -t x "$tree" /reserved-memory/sh-mem@9a000000 reg)" = "0 9a000000 0 100000" || bbfatal "Wrong shared region above TrustOS"
    test "$(fdtget -t x "$tree" /reserved-memory/cp-mem@89600000 reg)" = "0 89600000 0 4900000" || bbfatal "Wrong modem reservation"
    test "$(fdtget -t x "$tree" /reserved-memory/widevine-mem@e3800000 reg)" = "0 e3800000 0 c800000" || bbfatal "Wrong secure media reservation"
    test "$(fdtget -t x "$tree" /reserved-memory/faceid-mem@fd270000 reg)" = "0 fd270000 0 500000" || bbfatal "Wrong face ID reservation"
    # Stock modem_sp_info.xml places the boot stub in IRAM and pm_sys in
    # DDR. The SIPC buffer is a separate allocation below the image.
    pm=/soc/pmsys@800000
    ddr=/reserved-memory/pmsys@88040000
    ipc=/reserved-memory/smem@88000000
    test "$(fdtget -t x "$tree" "$pm" reg)" = "0 800000 0 1000" || bbfatal "Wrong PM bootcode window"
    test "$(fdtget -t x "$tree" "$ddr" reg)" = "0 88040000 0 2c0000" || bbfatal "Wrong PM firmware reservation"
    test "$(fdtget -t x "$tree" "$ipc" reg)" = "0 88000000 0 40000" || bbfatal "Wrong PM shared memory"
    for node in "$ddr" "$ipc"; do
        fdtget -p "$tree" "$node" | grep -Fxq no-map || bbfatal "Missing no-map on $node"
        ref=$(fdtget -t u "$tree" "$node" phandle) || bbfatal "Unreferenced $node"
        owner=$pm
        if [ "$node" = "$ipc" ]; then owner=$pm/sipc; fi
        test "$(fdtget -t u "$tree" "$owner" memory-region)" = "$ref" || bbfatal "Wrong PM allocation for $owner"
    done
    test "$(fdtget -t s "$tree" "$pm" firmware-name)" = "sprd/pm_bootcode.bin sprd/pm_sys.bin" || bbfatal "Wrong PM firmware order"
    # The flashed first stage leaves the reset to Linux on SD boots. The
    # initramfs carries both images for this built-in driver.
    test "$(fdtget -t s "$tree" "$pm" status)" = okay || bbfatal "Linux must start PM_SYS"
    # The board has a Hall switch and no sensor hub. Stock uses this
    # channel as its power management pipe.
    test "$(fdtget -t s "$tree" "$pm/sipc/channel@4/rpmsg@0" status)" = disabled || bbfatal "Sensor hub client enabled"
    test "$(fdtget -t s "$tree" "$pm/sipc" label)" = pmsys || bbfatal "Wrong PM endpoint"
    mbox=$(fdtget -t u "$tree" /soc/mailbox@320a0000 phandle) || bbfatal "Missing PM mailbox"
    test "$(fdtget -t u "$tree" "$pm/sipc" mboxes)" = "$mbox 1 $mbox 6" || bbfatal "Wrong PM mailboxes"
    ch=$pm/sipc/channel@16
    test "$(fdtget -t u "$tree" "$ch" reg)" = 22 || bbfatal "Wrong PM control channel"
    test "$(fdtget -t s "$tree" "$ch" sprd,channel-type)" = dfs || bbfatal "Wrong PM transport"
    test "$(fdtget -t s "$tree" "$ch" sprd,channel-name)" = pm_ctrl || bbfatal "Wrong PM service"
    test "$(fdtget -t s "$tree" /psci compatible)" = arm,psci-0.2 || bbfatal "Unexpected PSCI binding"
    test "$(fdtget -t s "$tree" /psci method)" = smc || bbfatal "Unexpected PSCI conduit"
    aon=/soc/bus@32000000
    pmic=$aon/spi@100000/pmic@0
    test "$(fdtget -t s "$tree" "$pmic/rtc@200" compatible)" = "sprd,sc2730-rtc sprd,sc2731-rtc" || bbfatal "RTC fallback binding missing"
    test "$(fdtget -t s "$tree" "$pmic/vibrator@1b90" compatible)" = sprd,sc2730-vibrator || bbfatal "Wrong rumble driver"
    leds=$pmic/led-controller@180
    test "$(fdtget -t s "$tree" "$leds/led@1" label)" = green || bbfatal "Wrong gauge channel 1"
    test "$(fdtget -t s "$tree" "$leds/led@2" label)" = yellow || bbfatal "Wrong gauge channel 2"
    test "$(fdtget -t s "$tree" "$leds/led@1" linux,default-trigger)" = default-on || bbfatal "Missing boot indicator"
    bus=/soc/apb@70000000/i2c@600000
    touch=$bus/touchscreen@14
    test "$(fdtget -t s "$tree" "$bus" status)" = okay || bbfatal "Disabled touch bus"
    test "$(fdtget -d okay -t s "$tree" "$touch" status)" = okay || bbfatal "Disabled GT911"
    test "$(fdtget -t s "$tree" "$touch" compatible)" = goodix,gt911 || bbfatal "Wrong touch controller"
    test "$(fdtget -t x "$tree" "$touch" reg)" = 14 || bbfatal "Wrong GT911 bus address"
    gpio=$(fdtget -t u "$tree" "$aon/gpio@70000" phandle) || bbfatal "Missing AP GPIO"
    test "$(fdtget -t u "$tree" "$touch" irq-gpios)" = "$gpio 144 0" || bbfatal "Wrong GT911 IRQ polarity"
    test "$(fdtget -t u "$tree" "$touch" reset-gpios)" = "$gpio 145 0" || bbfatal "Wrong GT911 reset polarity"
    supply=$(fdtget -t u "$tree" /regulator-touch-vdd phandle) || bbfatal "Missing GT911 supply"
    test "$(fdtget -t u "$tree" /regulator-touch-vdd gpio)" = "$gpio 16 0" || bbfatal "Wrong GT911 power pin"
    fdtget -p "$tree" /regulator-touch-vdd | grep -Fxq enable-active-high || bbfatal "Wrong GT911 supply polarity"
    for prop in AVDD28-supply VDDIO-supply; do
        test "$(fdtget -t u "$tree" "$touch" "$prop")" = "$supply" || bbfatal "Wrong GT911 $prop"
    done
    for axis in x y; do
        test "$(fdtget -t u "$tree" "$touch" touchscreen-size-$axis)" = 720 || bbfatal "Wrong GT911 extent"
        fdtget -p "$tree" "$touch" | grep -Fxq touchscreen-inverted-$axis || bbfatal "Wrong GT911 orientation"
    done
    # Linux names mmcblk devices from the OF host alias. Keep removable SD
    # (root), SDIO (WCN) and eMMC unambiguous even if probe order changes.
    for host in 0 1 3; do
        case "$host" in
            0) addr=1100000; width=4; props="cd-gpios vmmc-supply vqmmc-supply no-sdio no-mmc" ;;
            1) addr=1200000; width=4; props="no-sd no-mmc" ;;
            3) addr=1400000; width=8; props="non-removable no-sd no-sdio" ;;
        esac
        node=/soc/apb@70000000/mmc@$addr
        test "$(fdtget -t s "$tree" /aliases mmc$host)" = "$node" || bbfatal "Wrong mmc$host alias"
        test "$(fdtget -t s "$tree" "$node" status)" = okay || bbfatal "Disabled mmc$host"
        test "$(fdtget -t u "$tree" "$node" bus-width)" = "$width" || bbfatal "Wrong mmc$host bus width"
        for prop in $props; do
            fdtget -p "$tree" "$node" | grep -Fxq "$prop" || bbfatal "Missing $prop on mmc$host"
        done
        if [ "$host" = 1 ]; then
            sdio=$(fdtget -t u "$tree" "$node" phandle) || bbfatal "Unreferenced SDIO host"
            for prop in extcon sdhci-name; do
                test "$(fdtget -t u "$tree" /sprd-marlin3 "$prop")" = "$sdio" || bbfatal "WCN $prop must use mmc1"
            done
        fi
    done
    # The standalone reference omits radio startup. Require the actual
    # shared Marlin node, both functions and the three Linux supply links.
    wcn=/sprd-marlin3
    for node in "$wcn" "$wcn/wlan" "$wcn/sprd-mtty"; do
        test "$(fdtget -d okay -t s "$tree" "$node" status)" = okay || bbfatal "Disabled radio node $node"
    done
    test "$(fdtget -t s "$tree" "$wcn" compatible)" = unisoc,marlin3lite_sdio || bbfatal "Wrong WCN driver"
    test "$(fdtget -t s "$tree" "$wcn/wlan" compatible)" = sprd,sc2355-sdio-wifi || bbfatal "Wrong Wi-Fi function"
    test "$(fdtget -t s "$tree" "$wcn/sprd-mtty" compatible)" = sprd,mtty || bbfatal "Wrong Bluetooth function"
    test "$(fdtget -t u "$tree" "$wcn" enable-gpios)" = "$gpio 143 1" || bbfatal "Wrong WCN enable"
    test "$(fdtget -t u "$tree" "$wcn" reset-gpios)" = "$gpio 95 1" || bbfatal "Wrong WCN reset"
    for rail in avdd12 avdd33 dcxo18; do
        case "$rail" in
            avdd12) ldo=vddwcn ;;
            avdd33) ldo=vddwifipa ;;
            dcxo18) ldo=vddsim2 ;;
        esac
        node=$pmic/regulators/ldo-$ldo
        test "$(fdtget -d okay -t s "$tree" "$node" status)" = okay || bbfatal "Disabled $ldo"
        ref=$(fdtget -t u "$tree" "$node" phandle) || bbfatal "Missing $ldo"
        test "$(fdtget -t u "$tree" "$wcn" "$rail-supply")" = "$ref" || bbfatal "Wrong WCN $rail supply"
    done
    usb=/soc/usb@5fff0000
    for node in "$usb" "$aon/spi@100000/pmic@0/pd@e00" /soc/syscon@323b0000/phy@100; do
        test "$(fdtget -t s "$tree" "$node" status)" = okay || bbfatal "Disabled USB component $node"
    done
    test "$(fdtget -t s "$tree" "$usb" dr_mode)" = otg || bbfatal "Both USB roles are required"
    fdtget -p "$tree" "$usb" | grep -Fxq usb-role-switch || bbfatal "Missing USB role switch"
    test "$(fdtget -t s "$tree" "$usb" role-switch-default-mode)" = peripheral || bbfatal "USB serial recovery requires peripheral default"
    pd=$pmic/pd@e00
    otg=/soc/apb@70000000/i2c@700000/charger@6a/usb-otg-vbus
    vbus=$(fdtget -t u "$tree" "$otg" phandle) || bbfatal "Missing charger OTG supply"
    test -n "$vbus" && test "$(fdtget -t u "$tree" "$pd" vbus-supply)" = "$vbus" || bbfatal "TCPM must own charger boost"
    if fdtget "$tree" "$usb" vbus-supply >/dev/null 2>&1; then
        bbfatal "Duplicate VBUS owner on MUSB"
    fi
    for role in data-role power-role; do
        test "$(fdtget -t s "$tree" "$pd/connector" "$role")" = dual || bbfatal "Wrong USB-C $role"
    done
    test "$(fdtget -t s "$tree" "$pd/connector" try-power-role)" = sink || bbfatal "Expected preferred sink"
    fdtget -p "$tree" "$pd/connector" | grep -Fxq pd-disable || bbfatal "Unexpected USB PD policy"
    for endpoint in "$usb/port/endpoint" "$pd/connector/port/endpoint"; do
        case "$endpoint" in "$usb"/*) peer=$pd/connector/port/endpoint ;; *) peer=$usb/port/endpoint ;; esac
        target=$(fdtget -t u "$tree" "$peer" phandle) || bbfatal "Missing USB peer"
        test -n "$target" && test "$(fdtget -t u "$tree" "$endpoint" remote-endpoint)" = "$target" || bbfatal "Broken USB role link"
    done
    pins=$aon/pinctrl@450000
    hall=/gpio-keys-system/sw-hall
    eic_node=/soc/gpio@320000a0
    test "$(fdtget -t u "$tree" "$eic_node" interrupts)" = "0 72 4" || bbfatal "Swivel EIC requires level-high SPI 72"
    case " $(fdtget -t s "$tree" "$eic_node" compatible) " in
        *" sprd,sc9860-eic-async "*) ;;
        *) bbfatal "Swivel EIC lacks asynchronous edge support" ;;
    esac
    eic=$(fdtget -t u "$tree" "$eic_node" phandle) || bbfatal "Missing asynchronous EIC"
    test "$(fdtget -t u "$tree" "$hall" gpios)" = "$eic 15 1" || bbfatal "Swivel must use active-low async EIC 15"
    fdtget -p "$tree" "$hall" | grep -Fxq wakeup-source || bbfatal "Missing swivel wake source"
    test "$(fdtget -t u "$tree" "$hall" wakeup-event-action)" = 2 || bbfatal "Wake on swivel opening only"
    test "$(fdtget -t s "$tree" "$pins/hall-pin-func" function)" = func2 || bbfatal "Swivel pin mux"
    for prop in sleep-hardware-state input-enable bias-disable; do
        fdtget -p "$tree" "$pins/hall-pin-slp" | grep -Fxq "$prop" || bbfatal "Swivel sleep pad lacks $prop"
    done
    test "$(fdtget -t u "$tree" "$pins/hall-pin-slp" sprd,sleep-mode)" = 1 || bbfatal "Swivel AP sleep mode"
    slp=$(fdtget -t u "$tree" "$pins/hall-pin-slp" phandle) || bbfatal "Unreferenced swivel sleep state"
    case " $(fdtget -t u "$tree" /gpio-keys-system pinctrl-0) " in
        *" $slp "*) ;;
        *) bbfatal "Swivel sleep pad absent from active pin configuration" ;;
    esac
    fdtget -p "$tree" /timer | grep -Fxq arm,no-tick-in-suspend || bbfatal "Architectural counter stops in deep sleep"
    osc=$(fdtget -t u "$tree" /clk-32k phandle) || bbfatal "Missing always-on clock"
    test "$(fdtget -t u "$tree" /clk-32k clock-frequency)" = 32768 || bbfatal "Wrong sleep clock frequency"
    for addr in 50000 50020; do
        test "$(fdtget -t x "$tree" "$aon/timer@$addr" reg)" = "$addr 20" || bbfatal "Wrong timer register at $addr"
        test "$(fdtget -t u "$tree" "$aon/timer@$addr" clocks)" = "$osc" || bbfatal "Wrong timer clock at $addr"
    done
    test "$(fdtget -t u "$tree" "$aon/timer@50000" interrupts)" = "0 71 4" || bbfatal "Wrong AON timer IRQ"
    test "$(fdtget -t u "$tree" /opp-table0 cpufreq-cluster-cpumask)" = 63 || bbfatal "Wrong CPU0-5 mask"
    test "$(fdtget -t u "$tree" /opp-table1 cpufreq-cluster-cpumask)" = 192 || bbfatal "Wrong CPU6-7 mask"
    test "$(fdtget -t s "$tree" /idle-states entry-method)" = psci || bbfatal "Unexpected CPU idle method"
    for idle in /idle-states/lit-core-pd /idle-states/cpu-pd; do
        case "$idle" in
            */lit-core-pd) entry=1000; exit_us=500; residency=2500 ;;
            *) entry=4000; exit_us=4000; residency=10000 ;;
        esac
        test "$(fdtget -t s "$tree" "$idle" compatible)" = arm,idle-state || bbfatal "Wrong idle binding"
        test "$(fdtget -t u "$tree" "$idle" entry-latency-us)" = "$entry" || bbfatal "Wrong idle entry"
        test "$(fdtget -t u "$tree" "$idle" exit-latency-us)" = "$exit_us" || bbfatal "Wrong idle exit"
        test "$(fdtget -t u "$tree" "$idle" min-residency-us)" = "$residency" || bbfatal "Wrong idle residency"
        test "$(fdtget -t x "$tree" "$idle" arm,psci-suspend-param)" = 10000 || bbfatal "Wrong core suspend request"
        fdtget -p "$tree" "$idle" | grep -Fxq local-timer-stop || bbfatal "Missing idle timer stop"
    done
    for cpu in 0 100 200 300 400 500 600 700; do
        node=/cpus/cpu@$cpu
        test "$(fdtget -t s "$tree" "$node" enable-method)" = psci || bbfatal "Wrong CPU method at $node"
        case "$cpu" in
            600|700) opp=/opp-table1; idle=/idle-states/cpu-pd ;;
            *) opp=/opp-table0; idle=/idle-states/lit-core-pd ;;
        esac
        state=$(fdtget -t u "$tree" "$idle" phandle) || bbfatal "Missing idle handle"
        test -n "$state" && test "$(fdtget -t u "$tree" "$node" cpu-idle-states)" = "$state" || bbfatal "Wrong idle state at $node"
        handle=$(fdtget -t u "$tree" "$opp" phandle) || bbfatal "Missing $opp phandle"
        test -n "$handle" && test "$(fdtget -t u "$tree" "$node" cpufreq-data-v1)" = "$handle" || bbfatal "Wrong cluster at $node"
    done
    # Resolve phandles from this DTB. AP-AHB enables the two PHY clocks.
    # PMU-APB owns the active-high analog power-down bit.
    dsi=/soc/mm/dsi@20400000
    test "$(fdtget -t s "$tree" "$dsi" status)" = okay || bbfatal "DSI disabled"
    pmu_phy=$(fdtget -t x "$tree" /soc/syscon@327e0000 phandle) || bbfatal "Missing PMU-APB"
    ahb_phy=$(fdtget -t x "$tree" /soc/syscon@20100000 phandle) || bbfatal "Missing AP-AHB"
    test "$(fdtget -t x "$tree" "$dsi" sprd,phy-pwr-syscon)" = "$pmu_phy 35c 8" || bbfatal "Wrong DSI power control"
    test "$(fdtget -t x "$tree" "$dsi" sprd,phy-en-syscon)" = "$ahb_phy 40 3" || bbfatal "Wrong DSI clock enables"
    test "$(fdtget -t u "$tree" /backlight brightness-levels)" = "0 4095" || bbfatal "Wrong PWM range"
    test "$(fdtget -t u "$tree" /backlight num-interpolated-steps)" = 4095 || bbfatal "Wrong PWM steps"
    test "$(fdtget -t u "$tree" /backlight default-brightness-level)" = 737 || bbfatal "Wrong PWM default"
}
do_deploy:append() {
    install -m 0644 ${B}/.config ${DEPLOYDIR}/rotate-kernel.config
    install -m 0644 ${B}/include/config/kernel.release ${DEPLOYDIR}/rotate-kernel.release
    install -m 0644 ${D}${nonarch_base_libdir}/modules/${KERNEL_VERSION}/modules.order ${DEPLOYDIR}/rotate-modules.order
}
