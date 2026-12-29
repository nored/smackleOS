#!/usr/bin/env python3
"""Test the Linux tool offline. Only --read-pair enables physical USB."""
import argparse
import base64
import gzip
import io
from pathlib import Path
import subprocess
import tempfile
import tarfile
import os
import hashlib
import re
import time
import zipfile

from reader import CACHE, YOCTO, RELEASE, verified, loaders, save_pair, SIZE

GUEST = CACHE/"vm"
FILES = {"linux":"14159c607ad9762133db41e479dafecde1d6a5fe715a8d65d292a3262e4b6bed",
         "initrd.gz":"8931fe75c6fefc90009f833afd6bb52d10e6f30d9723664eeee5f4258a7eabc3"}
BASE = ("https://deb.debian.org/debian/dists/trixie/main/installer-amd64/"
        "20250803+deb13u8/images/netboot/debian-installer/amd64/")
GZIP_DEB = "https://deb.debian.org/debian/pool/main/g/gzip/gzip_1.13-1+deb13u1_amd64.deb"
GZIP_SHA = "74cf12212beee4ab8d473bdc0107abf9e8cef737492198e2f4944a19f142b0ac"
SHELL = b"""#!/bin/sh
export PATH=/bin:/sbin:/usr/bin:/usr/sbin
mount -t proc proc /proc || exit 1
mount -t sysfs sysfs /sys || exit 1
mount -t devtmpfs devtmpfs /dev || exit 1
modprobe xhci_pci || exit 1
echo GUEST_READY
uname -m
test -d /dev/bus/usb && echo GUEST_USB_BUS
/tool --help </dev/null
echo TOOL_EXIT=$?
poweroff -f
"""


def check(fetch):
    GUEST.mkdir(parents=True, exist_ok=True)
    for name, digest in {**FILES, "gzip.deb": GZIP_SHA}.items():
        path = GUEST/name
        if not path.exists() and fetch:
            data = subprocess.check_output(["curl", "-q", "--proto", "=https", "-fsSL",
                                            "--max-time", "90", GZIP_DEB if name == "gzip.deb" else BASE+name])
            with path.open("xb") as dest:
                dest.write(verified(data, digest))
        verified(path.read_bytes(), digest)


BACKUP = SHELL.split(b"/tool --help")[0] + b"""
umask 077
stty -F /dev/ttyS1 115200 raw || exit 1
mkdir /capture || exit 1
cd /capture || exit 1
complete_pair() {
    for name in a0 a1 b0 b1; do
        test -f "$name.img" && test "$(wc -c <"$name.img")" = 61956 || return 1
    done
    for name in t0 t1; do
        test -f "$name.img" && test "$(wc -c <"$name.img")" = 4193792 || return 1
    done
    for name in u0 u1; do
        test -f "$name.img" && test "$(wc -c <"$name.img")" = 4190208 || return 1
    done
    return 0
}
report() {
    for name in a0 a1 b0 b1 t0 t1 u0 u1; do
        test ! -f "$name.img" || echo "READER FILE $name $(wc -c <"$name.img")"
    done
    grep -Eo 'CHECK_BAUD (bootrom|FDL1|FAIL)|BSL_REP_VER|incompatible partition|timeout|LIBUSB_ERROR_[A-Z_]+|connection closed|CMD_CONNECT|FDL2|read_part|Waiting for|failed|ACK|libusb_[a-z_]+|usb_recv|usb_send|device removed|FDL NOT READY|signature verification|unexpected|DISABLE_TRANSCODE|KEEP_CHARGE|BROM|Failed to open output file' /tmp/session | sort -u | sed 's/^/READER /'
}
echo WAITING_FOR_USB
# A prompt after the last command should block, never spin on EOF.
/tool --wait 300 keep_charge 1 fdl /fdl1 0x5500 fdl /fdl2 0x9EFFFE00 exec \
    path /capture \
    read_part splloader 0 4M a0.img read_part splloader_bak 0 4M a1.img \
    read_part splloader 512 4193792 t0.img read_part splloader_bak 512 4193792 t1.img \
    read_part splloader 0 4M b0.img read_part splloader_bak 0 4M b1.img \
    read_part splloader 4096 4190208 u0.img read_part splloader_bak 4096 4190208 u1.img \
    </dev/ttyS0 >/tmp/session 2>&1 &
reader=$!
(
    while :; do
        for usb in /sys/bus/usb/devices/*; do
            test -f "$usb/idVendor" || continue
            test "$(cat "$usb/idVendor")" = 1782 || continue
            test "$(cat "$usb/idProduct")" = 4d00 || continue
            echo "HANDHELD_VISIBLE"
        done
        test ! -f /tmp/session || report
        if complete_pair &&
           ! ls -l /proc/$reader/fd | grep -q '/[abtu][01].img'; then
            sleep 2
            complete_pair || continue
            echo READER CLOSED_ALL_FILES
            touch /tmp/done
            kill "$reader"
            break
        fi
        sleep 4
    done
) &
watcher=$!
wait "$reader"
rc=$?
kill "$watcher" 2>/dev/null || true
wait "$watcher" 2>/dev/null || true
echo TOOL_EXIT=$rc
report
if { test "$rc" = 0 || test -f /tmp/done; } && complete_pair; then
    cat a0.img a1.img t0.img t1.img b0.img b1.img u0.img u1.img > /pair
    sha256sum /pair
    /gzip -1c /pair | base64 >/dev/ttyS1
    sleep 1
    echo CAPTURE_COMPLETE
fi
poweroff -f
"""

