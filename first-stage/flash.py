#!/usr/bin/env python3
"""Write the first stage bootloader to eMMC boot0 and verify it.

boot1 is always written with the owner's stock backup in the same session,
because the vendor service loader can mirror a boot0 write into boot1.
Without --write everything runs against a simulated handheld, no USB."""
import argparse
import base64
import gzip
import hashlib
import io
from pathlib import Path
import re
import subprocess
import sys
import tarfile
import tempfile
import time
import zipfile

HERE = Path(__file__).resolve().parent
YOCTO = HERE.parent
sys.path.insert(0, str(YOCTO/"diagnostic"))
from original import GUEST, GZIP_SHA, SHELL, check  # noqa: E402
from reader import RELEASE, loaders, verified  # noqa: E402

SIZE = 4 << 20
NEW_SHA = "3ad93994cd94febc1404cace1554a786f347d7646419166ab9ee0d6becb200eb"
STOCK_SHA = "83b60d6731b4157e089c30056d63d4dcba3b2e5c62ced364cdf16d3701f9357d"
BACKUP = YOCTO.parent/"owner-recovery/full-boot-areas-2026-12-27"
TAIL = SIZE - 512

SCRIPT = SHELL.split(b"/tool --help")[0] + b"""
stty -F /dev/ttyS1 115200 raw || exit 1
mkdir /capture && cd /capture || exit 1
complete() {
    for n in h0 h1; do test -f $n.img && test "$(wc -c <$n.img)" -ge 512 || return 1; done
    for n in t0 t1; do test -f $n.img && test "$(wc -c <$n.img)" = 4193792 || return 1; done
}
echo WAITING_FOR_USB
tries=0
while :; do
/tool --wait 300 keep_charge 1 fdl /fdl1 0x5500 fdl /fdl2 0x9EFFFE00 exec skip_confirm 1 path /capture \\
    write_part splloader /boot0 write_part splloader_bak /boot1 \\
    read_part splloader 0 4M h0.img read_part splloader_bak 0 4M h1.img \\
    read_part splloader 512 4193792 t0.img read_part splloader_bak 512 4193792 t1.img \\
    </dev/ttyS0 >/tmp/session 2>&1 &
reader=$!
while kill -0 $reader 2>/dev/null; do
    if complete && ! ls -l /proc/$reader/fd | grep -q '/[ht][01].img'; then
        sleep 2; kill $reader; break
    fi
    sleep 1
done
wait $reader
rc=$?
# This is also what the tool reports when no handheld appeared in time.
tries=$((tries+1))
grep -q 'libusb_open_device failed' /tmp/session && ! complete && [ "$(cut -d. -f1 /proc/uptime)" -lt 2700 ] || break
echo "LOG no handheld yet, waiting again $tries"
sleep 2
done
echo TOOL_EXIT=$rc
tail -n 12 /tmp/session | tr -cd '\\012\\040-\\176' | sed 's/^/LOG /'
if complete; then
    for n in h0 h1; do dd if=$n.img of=$n.512 bs=512 count=1 2>/dev/null; done
    cat h0.512 t0.img h1.512 t1.img >/pair
    echo "PAIR $(sha256sum </pair)"
    /gzip -1c /pair | base64 >/dev/ttyS1
    sleep 1
    echo CAPTURE_COMPLETE
fi
poweroff -f
"""

# Stand-in for spd_dump in the simulation. Mode: ok, mirror, fail or flaky.
FAKE = b"""#!/bin/sh
mode=MODE
if [ $mode = flaky ] && [ ! -f /flaked ]; then touch /flaked; echo libusb_open_device failed; exit 1; fi
while [ $# -gt 0 ]; do
    case $1 in
    write_part)
        [ $mode = fail ] || cp $3 /flash.$2
        [ $mode != mirror ] || [ $2 != splloader ] || cp $3 /flash.splloader_bak
        shift 3;;
    read_part) dd if=/flash.$2 of=$5 bs=512 skip=$(($3/512)) 2>/dev/null; shift 5;;
    *) shift;;
    esac
done
read wait
"""


def image(path, digest):
    data = verified(path.read_bytes(), digest)
    if len(data) != SIZE:
        raise ValueError("image is not 4 MiB")
    return data


