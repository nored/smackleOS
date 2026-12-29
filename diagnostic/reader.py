#!/usr/bin/env python3
"""Build/check the macOS recovery reader or collect one private read pair."""
import argparse
import hashlib
import io
import os
from pathlib import Path
import subprocess
import sys
import time
import tarfile
import tempfile
import zipfile

HERE = Path(__file__).resolve().parent
YOCTO = HERE.parent
CACHE = YOCTO/".cache/review/usb-host"
REF = "ff12d488e3d863e038e54a3fb6bcdb0ff58548ba"
URL = "https://codeload.github.com/ilyakurdyukov/spreadtrum_flash/tar.gz/" + REF
PACKAGE = "a0696e99b72e356a9de5ece485f47551de8e4d8016fc591ce8f14afa90c93221"
RELEASE = "9574c1d8016ad3762310a7877482f09b8c63886e86ca4fd9b23a26ee283c237c"
ORIGINAL = "83b60d6731b4157e089c30056d63d4dcba3b2e5c62ced364cdf16d3701f9357d"
SIZE = 4194304


def verified(data, sha):
    if hashlib.sha256(data).hexdigest() != sha:
        raise ValueError("unexpected input digest")
    return data


def prepare(work, fetch=False, simulate=False):
    path = CACHE/"ref.tar.gz"
    if not path.exists() and fetch:
        data = subprocess.check_output(["curl", "-q", "--proto", "=https", "-fsSL",
                                        "--max-time", "40", URL])
        CACHE.mkdir(parents=True, exist_ok=True)
        with path.open("xb") as dst:
            dst.write(verified(data, PACKAGE))
    with tarfile.open(fileobj=io.BytesIO(verified(path.read_bytes(), PACKAGE))) as src:
        def member(name):
            return src.extractfile("spreadtrum_flash-" + REF + "/" + name).read()
        # Only the Unlicense reference's USB framing and RAM transfer helper.
        # Exclude its command dispatcher, logging of device output and all disk I/O.
        lines = member("spd_dump.c").decode().splitlines(keepends=True)
        header = "".join(lines[:534] + lines[536:557] + lines[588:609])
        (work/"framing.h").write_text(header)
        (work/"spd_cmd.h").write_bytes(member("spd_cmd.h"))
    cc = "/Library/Developer/CommandLineTools/usr/bin/clang"
    subprocess.run([cc, "-isysroot", "/Library/Developer/CommandLineTools/SDKs/MacOSX.sdk",
                    "-std=c11", "-D_DARWIN_C_SOURCE", "-Wall", "-Wextra", "-Werror", "-Wno-unused-function",
                    "-O2", "-I"+str(work), "-I/opt/homebrew/opt/libusb/include",
                    str(HERE/("simulate-reader.c" if simulate else "stock-reader.c")),
                    "/opt/homebrew/opt/libusb/lib/libusb-1.0.dylib",
                    "-o", str(work/"reader")], check=True)
    return work/"reader"


def loaders():
    raw = verified((YOCTO.parent/"analysis/spl-flasher.zip").read_bytes(), RELEASE)
    with zipfile.ZipFile(io.BytesIO(raw)) as z:
        return b"".join(z.read("spl-flasher/fdl%d-dl.bin" % n) for n in (1, 2))


def save_pair(data, dest):
    if len(data) != 2 * SIZE:
        raise ValueError("truncated capture")
    pair = data[:SIZE], data[SIZE:]
    if any(b[:4] != b"DHTB" for b in pair):
        raise ValueError("unexpected content in boot area")
    dest.mkdir(mode=0o700, exist_ok=False)
    for i, body in enumerate(pair):
        with (dest/("boot%d.img" % i)).open("xb") as f:
            f.write(body)
            f.flush()
            os.fsync(f.fileno())
        if (dest/("boot%d.img" % i)).read_bytes() != body:
            raise OSError("readback of host copy failed")
    print("Both 4 MiB windows match stock reference" if all(
        hashlib.sha256(b).hexdigest() == ORIGINAL for b in pair)
        else "At least one window differs from stock. Preserve both and investigate.")
    print("Device capacity and independent second read still required.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=["check", "inventory", "read-pair"])
    parser.add_argument("--fetch", action="store_true", help="acquire pinned public framing source")
    parser.add_argument("--new-directory", type=Path)
    args = parser.parse_args()
    if args.action == "read-pair" and (not args.new_directory or args.new_directory.exists()):
        parser.error("read-pair requires a fresh --new-directory")
    os.umask(0o077)
    with tempfile.TemporaryDirectory() as d:
        reader = prepare(Path(d), args.fetch)
        if args.action == "inventory":
            subprocess.run([reader, "inventory"], check=True, timeout=10)
            return
        firmware = loaders()
        subprocess.run([reader, "check"], input=firmware, check=True, timeout=10)
        if args.action == "check":
            print("PASS native reader and pinned stock service loaders, no USB session")
            return
        for action in ("read-pair", "rescan"):
            log = Path(d)/action
            with log.open("wb") as stream:
                proc = subprocess.run([reader, action], input=firmware,
                                      stdout=subprocess.PIPE, stderr=stream, timeout=480)
                data = proc.stdout
            sys.stderr.buffer.write(log.read_bytes())
            if proc.returncode == 0:
                save_pair(data, args.new_directory)
                return
            stage = log.read_bytes()
            if (action == "rescan" or data or b"Sending verified" in stage
                    or not any(marker in stage for marker in (b"LIBUSB_ERROR_IO", b"LIBUSB_ERROR_PIPE", b"connection closed"))):
                sys.exit("Reader stopped. No complete pair.")
            time.sleep(0.35)


if __name__ == "__main__":
    main()