def collect(args, work, destination):
    raw = destination.with_name(destination.name + "-wire").resolve()
    raw.mkdir(mode=0o700, exist_ok=False)
    if "," in str(raw):
        raise ValueError("unsupported path")
    args += ["-device","usb-host,bus=xhci.0,vendorid=0x1782,productid=0x4d00,guest-reset=off,pcap="+str(raw/"reader.pcap"),
             "-trace", "enable=usb_host_req_*,file="+str(work/"usb.trace")]
    until = time.monotonic() + 1800
    console = work/"console"
    with console.open("wb") as out, subprocess.Popen(args, cwd=work, stdin=subprocess.DEVNULL,
                                                      stdout=out, stderr=out) as proc:
        seen = set()
        try:
            while proc.poll() is None:
                if time.monotonic() > until:
                    raise TimeoutError("guest timeout")
                for msg in console.read_bytes().splitlines():
                    if msg not in seen and re.fullmatch(rb"(GUEST_READY|GUEST_USB_BUS|WAITING_FOR_USB|HANDHELD_VISIBLE|WINDOW [01] +[0-9]+|TOOL_EXIT=[0-9]+|READER [a-zA-Z0-9 _]+|CAPTURE_COMPLETE)", msg):
                        print(msg.decode(), flush=True)
                        seen.add(msg)
                time.sleep(0.5)
        finally:
            if proc.poll() is None:
                proc.kill()
                proc.wait()
    result = console.read_bytes()
    for msg in result.splitlines():
        if msg not in seen and re.fullmatch(rb"(TOOL_EXIT=[0-9]+|WINDOW [01] +[0-9]+|READER [a-zA-Z0-9 _]+|CAPTURE_COMPLETE)", msg):
            print(msg.decode())
    if proc.returncode or b"CAPTURE_COMPLETE" not in result:
        if b"WAITING_FOR_USB" not in result:
            print("Guest did not reach USB wait")
        raise SystemExit("No complete read pair")
    data = base64.b64decode(b"".join((work/"sample").read_bytes().split()), validate=True)
    with gzip.GzipFile(fileobj=io.BytesIO(data)) as gz:
        pair = gz.read(5*SIZE + 1)
    if hashlib.sha256(pair).hexdigest().encode()+b"  /pair" not in result:
        raise ValueError("guest checksum mismatch")
    with (raw/"overlap.bin").open("xb") as file:
        file.write(pair)
        file.flush()
        os.fsync(file.fileno())
    save_overlaps(pair, destination)


def save_overlaps(pair, destination):
    # The release tool shortens reads starting with DHTB. Read the rest
    # independently, with overlap. Never add filler from a reference.
    stream = io.BytesIO(pair)
    runs = []
    for offset in (512, 4096):
        heads = [stream.read(61956) for _ in range(2)]
        bodies = []
        for head in heads:
            tail = stream.read(SIZE - offset)
            if (len(tail) != SIZE - offset or not head.startswith(b"DHTB") or
                    head[offset:] != tail[:len(head)-offset]):
                raise ValueError("device reads disagree in the overlap")
            bodies.append(head[:offset] + tail)
        runs.append(b"".join(bodies))
    if stream.read(1) or runs[0] != runs[1]:
        raise ValueError("inconsistent read pairs")
    save_pair(runs[0], destination)
    save_pair(runs[1], destination.with_name(destination.name + "-repeat"))
    print("Both independent reads agree for each window in this USB session")


