#!/usr/bin/env python3
"""Boot the CM4 test files on QEMU virt and exercise the cm4 request."""
from pathlib import Path
import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]/"diagnostic"))
import usb
usb.COMMANDS += ("cm4",)
import vm  # noqa: E402
plain = vm.exchange


def exchange(fd, command, timeout=6):
    rows = plain(fd, command, timeout)
    if command == "buttons":
        extra = plain(fd, "cm4", timeout)
        print("cm4 request:", *extra, sep="\n  ")
        # QEMU has no CM4, so a reply here would mean a broken test.
        if "cm4-reply no-endpoint" not in extra:
            raise ValueError("unexpected CM4 report")
    return rows


vm.exchange = exchange
folder = Path(sys.argv[1])
vm.verify(folder)
vm.boot(folder)