def run(tool, boot0, boot1, extra, usb):
    firmware = loaders()
    deb = verified((GUEST/"gzip.deb").read_bytes(), GZIP_SHA)
    tar = subprocess.check_output(["bsdtar", "-xOf", "-", "data.tar.xz"], input=deb)
    with tarfile.open(fileobj=io.BytesIO(tar)) as src:
        gz = src.extractfile("./usr/bin/gzip").read()
    files = {"tool": tool, "test": SCRIPT, "gzip": gz, "fdl1": firmware[:60068],
             "fdl2": firmware[60068:], "boot0": boot0, "boot1": boot1, **extra}
    with tempfile.TemporaryDirectory() as d:
        work = Path(d)
        for name, blob in files.items():
            (work/name).write_bytes(blob)
            (work/name).chmod(0o700)
        archive = subprocess.check_output(["cpio", "-o", "-H", "newc"], cwd=work,
                                          input="\n".join(files).encode()+b"\n",
                                          stderr=subprocess.DEVNULL)
        base = (GUEST/"initrd.gz").read_bytes()
        (work/"ram.gz").write_bytes(base + bytes(-len(base) % 4) + gzip.compress(archive, mtime=0))
        args = ["qemu-system-x86_64", "-machine", "q35", "-accel", "tcg", "-cpu", "max",
                "-m", "768", "-smp", "1", "-nodefaults", "-display", "none", "-monitor", "none",
                "-no-reboot", "-nic", "none", "-serial", "stdio", "-device", "qemu-xhci,id=xhci",
                "-kernel", GUEST/"linux", "-initrd", work/"ram.gz",
                "-append", "console=ttyS0 rdinit=/test loglevel=3 panic=-1",
                "-serial", "file:"+str(work/"sample")]
        if usb:
            args += ["-device", "usb-host,bus=xhci.0,vendorid=0x1782,productid=0x4d00,guest-reset=off"]
        console = work/"console"
        # stdin must stay open and silent: the tool prompts after its last command.
        with console.open("wb") as out, subprocess.Popen(args, stdin=subprocess.PIPE,
                                                         stdout=out, stderr=out) as proc:
            until, shown = time.monotonic() + 3600, 0
            try:
                while True:
                    ended = proc.poll() is not None
                    lines = console.read_bytes().split(b"\n")
                    for line in lines[shown:-1]:
                        line = line.strip()
                        if re.match(rb"(GUEST_READY|WAITING_FOR_USB|TOOL_EXIT|LOG |PAIR |CAPTURE_COMPLETE)", line):
                            print(line.decode("ascii", "replace"), flush=True)
                    shown = max(shown, len(lines) - 1)
                    if ended:
                        break
                    if time.monotonic() > until:
                        raise TimeoutError("guest timeout")
                    time.sleep(0.5)
            finally:
                if proc.poll() is None:
                    proc.kill()
        text = console.read_bytes()
        if b"CAPTURE_COMPLETE" not in text:
            raise RuntimeError("no complete readback")
        pair = gzip.decompress(base64.b64decode(b"".join((work/"sample").read_bytes().split()), validate=True))
    if b"PAIR " + hashlib.sha256(pair).hexdigest().encode() not in text or len(pair) != 2*SIZE:
        raise RuntimeError("readback was damaged in transfer")
    return pair[:SIZE], pair[SIZE:]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write", action="store_true", help="write to the connected handheld")
    parser.add_argument("--restore", action="store_true", help="put the stock backup into boot0")
    parser.add_argument("--simulate", choices=("ok", "mirror", "fail", "flaky"), default="mirror")
    args = parser.parse_args()
    check(False)
    stock = [image(BACKUP/f"boot{i}.img", STOCK_SHA) for i in (0, 1)]
    boot0 = stock[0] if args.restore else image(YOCTO/"out/first-stage/rotate-spl-cm4.img", NEW_SHA)
    if args.write:
        with zipfile.ZipFile(io.BytesIO(verified((YOCTO.parent/"analysis/spl-flasher.zip").read_bytes(), RELEASE))) as z:
            tool = z.read("spl-flasher/spd_dump-linux")
        extra = {}
    else:
        print("SIMULATION", args.simulate)
        tool = FAKE.replace(b"MODE", args.simulate.encode(), 1)
        extra = {"flash.splloader": stock[0], "flash.splloader_bak": stock[1]}
    try:
        got = run(tool, boot0, stock[1], extra, args.write)
    except Exception as error:
        raise SystemExit(f"NOT VERIFIED ({error}). boot0 and boot1 may be partly written.")
    good = [got[0] == boot0, got[1] == stock[1]]
    print("boot0 readback", "matches" if good[0] else "DIFFERS")
    print("boot1 readback", "matches stock" if good[1] else "DIFFERS")
    if not all(good):
        raise SystemExit("VERIFY FAILED")
    print("VERIFIED")


if __name__ == "__main__":
    main()