def boot(tool, script, check_channel=False, destination=None):
    with tempfile.TemporaryDirectory() as d:
        work = Path(d)
        deb = verified((GUEST/"gzip.deb").read_bytes(), GZIP_SHA)
        tar = subprocess.check_output(["bsdtar", "-xOf", "-", "data.tar.xz"], input=deb)
        with tarfile.open(fileobj=io.BytesIO(tar)) as src:
            gzip_bin = src.extractfile("./usr/bin/gzip").read()
        for name, blob in (("tool", tool), ("test", script), ("gzip", gzip_bin)):
            (work/name).write_bytes(blob)
            (work/name).chmod(0o700)
        listing = b"tool\ntest\ngzip\n"
        if destination:
            firmware = loaders()
            (work/"fdl1").write_bytes(firmware[:60068])
            (work/"fdl2").write_bytes(firmware[60068:])
            listing += b"fdl1\nfdl2\n"
        archive = subprocess.check_output(["cpio","-o","-H","newc"], input=listing, cwd=work)
        base = (GUEST/"initrd.gz").read_bytes()
        (work/"ram.gz").write_bytes(base + bytes(-len(base)%4) + gzip.compress(archive, mtime=0))
        args = ["qemu-system-x86_64", "-machine","q35", "-accel","tcg", "-cpu","max",
                "-m","768", "-smp","1", "-nodefaults","-display","none","-monitor","none",
                "-no-reboot","-nic","none","-serial","stdio", "-device","qemu-xhci,id=xhci",
                "-kernel",GUEST/"linux","-initrd",work/"ram.gz",
                "-append","console=ttyS0 rdinit=/test loglevel=3 panic=-1"]
        if check_channel or destination:
            args += ["-serial", "file:"+str(work/"sample")]
        if destination:
            return collect(args, work, destination)
        output = subprocess.check_output(args, cwd=work, stdin=subprocess.DEVNULL, timeout=100)
        if check_channel:
            data = (work/"sample").read_bytes()
            if not data or gzip.decompress(base64.b64decode(data)) != bytes(8388608):
                raise ValueError("guest data path failed")
            print("PASS 8 MiB synthetic readback")
        return output


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fetch", action="store_true")
    parser.add_argument("--checkout", action="store_true")
    parser.add_argument("--check-channel", action="store_true")
    parser.add_argument("--read-pair", type=Path, help="enable download-port passthrough to capture two boot windows into a new private directory")
    args = parser.parse_args()
    os.umask(0o077)
    if args.read_pair and (args.fetch or args.checkout or args.check_channel or args.read_pair.exists()):
        parser.error("read-pair requires a new directory and no other options")
    check(args.fetch)
    if args.checkout:
        tool = verified((YOCTO.parent/"checkout/tools/spd_dump/spd_dump").read_bytes(),
                        "5740b3815b6d16f4d6ab37d101544c12feb5f751069c98cafd0adca010be721b")
    else:
        with zipfile.ZipFile(io.BytesIO(verified((YOCTO.parent/"analysis/spl-flasher.zip").read_bytes(), RELEASE))) as z:
            tool = z.read("spl-flasher/spd_dump-linux")
    if args.read_pair:
        boot(tool, BACKUP, destination=args.read_pair)
        raise SystemExit(0)
    test = SHELL
    if args.check_channel:
        test = SHELL.replace(b"poweroff -f", b"""
ls -l /dev/ttyS1
stty -F /dev/ttyS1 115200 raw
dd if=/dev/zero bs=1024 count=8192 | /gzip -c | base64 >/dev/ttyS1
sleep 1
echo CHANNEL_TEST
poweroff -f""")
    result = boot(tool, test, args.check_channel)
    for line in result.splitlines():
        if line.startswith((b"GUEST_",b"x86_64",b"TOOL_EXIT=",b"[",b"Usage:")) or b"read_part " in line:
            print(line[:140].decode("ascii","replace"))
    if not all(token in result for token in (b"GUEST_READY", b"x86_64", b"GUEST_USB_BUS", b"TOOL_EXIT=", b"read_part")):
        raise SystemExit("Incomplete help test")
