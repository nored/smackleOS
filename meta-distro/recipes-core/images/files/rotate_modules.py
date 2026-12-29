"""Check the installed kernel modules after OE's final depmod pass."""
from pathlib import Path
import re


PADS = {
    "kernel/drivers/input/joystick/xpad.ko",
    "kernel/drivers/hid/hid-playstation.ko",
    "kernel/drivers/hid/hid-sony.ko",
    "kernel/drivers/hid/hid-nintendo.ko",
}
RADIO = {"kernel/drivers/net/wireless/unisoc/" + name + ".ko"
         for name in ("sc23xx_wlan", "sc23xx_wlan_sdio", "sc23xx_wlan_sipc")}
USB_AUDIO = "kernel/sound/usb/snd-usb-audio.ko"
REQUIRED = PADS | RADIO | {USB_AUDIO, "kernel/net/bluetooth/hidp/hidp.ko", "kernel/net/bluetooth/rfcomm/rfcomm.ko"}


def check(root, deploy):
    release = (deploy/"rotate-kernel.release").read_text().strip()
    if not re.fullmatch(r"[0-9][A-Za-z0-9.+_-]*", release):
        raise ValueError("Invalid kernel release")
    directory = root/"lib/modules"
    if {p.name for p in directory.iterdir()} != {release}:
        raise ValueError("Expected modules only for " + release)
    base = directory/release
    if base.is_symlink() or not base.resolve().is_relative_to(root.resolve()):
        raise ValueError("Module directory outside rootfs")
    order = (deploy/"rotate-modules.order").read_bytes()
    if (base/"modules.order").read_bytes() != order:
        raise ValueError("Installed modules.order differs from the kernel package")
    paths = order.decode().splitlines()
    expected = set(paths)
    if len(paths) != len(expected) or not REQUIRED <= expected:
        raise ValueError("Duplicate entries or missing gamepad, USB audio, Wi-Fi or Bluetooth modules in modules.order")
    files = {str(p.relative_to(base)) for p in base.rglob("*.ko*") if p.is_file()}
    if expected != files:
        raise ValueError("Wrong installed modules: " + repr(sorted(expected ^ files)))
    for path in sorted(expected):
        module = base/path
        if module.is_symlink() or not module.resolve().is_relative_to(base.resolve()):
            raise ValueError("Invalid module path " + path)
        data = module.read_bytes()
        # ELF64 little-endian ET_REL, EM_AARCH64, with this kernel's UTS_RELEASE.
        if (not data.startswith(b"\x7fELF\x02\x01") or data[16:20] != b"\x01\x00\xb7\x00"
                or b"vermagic=" + release.encode() + b" " not in data):
            raise ValueError("Wrong module architecture or release " + path)
    for name in ("modules.builtin", "modules.builtin.modinfo", "modules.dep.bin",
                 "modules.alias.bin", "modules.builtin.bin"):
        if not (base/name).stat().st_size:
            raise ValueError("Empty kernel module index " + name)
    seen = set()
    for line in (base/"modules.dep").read_text().splitlines():
        path, sep, deps = line.partition(":")
        if not sep or path in seen or set(deps.split()) - expected:
            raise ValueError("Invalid module dependency line " + line)
        if path.endswith(("/sc23xx_wlan_sdio.ko", "/sc23xx_wlan_sipc.ko")):
            if "kernel/drivers/net/wireless/unisoc/sc23xx_wlan.ko" not in deps.split():
                raise ValueError("Missing SC23xx core dependency")
        seen.add(path)
    if seen != expected:
        raise ValueError("Incomplete depmod inventory")
    aliases = {line.split()[-1].replace("-", "_") for line in
               (base/"modules.alias").read_text().splitlines() if line.startswith("alias ")}
    with (base/"modules.alias").open() as stream:
        if not any(line.startswith("alias of:") and "Csprd,sc2355-sdio-wifi" in line
                   and line.rstrip().endswith(" sc23xx_wlan_sdio") for line in stream):
            raise ValueError("Missing SC2355 device tree module alias")
    for path in PADS | {USB_AUDIO}:
        if Path(path).stem.replace("-", "_") not in aliases:
            raise ValueError("Missing hotplug alias for " + path)
