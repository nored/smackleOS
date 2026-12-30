SUMMARY = "RG Rotate handheld system"
LICENSE = "MIT"
COMPATIBLE_MACHINE = "^rg-rotate$"
IMAGE_FSTYPES = "ext4 tar.gz"
IMAGE_INSTALL = "packagegroup-core-boot rotate-firmware rotate-firmware-radio rotate-runtime smackleos diatom packagegroup-rotate-cores rotate-update packagegroup-rotate-diagnostics mesa-megadriver libegl-mesa libglvnd alsa-utils-aplay rotate-access bluez5 rotate-games"
IMAGE_FEATURES = ""
ROTATE_ENROLL_PACKAGE = "rotate-access-enroll"
# SSH, the serial login and the other ways in ship switched off.
ROTATE_DEVELOPER_DEFAULT = "0"
IMAGE_INSTALL:append = " ${ROTATE_ENROLL_PACKAGE}"
# Keep heavy bench tools off the handheld, including indirect recommendations.
PACKAGE_EXCLUDE:append = " packagegroup-rotate-lab gdb python3-pip fio memtester stress-ng tcpdump iperf3 strace ltrace vim tmux htop nano"
IMAGE_INSTALL:append = " diatom-save-check diatom-rumble-check diatom-pad-check smackleos-eq-check smackleos-input-check kernel-modules kmod"
IMAGE_LINGUAS = ""
# Ship the license text of every installed package and the list of packages.
COPY_LIC_MANIFEST = "1"
COPY_LIC_DIRS = "1"
# The vendor's DSP, radio and CM4 firmware has no published license.
ROTATE_CLOSED_PACKAGES = "rotate-firmware rotate-firmware-radio"
IMAGE_ROOTFS_EXTRA_SPACE = "262144"
EXTRA_IMAGECMD:ext4 = "-L rgrotate-root -U ${ROTATE_ROOT_UUID} -E hash_seed=52db6f78-c47f-4ddb-8465-851200000004,lazy_itable_init=0,lazy_journal_init=0"
inherit core-image rotate-firmware-check python3native
ROTATE_MODULE_CHECK := "${THISDIR}/files/rotate_modules.py"
do_image[file-checksums] += "${ROTATE_MODULE_CHECK}:True"
do_image[depends] += "virtual/kernel:do_deploy"
# do_rootfs runs depmod after ROOTFS_POSTPROCESS_COMMAND.
IMAGE_PREPROCESS_COMMAND:append = " rotate_check_modules;"
python rotate_check_modules() {
    import runpy
    from pathlib import Path
    check = runpy.run_path(d.getVar("ROTATE_MODULE_CHECK"))["check"]
    check(Path(d.getVar("IMAGE_ROOTFS")), Path(d.getVar("DEPLOY_DIR_IMAGE")))
    # Only pseudo shows the set-user-ID bit, so the smoke task cannot see it.
    owner = Path(d.getVar("IMAGE_ROOTFS")) / "usr/libexec/rotate/save/owner"
    if owner.lstat().st_mode & 0o7777 != 0o4755 or owner.lstat().st_uid != 0:
        bb.fatal("Save check helper lost its set-user-ID mode")
}

ROTATE_RECOVERY = "${ROTATE_INPUT_DIR}/rotate-recover.py"
do_rootfs[file-checksums] += "${ROTATE_RECOVERY}:True"
ROOTFS_POSTPROCESS_COMMAND:append = " rotate_seed "
python rotate_seed() {
    import runpy
    from pathlib import Path
    root = Path(d.getVar("IMAGE_ROOTFS"))
    # Check target ownership under pseudo, before the unprivileged smoke task.
    if d.getVar("ROTATE_ENROLL_PACKAGE"):
        for name in ("rotate-emmc-backup", "rotate-enroll-internal"):
            tool = root / "usr/sbin" / name
            if tool.is_symlink() or not tool.is_file() or tool.stat().st_uid != 0:
                bb.fatal("Recovery tools must be owned by target root")
    helper = d.getVar("ROTATE_RECOVERY")
    installed = root / "usr/lib/smackleos/rotate-recover.py"
    if installed.is_symlink() or installed.read_bytes() != Path(helper).read_bytes():
        bb.fatal("Installed recovery helper differs from the layer")
    functions = runpy.run_path(helper)
    epoch = int(d.getVar("REPRODUCIBLE_TIMESTAMP_ROOTFS"))
    functions["card_layout"](root, epoch)
    functions["make_seed"](root, epoch)
}

ROTATE_DISK_TOOL := "${THISDIR}/files/rotate_disk.py"
ROTATE_INTERNAL_TOOL := "${THISDIR}/files/rotate_internal.py"
ROTATE_INTERNAL_OVERLAY := "${THISDIR}/files/rotate-internal.dtso"
do_image_complete[file-checksums] += "${ROTATE_INTERNAL_TOOL}:True ${ROTATE_INTERNAL_OVERLAY}:True"
ROTATE_MEMORY_CHECK := "${ROTATE_INPUT_DIR}/rotate-memory.py"
DEPENDS += "dtc-native"
do_image_complete[depends] += "dtc-native:do_populate_sysroot"
do_image_complete[file-checksums] += "${ROTATE_DISK_TOOL}:True ${ROTATE_MEMORY_CHECK}:True"
do_rotate_smoke[file-checksums] += "${ROTATE_MEMORY_CHECK}:True"
do_image_complete[depends] += "python3-native:do_populate_sysroot"
ROTATE_IMAGE_DEPS = "rotate-lab:do_image_complete rotate-internal-rootfs:do_image_complete rotate-internal-initramfs:do_image_complete"
do_image_complete[depends] += "${ROTATE_IMAGE_DEPS} rotate-cboot-entry:do_deploy"
do_image_complete[depends] += "rotate-spl:do_deploy virtual/bootloader:do_deploy virtual/kernel:do_deploy rotate-initramfs:do_image_complete"

