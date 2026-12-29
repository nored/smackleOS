#!/usr/bin/env python3
"""Boot the deployed files on QEMU virt. No storage or network devices."""
import argparse
import hashlib
import os
from pathlib import Path
import select
import subprocess
import time
import tty

from usb import exchange


def verify(folder):
    paths = ["probe.fat", "boot/Image", "boot/ums512-rg-rotate.dtb",
             "boot/initramfs.cpio.gz", "boot/extlinux/extlinux.conf"]
    manifest = (folder/"SHA256SUMS").read_text().splitlines()
    if (folder/"probe-reference.staging").exists():
        paths.append("probe-reference.staging")
    expected = []
    for path in paths:
        h = hashlib.sha256()
        with (folder/path).open("rb") as src:
            for part in iter(lambda: src.read(1048576), b""):
                h.update(part)
        expected.append(f"{h.hexdigest()}  {path}")
    if expected != manifest:
        raise ValueError("incomplete or modified payload")
    print(*expected, sep="\n")


def boot(folder):
    args = ["qemu-system-aarch64", "-machine", "virt", "-cpu", "cortex-a57",
            "-accel", "tcg", "-m", "1024", "-smp", "2", "-nodefaults",
            "-display", "none", "-nic", "none", "-monitor", "none",
            "-serial", "stdio", "-no-reboot", "-kernel", folder/"boot/Image",
            "-initrd", folder/"boot/initramfs.cpio.gz",
            "-append", "console=ttyAMA0 rdinit=/init ro panic=-1 loglevel=4"]
    master, slave = os.openpty()
    tty.setraw(slave)
    try:
        with subprocess.Popen(args, stdin=slave, stdout=slave) as guest:
            try:
                end = time.monotonic() + 90
                log = bytearray()
                while b"RGSD VM READY\n" not in log.replace(b"\r\n", b"\n"):
                    if time.monotonic() > end or guest.poll() is not None:
                        raise RuntimeError("no diagnostic init in guest")
                    if select.select([master], [], [], 0.5)[0]:
                        log.extend(os.read(master, 8192))
                        if len(log) > 1024**2:
                            raise RuntimeError("unexpected console output")
                tty.setraw(slave)
                print("Guest init ready", flush=True)
                exchange(master, "ping")
                status = exchange(master, "status")
                keys = exchange(master, "buttons")
                print(*status, *keys, sep="\n")
                if not any(row.startswith("kernel /proc/sys/kernel/osrelease 7.1") for row in status):
                    raise ValueError("unexpected guest kernel")
                if "media unavailable" not in status or "buttons pad unavailable" not in keys:
                    raise ValueError("unexpected QEMU hardware report")
                print("PASS QEMU virt PID 1 and serial protocol. No board hardware tested.")
            except Exception:
                print(log[-4096:].decode("ascii", "replace"))
                raise
            finally:
                guest.terminate()
                try:
                    guest.wait(4)
                except subprocess.TimeoutExpired:
                    guest.kill()
    finally:
        os.close(master)
        os.close(slave)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    folder = parser.parse_args().folder
    verify(folder)
    boot(folder)