# Create both filesystems and the GPT in the image task's native sysroot.
# No stage is signed. The flashed first stage accepts this U-Boot.
DEPENDS += "qemu-native dosfstools-native mtools-native gptfdisk-native"
do_image[depends] += "dosfstools-native:do_populate_sysroot mtools-native:do_populate_sysroot gptfdisk-native:do_populate_sysroot"
ROTATE_IMAGE_FINISH = "rotate_disk;rotate_update_parts;rotate_internal_review;"
# The bench image changes its copy of the board DTB here.
ROTATE_DTB_FINISH = ":"
IMAGE_POSTPROCESS_COMMAND:append = " ${ROTATE_IMAGE_FINISH}"
ROTATE_FSTAB_ROOT = "/dev/mmcblk0p3"
rotate_disk() {
    deploy=${DEPLOY_DIR_IMAGE}
    output=${IMGDEPLOYDIR}
    root=$output/${IMAGE_NAME}.ext4
    tmp=${WORKDIR}/rotate-boot
    rm -rf "$tmp"
    mkdir -p "$tmp/extlinux"
    gzip -n -9 < "$deploy/Image" > "$tmp/Image.gz"
    install -m0644 "$deploy/ums512-rg-rotate.dtb" "$tmp/ums512-rg-rotate.dtb"
    ${ROTATE_DTB_FINISH}
    install -m0644 "$deploy/rotate-initramfs-${MACHINE}.cpio.gz" "$tmp/initramfs.cpio.gz"
    printf '%s\n' 'DEFAULT linux' 'TIMEOUT 0' 'LABEL linux' '    KERNEL /Image.gz' \
        '    INITRD /initramfs.cpio.gz' '    FDT /ums512-rg-rotate.dtb' \
        '    APPEND console=ttynull vt.global_cursor_default=0 fbcon=logo-pos:center,logo-count:1 root=/dev/mmcblk0p3 rootwait rw' > "$tmp/extlinux/extlinux.conf"
    export TZ=UTC SOURCE_DATE_EPOCH=${REPRODUCIBLE_TIMESTAMP_ROOTFS}
    find "$tmp" -exec touch -h -d "@$SOURCE_DATE_EPOCH" {} +
    boot=$output/rotate-boot.fat
    rm -f "$boot"
    truncate -s 128M "$boot"
    mkfs.vfat --invariant -F 32 -n RGROTATE_BT "$boot"
    mcopy -m -s -i "$boot" "$tmp"/* ::/
    ${PYTHON} -B "${ROTATE_DISK_TOOL}" boot "$boot" "$tmp" "$SOURCE_DATE_EPOCH"
    fsck.fat -n "$boot"
    for f in Image.gz ums512-rg-rotate.dtb initramfs.cpio.gz extlinux/extlinux.conf; do
        mcopy -i "$boot" "::$f" - | cmp - "$tmp/$f"
    done
    ${PYTHON} -B "${ROTATE_MEMORY_CHECK}" --dtb "$tmp/ums512-rg-rotate.dtb" || bbfatal "SD firmware memory mismatch"
    raw="$deploy/${UBOOT_BINARY}"
    loader="$output/rotate-uboot.img"
    disk=$output/rotate-sd.img
    # The first stage stays off the SD. Check the deployed pair all the same.
    ${PYTHON} -B "${ROTATE_DISK_TOOL}" spl "$deploy/rotate-spl.bin" "$deploy/rotate-spl.img"
    ${PYTHON} -B "${ROTATE_DISK_TOOL}" pack "$raw" "$loader"
    ${PYTHON} -B "${ROTATE_DISK_TOOL}" loader "$raw" "$loader"
    test -s "$root"
    rm -f "$disk"
    rootmb=$(expr \( "$(stat -Lc %s "$root")" + 1048575 \) / 1048576)
    diskmb=$(expr "$rootmb" + 146)
    truncate -s "${diskmb}M" "$disk"
    id=52db6f78-c47f-4ddb-8465-85120000000
    sgdisk -o -U ${id}0 -n 1:2048:+16M -t 1:ef02 -c 1:uboot -u 1:${id}1 \
        -n 2:34816:+128M -t 2:ef00 -c 2:RGROTATE_BT -u 2:${id}2 \
        -n 3:296960:+${rootmb}M -t 3:8300 -c 3:rgrotate-root -u 3:${id}3 "$disk"
    dd if="$loader" of="$disk" bs=1M seek=1 conv=notrunc,sparse
    dd if="$boot" of="$disk" bs=1M seek=17 conv=notrunc,sparse
    dd if="$root" of="$disk" bs=1M seek=145 conv=notrunc,sparse
    sgdisk -v "$disk" > "${T}/rotate-gpt.log"
    grep 'No problems found' "${T}/rotate-gpt.log"
    ${PYTHON} -B "${ROTATE_DISK_TOOL}" check "$disk" "$loader" "$boot" "$root" "${ROTATE_ROOT_UUID}"
}

# The same release as an update for handhelds that run an older one. The key
# stays outside the build, make-update signs the list and packs the file.
ROTATE_UPDATE_TOPS = "bin boot etc lib sbin usr var"
DEPENDS += "zstd-native tar-replacement-native"
do_image[depends] += "zstd-native:do_populate_sysroot tar-replacement-native:do_populate_sysroot"
rotate_update_parts() {
    parts=${IMGDEPLOYDIR}/rotate-update-parts
    tmp=${WORKDIR}/rotate-boot
    rm -rf "$parts"
    mkdir -p "$parts"
    test "$(cat ${IMAGE_ROOTFS}/usr/lib/rotate/release)" = "${ROTATE_RELEASE}" || bbfatal "Release name missing"
    tar --sort=name --format=posix --pax-option=exthdr.name=%d/PaxHeaders/%f,delete=atime,delete=ctime \
        --xattrs --xattrs-include='*' --numeric-owner -C ${IMAGE_ROOTFS} -cf "${WORKDIR}/rotate-update.tar" ${ROTATE_UPDATE_TOPS}
    zstd -q -19 -T0 -f "${WORKDIR}/rotate-update.tar" -o "$parts/root.tar.zst"
    unpacked=$(stat -c %s "${WORKDIR}/rotate-update.tar")
    rm -f "${WORKDIR}/rotate-update.tar"
    install -m0644 "$tmp/Image.gz" "$parts/Image.gz"
    install -m0644 "$tmp/ums512-rg-rotate.dtb" "$parts/board.dtb"
    install -m0644 "$tmp/initramfs.cpio.gz" "$parts/initramfs.cpio.gz"
    {
        printf 'rotate-update 1\ndevice rg-rotate\nrelease %s\nunpacked %s\n' "${ROTATE_RELEASE}" "$unpacked"
        for name in Image.gz board.dtb initramfs.cpio.gz root.tar.zst; do
            printf 'file %s %s %s\n' "$name" "$(stat -c %s "$parts/$name")" "$(sha256sum "$parts/$name" | cut -d' ' -f1)"
        done
    } > "$parts/manifest"
}

rotate_internal_review() {
    # Compare against the actual deployed files, including outputs restored from sstate.
    dtc -I dts -O dtb -o "${T}/review.dtbo" "${ROTATE_INTERNAL_OVERLAY}"
    ${PYTHON} -B "${ROTATE_INTERNAL_TOOL}" --review "${DEPLOY_DIR_IMAGE}" "${IMAGE_ROOTFS}" \
        "${ROTATE_INTERNAL_ROOT_UUID}" "${IMGDEPLOYDIR}" "${T}/review.dtbo"
}

# Execute the actual packaged AArch64 programs with the image's libraries.
# Keep test state outside of the root filesystem and away from hardware.
inherit qemu
# Check the installed interpreter and library paths within the guest root.
# Device dlopen tests also cover the aliases made in the private overlay.
python rotate_check_port_runtime() {
    import json
    import os
    root = d.getVar("IMAGE_ROOTFS")

    def get_file(path):
        try:
            actual = oe.path.realpath(os.path.join(root, path), root)
        except FileNotFoundError:
            return None
        return actual if os.path.isfile(actual) else None

    with open(os.path.join(root, "usr/share/rotate/ports.tsv")) as table:
        entries = [line.rstrip().split("\t") for line in table]
    if len(entries) != 73:
        bb.fatal("Incomplete PortMaster command, library and Python inventory")
    for kind, name, package, target in entries:
        if kind == "cmd":
            for folder in ("usr/bin", "usr/sbin", "bin", "sbin"):
                file = get_file(folder + "/" + target)
                if file and os.stat(file).st_mode & 0o111:
                    break
            else:
                bb.fatal("Missing port command " + name)
        elif kind in ("lib", "python"):
            if kind == "lib":
                file = get_file("usr/lib/" + target) or get_file("lib/" + target)
            else:
                folder = "usr/lib/python3.12/lib-dynload"
                files = [entry for entry in os.listdir(os.path.join(root, folder))
                         if entry.startswith(target + ".cpython-312-") and entry.endswith(".so")]
                file = get_file(folder + "/" + files[0]) if len(files) == 1 else None
            if not file:
                bb.fatal("Missing port runtime dependency " + target)
            with open(file, "rb") as stream:
                header = stream.read(20)
            if header[:6].hex() != "7f454c460201" or header[16:20].hex() != "0300b700":
                bb.fatal("Expected AArch64 shared library for " + name)
        else:
            bb.fatal("Invalid port dependency type")
    vendor = "usr/share/glvnd/egl_vendor.d"
    for entry in os.listdir(os.path.join(root, vendor)):
        if not entry.endswith(".json"):
            continue
        with open(get_file(vendor + "/" + entry)) as stream:
            library = json.load(stream)["ICD"]["library_path"]
        if library == "libEGL_mesa.so.0" and get_file("usr/lib/" + library):
            break
    else:
        bb.fatal("Missing Mesa EGL dispatcher registration")
}
do_rotate_smoke[prefuncs] += "rotate_check_port_runtime"

python rotate_check_licenses() {
    import os
    base = os.path.join(d.getVar("IMAGE_ROOTFS"), "usr/share/common-licenses")
    with open(os.path.join(base, "license.manifest")) as stream:
        names = [line.split(": ", 1)[1].strip() for line in stream if line.startswith("PACKAGE NAME: ")]
    if not names:
        bb.fatal("Empty license manifest")
    # Only the vendor's firmware comes without a license text.
    without = {name for name in names if not any(
        entry != "recipeinfo" and os.path.getsize(os.path.join(base, name, entry))
        for entry in (os.listdir(os.path.join(base, name)) if os.path.isdir(os.path.join(base, name)) else ()))}
    with open(os.path.join(base, "license.manifest")) as stream:
        blocks = [dict(line.split(": ", 1) for line in block.splitlines()) for block in stream.read().strip().split("\n\n")]
    closed = {block["PACKAGE NAME"] for block in blocks if block["LICENSE"].strip() == "CLOSED"}
    if closed != set((d.getVar("ROTATE_CLOSED_PACKAGES") or "").split()):
        bb.fatal("Unexpected packages without an open license: " + " ".join(sorted(closed)))
    if without - closed:
        bb.fatal("Packages without a license text: " + " ".join(sorted(without - closed)))
    if not os.path.getsize(os.path.join(d.getVar("IMAGE_ROOTFS"), "usr/share/licenses/smackle-meshnet/THIRD-PARTY.txt")):
        bb.fatal("Missing notices for the Private Network libraries")
}
do_rotate_smoke[prefuncs] += "rotate_check_licenses"

python rotate_check_native_linux() {
    import os
    root = d.getVar("IMAGE_ROOTFS")
    init = oe.path.realpath(os.path.join(root, "sbin/init"), root)
    if d.getVar("INIT_MANAGER") != "sysvinit" or not os.path.isfile(init) or os.path.basename(init) != "init.sysvinit" or not os.stat(init).st_mode & 0o111:
        bb.fatal("Native SysV init must own the Yocto root")
    for path in ("init.rc", "system/bin/init", "system/bin/app_process", "system/bin/app_process64",
                 "system/bin/servicemanager", "system/framework/framework.jar", "apex/com.android.runtime",
                 "vendor/bin/hwservicemanager", "usr/bin/waydroid", "usr/bin/anbox"):
        if os.path.lexists(os.path.join(root, path)):
            bb.fatal("Android runtime entry in native Linux image: " + path)
}
do_rotate_smoke[prefuncs] += "rotate_check_native_linux"

python rotate_check_guest_paths() {
    import os
    root = d.getVar("IMAGE_ROOTFS")
    for path in ("sbin/init", "sbin/killall5", "bin/busybox", "usr/sbin/sshd", "usr/libexec/sftp-server",
                 "usr/bin/ssh-keygen", "etc/init.d/sshd", "usr/libexec/openssh/sshd_check_keys",
                 "usr/bin/bluealsa-cli", "usr/bin/bluealsa", "usr/libexec/bluetooth/bluetoothd",
                 "usr/bin/bluetoothctl", "usr/bin/hcitool", "usr/bin/hciconfig",
                 "usr/sbin/wpa_cli", "usr/sbin/wpa_supplicant", "sbin/udhcpc",
                 "usr/sbin/hostapd", "usr/sbin/udhcpd", "etc/init.d/rotate-gadget", "usr/lib/smackleos/cableid", "usr/bin/syncthing",
                 "etc/init.d/rotate-games", "usr/sbin/rotate-update", "etc/init.d/rotate-update", "bin/tar", "usr/bin/openssl", "usr/bin/zstd", "usr/sbin/usbdrive", "usr/bin/smackle-meshnet", "usr/sbin/mkfs.exfat", "usr/sbin/fsck.exfat",
                 "usr/sbin/sfdisk", "usr/sbin/partx", "usr/bin/nsenter", "etc/udhcpc.d/60rotatephone",
                 "usr/share/udhcpc/default.script", "etc/udhcpc.d/50default",
                 "etc/udhcpc.d/90rotateclock", "usr/sbin/ntpd", "sbin/hwclock", "usr/bin/timeout",
                 "usr/bin/rotate-j2me-check", "usr/libexec/rotate/j2me/check",
                 "usr/bin/rotate-peripherals", "usr/bin/rotate-pm-check", "usr/bin/rotate-power-check", "usr/bin/rotate-idle-check", "usr/bin/rotate-usb-check", "usr/libexec/rotate/serial-login",
                 "bin/mount", "usr/bin/flock", "usr/bin/rotate-sleep-check", "usr/sbin/rotate-power",
                 "usr/bin/rotate-game", "usr/libexec/rotate/game/px2-open",
                 "usr/libexec/rotate/game/px2-snap", "usr/libexec/rotate/game/px2-perf",
                 "usr/libexec/rotate/game/px2-shot", "usr/libexec/rotate/game/px2-input",
                 "usr/libexec/rotate/game/px2-perf-check",
                 "usr/bin/fftest", "usr/bin/jstest", "usr/bin/evtest",
                 "usr/libexec/rotate/wifi-dhcp", "usr/bin/rotate-check", "usr/bin/rotate-storage-check", "usr/bin/rotate-layout-check", "usr/bin/rotate-access-check", "usr/bin/rotate-wireless-report",
                 "usr/bin/rotate-sample", "usr/bin/rotate-timing", "usr/sbin/rotate-controls", "usr/sbin/rotate-keeper", "etc/init.d/rotate-provision",
                 "etc/init.d/rotate-helpers", "usr/lib/smackleos/battlog", "usr/lib/smackleos/zram",
                 "usr/lib/smackleos/lastoff", "etc/init.d/umountfs", "etc/init.d/halt", "etc/init.d/reboot",
                 "etc/init.d/wpa_supplicant", "etc/init.d/bluetooth", "etc/init.d/rotate-power"):
        target = oe.path.realpath(os.path.join(root, path), root)
        if not os.path.isfile(target) or not os.stat(target).st_mode & 0o111:
            bb.fatal("Missing executable in image: " + path)
    with open(os.path.join(root, "etc/timezone")) as stream:
        if stream.read().strip() != "Etc/UTC":
            bb.fatal("The hardware clock must use UTC")
    zones = os.path.join(root, "usr/share/zoneinfo")
    if oe.path.realpath(os.path.join(root, "etc/localtime"), root) != oe.path.realpath(os.path.join(zones, "Etc/UTC"), root):
        bb.fatal("System zone must be Etc/UTC")
    for table in ("zone.tab", "zone1970.tab", "iso3166.tab", "zonenow.tab", "leap-seconds.list"):
        if not os.path.getsize(os.path.join(zones, table)):
            bb.fatal("Missing zoneinfo table " + table)
    for zone in ("Etc/UTC", "America/New_York", "Europe/Berlin", "Asia/Kathmandu",
                 "Australia/Adelaide", "Pacific/Chatham", "right/Etc/UTC", "posix/Etc/UTC"):
        with open(oe.path.realpath(os.path.join(zones, zone), root), "rb") as stream:
            if stream.read(4) != b"TZif":
                bb.fatal("Missing compiled time zone " + zone)
    with open(os.path.join(root, "usr/bin/rotate-storage-check")) as script:
        policy = script.read()
    if d.getVar("ROTATE_ROOT_UUID") not in policy or "@SD_UUID@" in policy or "@INTERNAL_UUID@" in policy:
        bb.fatal("Invalid root identity in storage check")
    marker = os.path.join(root, "etc/rotate-internal")
    if d.getVar("ROTATE_ROOT_UUID") == d.getVar("ROTATE_INTERNAL_ROOT_UUID"):
        if os.path.islink(marker) or not os.path.isfile(marker) or d.getVar("ROTATE_ENROLL_PACKAGE"):
            bb.fatal("Invalid installed root policy")
        with open(marker) as stream:
            if stream.read().splitlines() != [d.getVar("ROTATE_INTERNAL_ROOT_UUID")]:
                bb.fatal("Wrong installed root UUID")
    elif os.path.lexists(marker) or not d.getVar("ROTATE_ENROLL_PACKAGE"):
        bb.fatal("Invalid SD recovery root policy")
    with open(os.path.join(root, "usr/share/rotate/stock-emmc.tsv")) as inventory:
        labels = [line.split()[0] for line in inventory]
    if len(labels) != 74 or len(set(labels)) != len(labels) or "userdata" not in labels:
        bb.fatal("Incomplete eMMC reference inventory")
    profile = os.path.join(root, "usr/libexec/rotate/owner-profile")
    if not os.path.isfile(profile) or not os.stat(profile).st_size:
        bb.fatal("Missing owner profile parser")
    stock = os.path.join(root, "usr/share/rotate/stock-recovery.sha256")
    backup = os.path.join(root, "usr/sbin/rotate-emmc-backup")
    enroll = os.path.join(root, "usr/sbin/rotate-enroll-internal")
    if d.getVar("ROTATE_ENROLL_PACKAGE"):
        with open(stock, "rb") as hashes:
            import hashlib
            if hashlib.sha256(hashes.read()).hexdigest() != "28dd32bcdaab9aef5b7426d9d67b5805cb06870f5246d72c973c947d1dd47fd0":
                bb.fatal("Changed recovery reference hashes")
        if not os.path.isfile(enroll) or os.stat(enroll).st_mode & 0o777 != 0o700:
            bb.fatal("Missing privileged SD enrollment hook")
        if (os.path.islink(backup) or not os.path.isfile(backup)
                or os.stat(backup).st_mode & 0o7777 != 0o700):
            bb.fatal("Missing private SD backup tool")
        blkid = oe.path.realpath(os.path.join(root, "sbin/blkid"), root)
        if not os.path.isfile(blkid) or "util-linux" not in os.path.basename(blkid):
            bb.fatal("Enrollment requires util-linux blkid")
    elif os.path.lexists(enroll) or os.path.lexists(backup) or os.path.lexists(stock):
        bb.fatal("Recovery tools present on installed root")
    for path in ("etc/ssh/rotate_authorized_keys", "etc/rotate-wifi.conf",
                 "etc/rotate-test-games", "etc/rotate-test-games.new", "mnt/rotate-snapshots",
                 "etc/rotate-wifi-first-start", "etc/rotate-wifi-first-start.new", "etc/rotate-wifi.conf.new", "etc/rotate-wlan-address", "etc/rotate-wlan-address.new",
                 "etc/ssh/rotate_authorized_keys.new", "home/tester/.ssh/authorized_keys"):
        if os.path.lexists(os.path.join(root, path)):
            bb.fatal("Release image contains per-device provisioning data")
    with open(os.path.join(root, "etc/fstab")) as table:
        entries = [line.split() for line in table if line.strip() and not line.lstrip().startswith("#")]
    roots = [entry for entry in entries if entry[1] == "/"]
    if roots != [[d.getVar("ROTATE_FSTAB_ROOT")] + "/ ext4 defaults,noatime,errors=remount-ro 0 1".split()]:
        bb.fatal("Unexpected root mount policy")
    with open(os.path.join(root, "etc/passwd")) as stream:
        users = [line.strip().split(":") for line in stream if line.startswith("tester:")]
    if len(users) != 1 or int(users[0][2]) <= 0 or users[0][5:] != ["/home/tester", "/bin/sh"]:
        bb.fatal("Missing or privileged SSH test account")
    with open(os.path.join(root, "etc/network/interfaces")) as stream:
        if any("wlan0" in line.split("#", 1)[0] for line in stream):
            bb.fatal("ifupdown and the launcher would both control wlan0")
    for runlevel in ("0", "6"):
        folder = os.path.join(root, "etc/rc" + runlevel + ".d")
        final = "halt" if runlevel == "0" else "reboot"
        for expected, service in (("K01", "rotate-helpers"), ("K02", "rotate-session"), ("K30", "rotate-games"), ("S20", "sendsigs"),
                                  ("S40", "umountfs"), ("S90", final)):
            links = [name for name in os.listdir(folder) if name[3:] == service]
            if links != [expected + service] or \
               oe.path.realpath(os.path.join(folder, links[0]), root) != os.path.join(root, "etc/init.d", service):
                bb.fatal("Unexpected shutdown order for " + service)
    # Before every service that reads the launcher's settings on the card.
    folder = os.path.join(root, "etc/rcS.d")
    links = [name for name in os.listdir(folder) if name.endswith("rotate-games")]
    if links != ["S38rotate-games"] or \
       oe.path.realpath(os.path.join(folder, links[0]), root) != os.path.join(root, "etc/init.d/rotate-games"):
        bb.fatal("Unexpected games partition startup")
    if not os.path.isdir(os.path.join(root, "var/lib/rotate-card")):
        bb.fatal("Missing Linux side of the games partition")
    for runlevel in ("2", "3", "4", "5"):
        folder = os.path.join(root, "etc/rc" + runlevel + ".d")
        starts = {}
        for name in os.listdir(folder):
            if name.startswith("S") and name[1:3].isdigit():
                service = name[3:]
                if service in ("rotate-provision", "rotate-gadget", "rotate-developer", "sshd", "dropbear", "rotate-session", "rotate-helpers", "wpa_supplicant"):
                    target = oe.path.realpath(os.path.join(folder, name), root)
                    if target != os.path.join(root, "etc/init.d", service) or service in starts:
                        bb.fatal("Invalid or duplicate startup link for " + service)
                    starts[service] = int(name[1:3])
        if starts != {"rotate-provision": 7, "rotate-gadget": 8, "rotate-developer": 9, "rotate-session": 98, "rotate-helpers": 99}:
            bb.fatal("Unexpected radio, SSH or launcher order in runlevel " + runlevel)
    with open(os.path.join(root, "etc/inittab")) as stream:
        entries = [line.strip() for line in stream if line.strip() and not line.lstrip().startswith("#")]
    if os.path.lexists(os.path.join(root, "usr/sbin/dropbear")):
        bb.fatal("Unexpected second SSH server")
    console = [line for line in entries if line.startswith("GS0:") or "ttyGS" in line or "serial-login" in line]
    if console != ["GS0:2345:respawn:/usr/libexec/rotate/serial-login"]:
        bb.fatal("Missing or competing USB serial login")
    if any("getty" in line for line in entries):
        bb.fatal("Text login enabled")
    if os.path.lexists(os.path.join(root, "etc/rotate-developer")) != (d.getVar("ROTATE_DEVELOPER_DEFAULT") == "1"):
        bb.fatal("Developer access must be off in a release")
    ssh = os.path.join(root, "etc/ssh")
    with open(os.path.join(ssh, "sshd_config")) as stream:
        lines = [line.split() for line in stream if line.strip() and not line.lstrip().startswith("#")]
    if lines[:1] != [["Include", "/etc/ssh/sshd_config.d/*.conf"]] or \
       ["Subsystem", "sftp", "/usr/libexec/sftp-server"] not in lines:
        bb.fatal("OpenSSH must include the key-only policy first and enable SFTP")
    config = os.path.join(ssh, "sshd_config.d")
    if sorted(n for n in os.listdir(config) if n.endswith(".conf")) != ["10-rotate.conf"]:
        bb.fatal("Unexpected OpenSSH overrides")
    with open(os.path.join(config, "10-rotate.conf")) as stream:
        policy = [line.strip() for line in stream if line.strip()]
    if policy != ["HostKey /etc/ssh/ssh_host_ed25519_key", "AllowUsers tester", "PermitRootLogin no",
                  "PubkeyAuthentication yes", "AuthenticationMethods publickey", "PasswordAuthentication no",
                  "KbdInteractiveAuthentication no", "PermitEmptyPasswords no",
                  "AuthorizedKeysFile /etc/ssh/rotate_authorized_keys", "DisableForwarding yes"]:
        bb.fatal("Unexpected SSH test policy")
    if any(n.startswith("ssh_host_") and n.endswith("_key") for n in os.listdir(ssh)):
        bb.fatal("Release contains a pre-generated SSH host key")
}
do_rotate_smoke[prefuncs] += "rotate_check_guest_paths"
do_rotate_smoke[depends] += "qemu-native:do_populate_sysroot rotate-libco-check:do_compile"
do_rotate_smoke[depends] += "rotate-pcsx-reference:do_populate_sysroot rotate-handheld-check:do_populate_sysroot rotate-serial-check:do_populate_sysroot rotate-port-audio:do_populate_sysroot"
do_rotate_smoke[file-checksums] += "${ROTATE_LIBCO_SCAN}:True ${ROTATE_J2ME_VERIFY}:True"
do_rotate_smoke[cleandirs] = "${WORKDIR}/headless"
do_rotate_smoke[dirs] = "${WORKDIR}/headless"
do_rotate_smoke() {
    grep -Fq '/sbin/killall5 "$1" -o "$keeper"' "${IMAGE_ROOTFS}/etc/init.d/sendsigs"
    grep -Fq '/usr/lib/smackleos/lastoff prepare' "${IMAGE_ROOTFS}/etc/init.d/umountfs"
    grep -Fq 'ROTATE_RUN.poweroff' "${IMAGE_ROOTFS}/mnt/SDCARD/smackleOS/rotate-exit.sh"
    test ! -e "${IMAGE_ROOTFS}/mnt/SDCARD/.userdata/rgrotate/off-pending"
    test "$(stat -c %a "${IMAGE_ROOTFS}/usr/libexec/rotate/game")" = 700
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/usr/libexec/rotate/game/px2-perf-check')}
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/usr/libexec/rotate/game/px2-open')} --help >game-cli 2>&1
    grep -Fq -- '--wait-running' game-cli
    test -x "${IMAGE_ROOTFS}/usr/share/smackleos/card/smackleOS/launch.sh"
    test -s "${IMAGE_ROOTFS}/usr/share/smackleos/card/rotate-files.json"
    # Run the installed offline comparison under the target interpreter.
    # No device reads or emulated partitions in this smoke check.
    if [ -n "${ROTATE_ENROLL_PACKAGE}" ]; then
        (
            mkdir -p backup-test/first backup-test/second
            cd backup-test
            for n in 0 1; do
                dd if=/dev/zero of="first/boot$n.img" bs=65536 count=2 2>/dev/null
                printf 'fixture-%s' "$n" | dd of="first/boot$n.img" conv=notrunc 2>/dev/null
                cp "first/boot$n.img" "second/boot$n.img"
            done
            unset PYTHONPATH PYTHONHOME
            ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/usr/bin/python3')} -IBS \
                "${IMAGE_ROOTFS}/usr/sbin/rotate-emmc-backup" --compare-originals first second 131072 >good.log
            grep -Fq 'PASS matching first-stage reads only.' good.log
            cp first/boot0.img second/boot1.img
            if ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/usr/bin/python3')} -IBS \
                    "${IMAGE_ROOTFS}/usr/sbin/rotate-emmc-backup" --compare-originals first second 131072 2>bad.log; then
                bbfatal "Mismatched first-stage reads were accepted"
            fi
            grep -Fq 'first-stage reads differ' bad.log
        )
    fi
    export HOME="$PWD"
    export SMACKLEOS_CARD="$PWD/card" SMACKLEOS_ROOT="${IMAGE_ROOTFS}/mnt/SDCARD/smackleOS"
    export SMACKLEOS_ROMS="$SMACKLEOS_CARD/Roms" SMACKLEOS_USERDATA="$SMACKLEOS_CARD/.userdata/rgrotate"
    export SMACKLEOS_SHARED="$SMACKLEOS_CARD/.userdata/shared" SMACKLEOS_FONT="$SMACKLEOS_ROOT/menu.ttf"
    export SMACKLEOS_HEADLESS=1 SDL_VIDEODRIVER=dummy SDL_AUDIODRIVER=dummy SDL_RENDER_DRIVER=software
    (
        mkdir media-test
        cd media-test
        ${PYTHON} -c 'import wave; w=wave.open("silence.wav","wb"); w.setparams((2,2,48000,48000,"NONE","")); w.writeframes(bytes(192000)); w.close()'
        export ALSA_CONFIG_PATH="$PWD/alsa.conf"
        unset ROTATE_NO_OUTPUT
        printf '%s\n' 'pcm.!default { type null }' >alsa.conf
        ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/mnt/SDCARD/smackleOS/mp4d')} --rotate-check >normal.log
        grep -Fxq 'PASS media sleep' normal.log || bbfatal "Media checkpoint failed"
        export ROTATE_NO_OUTPUT=1
        printf '%s\n' 'pcm.null { type null }' >alsa.conf
        ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/mnt/SDCARD/smackleOS/mp4d')} --rotate-check >missing.log
        grep -Fxq 'PASS media unavailable' missing.log || bbfatal "Media output failure skipped a track"
    )
    export SMACKLEOS_DIATOM_SOCKET="$PWD/no-game.sock"
    export SMACKLEOS_SYSTEM_FILE="${IMAGE_ROOTFS}/etc/smackleos/system"
    export SMACKLEOS_UPDATE_SYSTEM="$SMACKLEOS_SYSTEM_FILE"
    printf '%s\n' "version $(cat "$SMACKLEOS_ROOT/VERSION")" 'update 0' 'device rgrotate' \
        'table gpt' 'part-boot 2' 'part-root-a 3' 'has hostapd syncthing usbdrive meshnet' >expected-system
    cmp expected-system "$SMACKLEOS_SYSTEM_FILE"
    test -s "${IMAGE_ROOTFS}/etc/default/battlog"
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/bin/busybox')} --list >applets
    for name in mkswap swapon swapoff start-stop-daemon; do
        grep -Fxq "$name" applets
    done
    mkdir -p "$SMACKLEOS_USERDATA" "$SMACKLEOS_SHARED" "$SMACKLEOS_ROMS"
    test -x ${IMAGE_ROOTFS}${libdir}/smackleos/cableid
    for app in launch.sh portkeys smacklehome p2d mp4d btplayer openbor/OpenBOR.sh openbor/OpenBOR pico8/PICO-8.sh pico8/bin/wget; do
        test -x "$SMACKLEOS_ROOT/$app" || bbfatal "Missing $app"
    done
    for data in VERSION portmaster/pm-install.py portmaster/pm-fix.py portmaster/device.txt portmaster/control.txt; do
        test -s "$SMACKLEOS_ROOT/$data" || bbfatal "Missing $data"
    done
    test -s ${IMAGE_ROOTFS}${libdir}/smackleos/rotate-port-libs.py
    test -s ${IMAGE_ROOTFS}${datadir}/rotate/ports.tsv
    test "$(readlink ${IMAGE_ROOTFS}/roms)" = mnt/SDCARD/Roms
    test "$(readlink ${IMAGE_ROOTFS}/mnt/SDCARD/Roms/ports)" = Ports
    test -d ${IMAGE_ROOTFS}/roms/ports
    test -s ${IMAGE_ROOTFS}${datadir}/fonts/smackleos/menu.ttf
    test -s "$SMACKLEOS_ROOT/pico8/p8fx.so"
    for art in cover-light cover-dark icon; do
        test -s "$SMACKLEOS_ROOT/pico8/$art.png"
        test -s "$SMACKLEOS_ROOT/portmaster/$art.png"
    done
    test -s "$SMACKLEOS_ROOT/rotate-exit.sh"
    # All participants must use the same lock in the real image. The
    # on-device test checks the kernel's lock table without opening IPC.
    for participant in launch.sh rotate-exit.sh diatom; do
        grep -aFq '/run/rotate-resident.lock' "$SMACKLEOS_ROOT/$participant" ||
            bbfatal "Missing resident lock in $participant"
    done
    grep -aFq 'pidfd_send_signal' "$SMACKLEOS_ROOT/smackleos.elf"
    grep -aFq 'pidfd_send_signal' "$SMACKLEOS_ROOT/smacklehome"
    grep -aFq '/run/rotate-session.ui' "$SMACKLEOS_ROOT/smacklehome"
    cmp "${ROTATE_MEMORY_CHECK}" "${IMAGE_ROOTFS}${libdir}/smackleos/rotate-memory.py"
    grep -Fq '/usr/bin/python3 -IB /usr/lib/smackleos/rotate-memory.py' "${IMAGE_ROOTFS}/usr/bin/rotate-check"
    grep -Fq 'PASS exclusive Diatom resident' "${IMAGE_ROOTFS}/usr/bin/rotate-check"
    for data in cacert.pem res/web/index.html res/web/play/index.html res/web/play/smackle.svg res/web/play/menu.ttf; do
        test -s "$SMACKLEOS_ROOT/$data" || bbfatal "Missing $data"
    done
    test "$(find "$SMACKLEOS_ROOT/res/sounds" -name '*.wav' | wc -l)" -eq 33
    test "$(find "$SMACKLEOS_ROOT/res/shaderdemo/720x720" -name '*.png' | wc -l)" -eq 52
    test -x ${IMAGE_ROOTFS}/usr/bin/rotate-sleep-check
    test -x ${IMAGE_ROOTFS}/usr/bin/rotate-save-check
    test -x ${IMAGE_ROOTFS}/usr/bin/rotate-ds-check
    test -x ${IMAGE_ROOTFS}/usr/bin/rotate-small-check
    for name in gpsp sgx; do
        test -x "${IMAGE_ROOTFS}/usr/libexec/rotate/small/$name"
    done
    for name in rtc extbg state bios zipcache unload mic stylus; do
        test -x "${IMAGE_ROOTFS}/usr/libexec/rotate/ds/$name"
    done
    # Run the deterministic checks in headless scratch. The storage and
    # scheduling tests with real-time deadlines run separately on the SD.
    test -x ${IMAGE_ROOTFS}/usr/libexec/rotate/rumble-check
    test -x ${IMAGE_ROOTFS}/usr/libexec/rotate/save/savegames
    test -x ${IMAGE_ROOTFS}/usr/libexec/rotate/save/savetail
    test -x ${IMAGE_ROOTFS}/usr/libexec/rotate/save/resume
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/usr/sbin/rotate-keeper')} --check-heartbeat
    test -x ${IMAGE_ROOTFS}/usr/sbin/rotate-audio
    grep -Fq 'pcm "hw:sprdphonesc2730,3"' ${IMAGE_ROOTFS}/etc/asound.conf
    grep -Fxq "profile_pin='${ROTATE_DSP_VBC_SHA256}'" ${IMAGE_ROOTFS}/usr/sbin/rotate-audio
    test -x ${IMAGE_ROOTFS}/usr/sbin/rotate-eq-check
    grep -qx 'EQ_SLAVE=rotatevol' ${IMAGE_ROOTFS}/mnt/SDCARD/smackleOS/device.sh
    # Its cost limits are shares of a real core, so the ARM64 builder runs it.
    "${IMAGE_ROOTFS}${base_libdir}/ld-linux-aarch64.so.1" \
        --library-path "${IMAGE_ROOTFS}${libdir}:${IMAGE_ROOTFS}${base_libdir}" \
        "${IMAGE_ROOTFS}/usr/libexec/rotate/eq/dsp"
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/usr/libexec/rotate/eq/plugin')} "${IMAGE_ROOTFS}/usr/lib/ladspa/smackleos_eq.so"
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/usr/libexec/rotate/save/statefile')}
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/usr/libexec/rotate/save/resume')} --integrity >snapshot.log
    grep -Fxq 'PASS snapshot integrity' snapshot.log
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/usr/libexec/rotate/save/cartdata')} >cartdata.log
    grep -Fxq 'PASS shared cart data' cartdata.log
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/usr/libexec/rotate/input-check')} >input-check.log
    grep -Fxq 'PASS SSH display chunks' input-check.log
    grep -Fxq 'PASS Rotate input model' input-check.log
    grep -Fxq 'PASS Rotate external navigation' input-check.log
    grep -Fxq 'PASS Rotate standalone pad order' input-check.log
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/usr/libexec/rotate/pad-check')} >pad-check.log
    grep -Fxq 'PASS Rotate external gamepad' pad-check.log
    sh "${IMAGE_ROOTFS}/mnt/SDCARD/smackleOS/eq-port.sh" rotatevol >dac-eq.conf
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/usr/libexec/rotate/dac')} --check "${IMAGE_ROOTFS}/etc/asound.conf" dac-eq.conf >dac-check.log
    grep -Fxq 'PASS Rotate USB audio' dac-check.log
    timeout 10 env ${@qemu_wrapper_cmdline(d, d.getVar('IMAGE_ROOTFS'), [d.getVar('IMAGE_ROOTFS') + d.getVar('libdir'), d.getVar('IMAGE_ROOTFS') + d.getVar('base_libdir')])} \
        "${RECIPE_SYSROOT}/sysroot-only/rotate-port-audio/check" \
        "${IMAGE_ROOTFS}${libdir}/alsa-lib/libasound_module_pcm_rotateport.so" >port-audio.log
    grep -Fxq 'PASS continuous port audio' port-audio.log
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/usr/libexec/rotate/bt-check')} >bt-check.log
    grep -Fxq 'PASS Bluetooth bonds and routing' bt-check.log
    timeout 10 env ${@qemu_wrapper_cmdline(d, d.getVar('IMAGE_ROOTFS'), [d.getVar('IMAGE_ROOTFS') + d.getVar('libdir'), d.getVar('IMAGE_ROOTFS') + d.getVar('base_libdir')])} \
        "${RECIPE_SYSROOT}/sysroot-only/rotate-serial/check" >serial-check.log
    grep -Fxq 'PASS raw USB serial transport' serial-check.log
    grep -Fxq 'PairableTimeout = 30' "${IMAGE_ROOTFS}/etc/bluetooth/main.conf"
    for kind in ctl pcm; do
        test -s "${IMAGE_ROOTFS}${libdir}/alsa-lib/libasound_module_$kind"_bluealsa.so
    done
    grep -Fq 'ctl.bluealsa {' "${IMAGE_ROOTFS}/etc/alsa/conf.d/20-bluealsa.conf"
    grep -Fq 'own_prefix="org.bluealsa"' "${IMAGE_ROOTFS}/etc/dbus-1/system.d/bluealsa.conf"
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/usr/libexec/rotate/ds/stylus')}
    test -x ${IMAGE_ROOTFS}/usr/sbin/rotate-power
    test -x ${IMAGE_ROOTFS}${libdir}/smackleos/portroot
    test -s ${IMAGE_ROOTFS}${libdir}/smackleos/rotate-vmu.py
    test -s ${IMAGE_ROOTFS}${libdir}/smackleos/rotate-import.py
    test ! -e "${IMAGE_ROOTFS}/mnt/SDCARD/.userdata/rgrotate/.rotate-imported-v1"
    test -x ${IMAGE_ROOTFS}${sbindir}/rotate-port-check
    # Exercise the installed standalone launcher and the target's CLI with
    # synthetic files in the G4 scratch directory, before SDL initialization.
    launcher="${IMAGE_ROOTFS}/mnt/SDCARD/Emulators/Flycast/Flycast.sh"
    test -x "$launcher"
    test -x "${IMAGE_ROOTFS}${bindir}/flycast"
    mkdir -p "$SMACKLEOS_CARD/Bios/dc" "$SMACKLEOS_CARD/Saves"
    dd if=/dev/zero of="$SMACKLEOS_CARD/Bios/dc/dc_boot.bin" bs=65536 count=32 2>/dev/null
    echo libretro >"$SMACKLEOS_CARD/Bios/dc/dc_nvmem.bin"
    echo libretro >"$SMACKLEOS_CARD/Bios/dc/vmu_save_A1.bin"
    echo fixture >"$SMACKLEOS_ROMS/disc one.chd"
    printf '%s\n' '#!/bin/sh' '${@qemu_run_binary(d, "${IMAGE_ROOTFS}", "/usr/bin/flycast")} --rotate-check "$@"' >flycast-check
    sed 's|^exec /usr/bin/flycast |exec /bin/sh "$PWD/flycast-check" |' "$launcher" >flycast.sh
    grep -q '^exec /bin/sh ' flycast.sh
    flash="$SMACKLEOS_CARD/Saves/flycast/dc_nvmem.bin"
    test ! -e "$flash"
    for phase in initial relaunch; do
        if [ "$phase" = relaunch ]; then
            dd if=/dev/zero of=standalone.flash bs=65536 count=2 2>/dev/null
            cp standalone.flash "$flash"
        fi
        BIOS_PATH="$SMACKLEOS_CARD/Bios" USERDATA_PATH="$SMACKLEOS_USERDATA" SAVES_PATH="$SMACKLEOS_CARD/Saves" \
            bash flycast.sh "$SMACKLEOS_ROMS/disc one.chd" >flycast.log
        grep -Fxq 'PASS Flycast disc, BIOS, VMU and defaults' flycast.log
        grep -Fxq libretro "$SMACKLEOS_CARD/Bios/dc/dc_nvmem.bin"
        if [ "$phase" = initial ]; then test ! -e "$flash"; else cmp standalone.flash "$flash"; fi
    done
    grep -Fxq libretro "$SMACKLEOS_CARD/Bios/dc/vmu_save_A1.bin"
    cores=0
    # Reject the old switch in any core and require positive identification
    # of the fixed switch in all three consumers from mk/core-stamp.sh.
    sh "${ROTATE_LIBCO_SCAN}" scan "$SMACKLEOS_ROOT"/cores/*_libretro.so
    for file in scummvm_libretro.so mupen64plus_next_libretro.so parallel_n64_libretro.so; do
        sh "${ROTATE_LIBCO_SCAN}" scan "$SMACKLEOS_ROOT/cores/$file" > "$file.libco"
        grep -Fxq '  libco  no old co_switch in 1 file(s); 1 with the one that keeps d8-d15' "$file.libco" ||
            bbfatal "Missing corrected libco in $file"
    done
    for so in "$SMACKLEOS_ROOT"/cores/*_libretro.so; do
        test -s "$so"
        ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/usr/bin/rotate-core-check')} "$so"
        cores=$(expr "$cores" + 1)
    done
    test "$cores" -eq 38 || bbfatal "Incomplete libretro payload"
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/usr/bin/rotate-picodrive-check')} \
        "$SMACKLEOS_ROOT/cores/picodrive_libretro.so" || bbfatal "PicoDrive options or formats differ"
    # Confirm core defaults and actual decompression without owner firmware.
    mkdir opera-empty
    (
        cd opera-empty
        timeout 90 env ${@qemu_wrapper_cmdline(d, d.getVar('IMAGE_ROOTFS'), [d.getVar('IMAGE_ROOTFS') + d.getVar('libdir'), d.getVar('IMAGE_ROOTFS') + d.getVar('base_libdir')])} \
            "${RECIPE_SYSROOT}/sysroot-only/rotate-handheld/check" "$SMACKLEOS_ROOT/cores/opera_libretro.so" opera "$PWD"
    ) >opera.log 2>&1 || { cat opera.log; bbfatal "Opera Boot failed"; }
    grep -Fxq "PASS Opera built-in boot ROM" opera.log || bbfatal "Incomplete Opera Boot check"
    # Exercise only image-provided blueMSX firmware in disposable directories.
    (
        cd "${IMAGE_ROOTFS}/mnt/SDCARD/Bios"
        sha256sum -c "${IMAGE_ROOTFS}/usr/share/rotate/bluemsx.sha256"
    )
    for mode in rom mx1 mx2 dsk cas missing; do
        mkdir "msx-$mode"
        (
            cd "msx-$mode"
            cp -R "${IMAGE_ROOTFS}/mnt/SDCARD/Bios/Machines" .
            cp -R "${IMAGE_ROOTFS}/mnt/SDCARD/Bios/Databases" .
            case "$mode" in
                mx1) rm -r "Machines/MSX2+ - C-BIOS" "Machines/MSX2 - C-BIOS" ;;
                mx2) rm -r "Machines/MSX2+ - C-BIOS" ;;
                missing) rm -r Machines/*" - C-BIOS" ;;
            esac
            timeout 90 env ${@qemu_wrapper_cmdline(d, d.getVar('IMAGE_ROOTFS'), [d.getVar('IMAGE_ROOTFS') + d.getVar('libdir'), d.getVar('IMAGE_ROOTFS') + d.getVar('base_libdir')])} \
                "${RECIPE_SYSROOT}/sysroot-only/rotate-handheld/msx-check" "$SMACKLEOS_ROOT/cores/bluemsx_libretro.so" "$mode"
        ) >"msx-$mode.log" 2>&1 || { cat "msx-$mode.log"; bbfatal "blueMSX failed in $mode"; }
        grep -Fxq "PASS blueMSX $mode" "msx-$mode.log" || bbfatal "Incomplete blueMSX check"
    done
    # Keep generated ROMs, carts and saves out of the card and the image.
    probe="${RECIPE_SYSROOT}/sysroot-only/rotate-handheld/check"
    test -x "$probe" || bbfatal "Missing handheld state probe"
    for mode in gb gbc gba fake08 tic80; do
        case "$mode" in
            fake08|tic80) core=$mode ;;
            *) core=mgba ;;
        esac
        mkdir -p "test-$mode/cdata"
        (
            cd "test-$mode"
            timeout 120 env ${@qemu_wrapper_cmdline(d, d.getVar('IMAGE_ROOTFS'), [d.getVar('IMAGE_ROOTFS') + d.getVar('libdir'), d.getVar('IMAGE_ROOTFS') + d.getVar('base_libdir')])} \
                "$probe" "$SMACKLEOS_ROOT/cores/${core}_libretro.so" "$mode" "$PWD"
        ) >"$mode.log" 2>&1 || { cat "$mode.log"; bbfatal "Handheld probe failed in $mode"; }
        cat "$mode.log"
        grep -Fxq "PASS $mode state and I/O" "$mode.log" || bbfatal "Incomplete $mode probe"
    done
    # Use the installed core, a private pre-fix comparison and a generated
    # program that needs neither a game nor an owner-supplied BIOS.
    psx="${RECIPE_SYSROOT}/sysroot-only/rotate-psx"
    test ! -e "${IMAGE_ROOTFS}/sysroot-only"
    test -x "$psx/card-check" && test -s "$psx/before.so" || bbfatal "Missing PCSX test inputs"
    mkdir psx-saves psx-control
    psx_rc=0
    timeout 180 env ${@qemu_wrapper_cmdline(d, d.getVar('IMAGE_ROOTFS'), [d.getVar('IMAGE_ROOTFS') + d.getVar('libdir'), d.getVar('IMAGE_ROOTFS') + d.getVar('base_libdir')])} \
        "$psx/card-check" "$psx/before.so" "$PWD/psx-control" >psx-control.log 2>&1 || psx_rc=$?
    cat psx-control.log
    test "$psx_rc" = 1 || bbfatal "Invalid pre-fix memory-card result"
    grep -Fxq '  FAIL resumed: FLAG is 8, a new card, though it is the card the state was made with' psx-control.log
    test "$(grep -c '^  FAIL ' psx-control.log)" = 1 || bbfatal "Unexpected pre-fix failure"
    grep -Fxq '  ok   resumed over a changed card: FLAG is 8, a new card, so the game reads it again' psx-control.log
    grep -Fxq 'FAILED' psx-control.log
    timeout 180 env ${@qemu_wrapper_cmdline(d, d.getVar('IMAGE_ROOTFS'), [d.getVar('IMAGE_ROOTFS') + d.getVar('libdir'), d.getVar('IMAGE_ROOTFS') + d.getVar('base_libdir')])} \
        "$psx/card-check" "$SMACKLEOS_ROOT/cores/pcsx_rearmed_libretro.so" "$PWD/psx-saves" "$psx/before.so" >psx.log 2>&1 ||
        { cat psx.log; bbfatal "PlayStation memory-card resume failed"; }
    cat psx.log
    grep -Fxq '  ok   resumed: FLAG is 0, the card the state was made with' psx.log
    grep -Fxq '  ok   resumed over a changed card: FLAG is 8, a new card, so the game reads it again' psx.log
    grep -Fxq "  ok   the other core's state, resumed in this one: FLAG is 8, a new card, as before the patch" psx.log
    grep -Fxq "  ok   this core's state, resumed in the other one: FLAG is 8, a new card, as before the patch" psx.log
    grep -Fxq 'all ok' psx.log
    bios="${IMAGE_ROOTFS}/mnt/SDCARD/Bios"
    for data in PPSSPP/.pin scummvm/.pin prboom/prboom.cfg freej2me_plus-lr.jar freej2me_plus_runtime_linux-arm64.tar.gz; do
        test -s "$bios/$data" || bbfatal "Missing $data"
    done
    (
        set -e
        cd "$bios/PPSSPP"
        test ! -L "$bios/PPSSPP"
        test "$(cat .pin)" = "fa50bb1976065c4f8b1b47af227d367fe9771555"
        find . ! -type f ! -type d > "${T}/psp.special"
        test ! -s "${T}/psp.special"
        find . -type f ! -path './.pin' > "${T}/psp.files"
        LC_ALL=C sort "${T}/psp.files" > "${T}/psp.paths"
        test "$(wc -l < "${T}/psp.paths")" -eq 178
        while IFS= read -r item; do
            sha256sum "$item"
        done < "${T}/psp.paths" > "${T}/psp.hashes"
        echo "28710ec72df453e824376c055b49d33197bb91bf4245c7c2fda6b59b287f4b30  ${T}/psp.hashes" | sha256sum -c -
    )
    "${PYTHON}" "${ROTATE_J2ME_VERIFY}" "$bios"
    test -x "${IMAGE_ROOTFS}/usr/bin/rotate-j2me-check"
    jtest="${IMAGE_ROOTFS}${libexecdir}/rotate/j2me"
    test -x "$jtest/check" && test -s "$jtest/KeyProbe.jar" || bbfatal "Missing J2ME probe"
    test -s "${IMAGE_ROOTFS}${libdir}/libasound.so.2" || bbfatal "Java Sound needs libasound"
    (
        set -e
        mkdir -p keypad/sys keypad/save
        cd keypad
        export HOME="$PWD" TMPDIR="$PWD"
        unset JAVA_HOME JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS CLASSPATH
        ln -s "$bios/freej2me_plus-lr.jar" "$bios/freej2me_plus_runtime_linux-arm64.tar.gz" sys/
        # The Linux ARM64 builder runs the ARM64 JRE child directly.
        timeout -k 5 300 "${IMAGE_ROOTFS}${base_libdir}/ld-linux-aarch64.so.1" \
            --library-path "${IMAGE_ROOTFS}${libdir}:${IMAGE_ROOTFS}${base_libdir}" \
            "$jtest/check" "$SMACKLEOS_ROOT/cores/freej2me_plus_libretro.so" \
            "$PWD/sys" "$PWD/save" "$jtest/KeyProbe.jar" >keypad.log 2>&1
        cat keypad.log
        grep -Fxq 'freej2me-repeat-check: all hold' keypad.log
        test "$(grep -c '^  ok   ' keypad.log)" -eq 6
        test -x sys/freej2me_plus_runtime/linux-arm64/bin/java
    )
    test -x ${IMAGE_ROOTFS}/etc/init.d/rotate-watchdogs
    test -x ${IMAGE_ROOTFS}/etc/init.d/rotate-session
    test -s ${IMAGE_ROOTFS}/lib/firmware/agdsp.bin
    test -s ${IMAGE_ROOTFS}${libdir}/dri/panfrost_dri.so
    test -s ${IMAGE_ROOTFS}${libdir}/dri/sprd_dri.so
    mkdir sega-empty sega-short sega-U sega-E sega-J sega-mixed
    for region in U E J; do
        truncate -s 131072 "sega-$region/bios_CD_$region.bin"
    done
    printf x >sega-short/bios_CD_E.bin
    printf x >sega-mixed/bios_CD_U.bin
    cp sega-J/bios_CD_J.bin sega-mixed/
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/mnt/SDCARD/smackleOS/smackleos.elf')} --rotate-sega-check "$SMACKLEOS_ROOT/systems.cfg" || bbfatal "Sega firmware or controller defaults"
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/mnt/SDCARD/smackleOS/smackleos.elf')} --rotate-timing-check "$SMACKLEOS_ROOT/systems.cfg" || bbfatal "Per-game timing or frame skip policy"
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/mnt/SDCARD/smackleOS/smackleos.elf')} --rotate-routes "$SMACKLEOS_ROOT/systems.cfg" >routes.tsv
    cmp routes.tsv "${IMAGE_ROOTFS}/usr/share/rotate/routes.tsv"
    test "$(wc -l < routes.tsv)" -eq 54
    cut -f3 routes.tsv | LC_ALL=C sort -u >folders
    test "$(wc -l < folders)" -eq 46
    while IFS= read -r folder; do
        test -d "${IMAGE_ROOTFS}/mnt/SDCARD/Roms/$folder"
    done <folders
    for folder in Music "Menu Music" Audiobooks Saves Bios; do
        test -d "${IMAGE_ROOTFS}/mnt/SDCARD/$folder"
    done
    # Exercise settings creation and recovery in scratch without a network or panel.
    # The launcher keeps .last and .playing beside the executable.
    cp -a --reflink=auto "$SMACKLEOS_ROOT" "$SMACKLEOS_CARD/smackleOS"
    export SMACKLEOS_ROOT="$SMACKLEOS_CARD/smackleOS" SMACKLEOS_WEB="$SMACKLEOS_CARD/smackleOS/res/web"
    export SMACKLEOS_FONT="$SMACKLEOS_ROOT/menu.ttf"
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/mnt/SDCARD/smackleOS/smackleos.elf')} --rotate-boot
    test -s "$SMACKLEOS_USERDATA/smackleos.db"
    test -s "$SMACKLEOS_SHARED/.smackleos/library.db"
    grep -Fxq "WIFI='0'" "$SMACKLEOS_USERDATA/boot.env"
    grep -Fxq "BLUETOOTH='0'" "$SMACKLEOS_USERDATA/boot.env"
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/mnt/SDCARD/smackleOS/smackleos.elf')} --set wifi=1
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/mnt/SDCARD/smackleOS/smackleos.elf')} --set bluetooth=1
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/mnt/SDCARD/smackleOS/smackleos.elf')} --set startup_system=SNES
    printf 'truncated\n' > "$SMACKLEOS_USERDATA/boot.env"
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/mnt/SDCARD/smackleOS/smackleos.elf')} --rotate-boot
    grep -Fxq "WIFI='1'" "$SMACKLEOS_USERDATA/boot.env"
    grep -Fxq "BLUETOOTH='1'" "$SMACKLEOS_USERDATA/boot.env"
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/mnt/SDCARD/smackleOS/smackleos.elf')} --dump >settings
    grep -Eq '^[[:space:]]*startup_system[[:space:]]+SNES$' settings
    grep '^device ' settings
    grep '^library ' settings
    export SMACKLEOS_ROTATE_ALERT_CHECK=1
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/mnt/SDCARD/smackleOS/smackleos.elf')} --shot "$PWD/frame.png" 2>alert.log || {
        cat alert.log >&2
        bbfatal "Launcher sleep alert rendering failed"
    }
    unset SMACKLEOS_ROTATE_ALERT_CHECK
    grep -Fxq 'PASS Rotate sleep alerts UGDSWM' alert.log || bbfatal "Launcher sleep alert check missing"
    test -s frame.png
    # File names alone exercise indexing. Never start a core in this test.
    mkdir -p "$SMACKLEOS_ROMS/NES" "$SMACKLEOS_ROMS/SNES"
    touch "$SMACKLEOS_ROMS/NES/Default.nes" "$SMACKLEOS_ROMS/SNES/First.sfc"
    saved="$SMACKLEOS_USERDATA/saved-library"
    test ! -e "$saved"
    export SMACKLEOS_ROTATE_LIBRARY_CHECK=1
    for pass in cold renamed warm damaged; do
        case "$pass" in
            renamed) mv "$SMACKLEOS_ROMS/SNES/First.sfc" "$SMACKLEOS_ROMS/SNES/Second.sfc" ;;
            damaged) printf 'truncated\n' >"$saved" ;;
        esac
        ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/mnt/SDCARD/smackleOS/smackleos.elf')} --shot "$PWD/$pass.png" 2>"$pass.log" || {
            cat "$pass.log" >&2
            bbfatal "Library check failed on $pass"
        }
        test -s "$pass.png"
        grep -Fxq 'rotate startup system: SNES' "$pass.log"
        grep -Fqx "$(printf 'smackleOS saved library 3\t%s' "$(cat "$SMACKLEOS_ROOT/VERSION")")" "$saved"
        grep -Fq "$(printf 'game\tDefault.nes\t')" "$saved"
        case "$pass" in
            cold|damaged) grep -Fq 'saved library: none to use' "$pass.log" ;;
            renamed|warm) grep -Eq 'saved library: [1-9][0-9]* of [0-9]+ shelves from it' "$pass.log" ;;
        esac
        if [ "$pass" = cold ]; then
            grep -Fq "$(printf 'game\tFirst.sfc\t')" "$saved"
        else
            grep -Fq "$(printf 'game\tSecond.sfc\t')" "$saved"
            if grep -Fq 'First.sfc' "$saved"; then bbfatal "Stale game after rename"; fi
        fi
        if [ "$pass" = renamed ]; then grep -Fq 'saved library: the card changed' "$pass.log"; fi
        if [ "$pass" = warm ]; then grep -Fq 'saved library: the card is as the shelves show it' "$pass.log"; fi
    done
    printf 'NES\nDefault.nes\n\n' >"$SMACKLEOS_ROOT/.last"
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/mnt/SDCARD/smackleOS/smackleos.elf')} --shot "$PWD/restore.png" 2>restore.log
    test -s restore.png
    grep -Fxq 'rotate startup system: NES' restore.log
    unset SMACKLEOS_ROTATE_LIBRARY_CHECK
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/mnt/SDCARD/smackleOS/smackleos.elf')} --dump >settings-after
    grep -Eq '^[[:space:]]*startup_system[[:space:]]+SNES$' settings-after
    grep -Fxq "WIFI='1'" "$SMACKLEOS_USERDATA/boot.env"
    grep -Fxq "BLUETOOTH='1'" "$SMACKLEOS_USERDATA/boot.env"
    # The resident path needs a real KMS connector. Exercise its CLI and
    # dynamic loader without attempting to access a DRM device.
    rc=0
    ${@qemu_run_binary(d, '${IMAGE_ROOTFS}', '/mnt/SDCARD/smackleOS/diatom')} >cli 2>&1 || rc=$?
    test "$rc" = 1 && grep -q 'usage: diatom' cli || bbfatal "Diatom CLI smoke test failed"
}
addtask rotate_smoke after do_rootfs before do_image

IMAGE_VERSION_SUFFIX = "-${DISTRO_VERSION}"
export E2FSPROGS_FAKE_TIME = "${REPRODUCIBLE_TIMESTAMP_ROOTFS}"
