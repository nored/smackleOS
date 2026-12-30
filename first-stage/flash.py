#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Install the smackleOS first stage loader on an Anbernic RG Rotate over USB.

Start it without arguments and follow the steps. It saves the original loader,
checks the copy, asks once and then writes. It can also put the original back.

For education and research, as is, without any warranty. You use it at your
own risk. A wrong write can leave the handheld unable to start.

The handheld has two boot areas of 4 MiB. The loader goes into the first one.
The second one is written with its own backup in the same session, because the
vendor service loader can copy a write to the first area into the second. No
other part of the internal storage is written. Every write is read back and
compared.

It runs on Windows and Linux on x86-64 and on macOS. The USB program for each of
them is in the folder parts."""
import argparse
import contextlib
import hashlib
import os
from pathlib import Path
import platform
import re
import shutil
import subprocess
import sys
import tempfile
import time

SIZE = 4 << 20
HEAD = 512
HERE = Path(__file__).resolve().parent
WINDOWS = os.name == "nt"
IMAGE = "3ad93994cd94febc1404cace1554a786f347d7646419166ab9ee0d6becb200eb"
# The USB program and the two download loaders of the V1.44 stock firmware.
PARTS = {
    "spd_dump-macos": "21f538a9961b495422942f89476e40492c9d37a06d7729d67b069f750f47c61e",
    "spd_dump-linux": "ace927803ce667e619250de0fc2c1b455471956a321e0bb7ce6d7a6b24df8292",
    "spd_dump.exe": "a7d3fbb525bda106bad68f3671c5641b3bcfbd0fc6e6b6d529cd9a79671ff4b1",
    "libusb-1.0.dll": "0d07ff62b5490157e52e67d2f08b45ef0a86783795fe06f5166ec7292e38908c",
    "fdl1-dl.bin": "367f85f177e17b5568677f18da047e6f9bf320804591dd5e5ab32f9bee03ec43",
    "fdl2-dl.bin": "8ee9dde679aeb0e6b3cf065bcc790364aa6b2b53535124716c56a0bef777ce7c",
}

# Stand-in for the USB program. ok: writes land. mirror: a write to the first
# area also lands in the second. fail: nothing is written. flaky: no handheld
# at the first try. silent: no answer at the first try. noisy: two reads of the
# same data differ. broken: the USB program fails without contact.
FAKE = r"""
import pathlib, shutil, sys, time
mode, args = sys.argv[1], sys.argv[2:]
flash = {n: pathlib.Path("flash." + n) for n in ("splloader", "splloader_bak")}
if mode == "flaky" and not pathlib.Path("flaked").exists():
    pathlib.Path("flaked").touch()
    sys.exit("libusb_open_device failed")
if mode == "broken":
    sys.exit("broken")
if mode == "silent" and not pathlib.Path("flaked").exists():
    pathlib.Path("flaked").touch()
    sys.exit("usb_send failed : LIBUSB_ERROR_TIMEOUT")
print("SEND fdl1-dl.bin to 0x5500", flush=True)
while args:
    word = args.pop(0)
    if word == "write_part":
        name, source = args.pop(0), args.pop(0)
        for step in range(1, 5):
            print(f"[{'=' * 10 * step:<40}]{25.0 * step:6.1f}% Speed:  1.00Mb/s", end="\\r", flush=True)
            time.sleep(0.3)
        if mode != "fail":
            shutil.copy(source, flash[name])
        if mode == "mirror" and name == "splloader":
            shutil.copy(source, flash["splloader_bak"])
    elif word == "read_part":
        name, start, _, target = (args.pop(0) for _ in range(4))
        data = flash[name].read_bytes()
        data = data[:61956] if start == "0" else data[512:]
        if mode == "noisy" and target == "u0.img":
            data = data[:-1] + bytes([data[-1] ^ 1])
        pathlib.Path(target).write_bytes(data)
time.sleep(3600)
"""


class Stop(Exception):
    pass


class NoContact(Stop):
    """The handheld never received the download loaders, so nothing was written."""


class Bar:
    """A progress bar in a terminal, a line for every tenth elsewhere."""

    def __init__(self, label):
        self.label, self.last, self.live = label, -1, sys.stdout.isatty()

    def show(self, share):
        percent = max(self.last, min(100, int(share * 100)))
        if percent == self.last:
            return
        if self.live:
            full = percent * 30 // 100
            print(f"\r  {self.label:<13} [{'#' * full}{'.' * (30 - full)}] {percent:3d}%",
                  end="\n" if percent == 100 else "", flush=True)
        elif percent // 10 > self.last // 10:
            print(f"  {self.label} {percent}%", flush=True)
        self.last = percent


def digest(data):
    return hashlib.sha256(data).hexdigest()


def verified(name, data, want):
    if digest(data) != want:
        raise Stop(f"{name} does not match its checksum")
    return data


def boot_area(name, data):
    """Check the size, the DHTB header and the checksum in it."""
    length = int.from_bytes(data[0x30:0x34], "little")
    if len(data) != SIZE or data[:4] != b"DHTB" or not 0 < length <= SIZE - HEAD:
        raise Stop(f"{name} is not a 4 MiB boot area")
    if data[8:40] != hashlib.sha256(data[HEAD:HEAD + length]).digest():
        raise Stop(f"{name} fails the checksum in its header")
    return data


def parts(names):
    return {name: verified(name, (HERE/"parts"/name).read_bytes(), PARTS[name])
            for name in names}


def usb_program():
    x86 = platform.machine().lower() in ("x86_64", "amd64")
    if sys.platform == "darwin":
        return ["spd_dump-macos"]
    if WINDOWS and x86:
        return ["spd_dump.exe", "libusb-1.0.dll"]
    if sys.platform.startswith("linux") and x86:
        return ["spd_dump-linux"]
    raise Stop("this computer is not supported. Use macOS, or Windows or Linux on x86-64")


@contextlib.contextmanager
def work_folder():
    """A temporary folder. Windows can keep a file of an ended program busy."""
    folder = tempfile.mkdtemp()
    try:
        yield folder
    finally:
        shutil.rmtree(folder, ignore_errors=True)


def session(areas, flash, mode):
    """Write the given areas, if any, and return what both boot areas hold.

    The USB program shortens a read that starts with a DHTB header. The header
    comes from h0 and h1, the rest from reads that start after it. The rest is
    read twice, and both reads have to agree."""
    program = [] if mode else usb_program()
    files = parts(["fdl1-dl.bin", "fdl2-dl.bin"] + program)
    for name, area in zip(("boot0", "boot1"), areas or ()):
        files[name] = area
    if mode:
        files["fake.py"] = FAKE.encode()
        files["flash.splloader"] = files["flash.splloader_bak"] = flash
    rest = str(SIZE - HEAD)
    args = ["--wait", "300", "keep_charge", "1", "fdl", "fdl1-dl.bin", "0x5500",
            "fdl", "fdl2-dl.bin", "0x9EFFFE00", "exec"]
    if areas:
        args += ["skip_confirm", "1", "write_part", "splloader", "boot0",
                 "write_part", "splloader_bak", "boot1"]
    for target, start, size in (("h", "0", "4M"), ("t", "512", rest), ("u", "512", rest)):
        for number, part in enumerate(("splloader", "splloader_bak")):
            args += ["read_part", part, start, size, f"{target}{number}.img"]
    until = time.monotonic() + 2700
    with work_folder() as folder:
        work = Path(folder)
        for name, data in files.items():
            (work/name).write_bytes(data)
        if mode:
            command = [sys.executable, str(work/"fake.py"), mode]
        else:
            command = [str(work/program[0])]
            (work/program[0]).chmod(0o700)
            for path in HERE.glob("python/vcruntime140*.dll") if WINDOWS else ():
                shutil.copy(path, work)
        wanted = [f"{t}{n}.img" for t in "htu" for n in (0, 1)]

        def sizes():
            return [(work/n).stat().st_size if (work/n).exists() else 0 for n in wanted]

        def progress(now):
            """The share written and the share read. The USB program reports each
            write in percent. Reads show in the size of their files."""
            seen = [float(n) for n in re.findall(rb"\]\s*([\d.]+)%", (work/"session").read_bytes())]
            ended = seen.count(100)
            writing = (min(2, ended) + (seen[-1] / 100 if seen and seen[-1] < 100 else 0)) / 2
            return min(1, writing), sum(now[2:]) / (4 * (SIZE - HEAD))

        def complete(now):
            return min(now[:2]) >= HEAD and all(n == SIZE - HEAD for n in now[2:])

        told = False
        if not mode:
            print(CONNECT, flush=True)
        while True:
            # stdin stays open and silent: the program prompts after its last command.
            with (work/"session").open("wb") as log, subprocess.Popen(
                    command + args, cwd=work, stdin=subprocess.PIPE, stdout=log,
                    stderr=log) as run:
                try:
                    last, since, found = None, time.monotonic(), False
                    while run.poll() is None:
                        if not found and b"SEND " in (work/"session").read_bytes():
                            found = True
                            print(FOUND, flush=True)
                            bars = Bar("Writing"), Bar("Reading back" if areas else "Reading")
                        now = sizes()
                        if found:
                            wrote, read = progress(now)
                            if areas:
                                bars[0].show(1 if any(now) else wrote)
                            if any(now):
                                bars[1].show(read)
                        if now != last:
                            last, since = now, time.monotonic()
                        if complete(now) and time.monotonic() - since > 4:
                            break
                        if time.monotonic() > until + 900:
                            raise Stop("the USB program did not finish")
                        time.sleep(0.5)
                finally:
                    if run.poll() is None:
                        run.kill()
                        run.wait()
            text = (work/"session").read_bytes().decode("ascii", "replace")
            if complete(sizes()):
                break
            # Without the download loaders in memory the handheld cannot write.
            contact = "SEND " in text or any(sizes())
            absent = "libusb_open_device failed" in text
            silent = not contact and "LIBUSB_ERROR_TIMEOUT" in text
            if silent and time.monotonic() < until:
                if not told:
                    print(NO_ANSWER, flush=True)
                told = True
                time.sleep(2)
                continue
            for line in text.splitlines()[-12:]:
                print("  LOG", re.sub(r"[^ -~]", "", line))
            failed = Stop if contact else NoContact
            if "NOT_SUPPORTED" in text or "ERROR_ACCESS" in text:
                raise failed("the USB port cannot be opened. " + (
                    "Install the WinUSB driver, see README.txt" if WINDOWS
                    else "Start this program with sudo"))
            if contact or not absent or time.monotonic() > until:
                raise failed("no complete read")
            print("No handheld yet, waiting again", flush=True)
            time.sleep(2)
        got = [(work/n).read_bytes() for n in wanted]
    if got[2] != got[4] or got[3] != got[5]:
        raise Stop("no complete and repeatable read")
    return got[0][:HEAD] + got[2], got[1][:HEAD] + got[3]


CONNECT = """
CONNECT THE HANDHELD NOW
  1. Unplug it and hold Power until it is off.
  2. Slide the screen open.
  3. Hold Home/Back, the button between the sticks, and plug in the USB cable.
This starts the download mode. The screen of the handheld stays completely black.
That is correct. Watch this window instead. It says HANDHELD FOUND as soon as the
connection works.
"""

FOUND = """HANDHELD FOUND. Keep the cable in until this program has finished.
The screen stays black the whole time."""

NO_ANSWER = """
The handheld does not answer. Nothing was written.
Unplug it, hold Power until it is off, and connect it again as described above.
This program keeps waiting for it.
"""


def load(folder):
    areas = []
    for name in ("boot0.img", "boot1.img"):
        path = folder/name
        if not path.is_file():
            raise Stop(f"{path} is missing")
        areas.append(boot_area(str(path), path.read_bytes()))
    sums = (folder/"SHA256SUMS").read_text().split()[::2]
    if sums != [digest(a) for a in areas]:
        raise Stop(f"the backup in {folder} was changed")
    return areas


def save(folder, areas):
    folder.mkdir(mode=0o700, parents=True)
    names = ("boot0.img", "boot1.img")
    for name, area in zip(names, areas):
        (folder/name).write_bytes(area)
        if (folder/name).read_bytes() != area:
            raise Stop(f"{folder/name} could not be read back")
    (folder/"SHA256SUMS").write_text(
        "".join(f"{digest(a)}  {n}\n" for n, a in zip(names, areas)))


def backup(folder, flash, mode):
    print("\nSTEP 1 of 2, saving the original loader. Nothing is written.")
    areas = session(None, flash, mode)
    for name, area in zip(("the first boot area", "the second boot area"), areas):
        boot_area(name, area)
    save(folder, areas)
    print(f"Saved and checked in {folder}\nKeep a copy on another disk.")


def write(first, second, flash, mode):
    try:
        got = session((first, second), flash, mode)
    except NoContact as error:
        raise Stop(f"{error}. Nothing was written") from None
    except (Stop, OSError, subprocess.SubprocessError) as error:
        raise Stop(f"{error}.\nThe write is NOT VERIFIED. Do not start the handheld. "
                   "Run this program again") from None
    good = got[0] == first, got[1] == second
    print("First boot area", "matches" if good[0] else "DIFFERS")
    print("Second boot area", "matches the backup" if good[1] else "DIFFERS")
    if not all(good):
        raise Stop("VERIFY FAILED. Do not start the handheld. Run this program again")
    print("\nDONE AND VERIFIED. Unplug the handheld.")


def guided(args, flash):
    print("smackleOS first stage loader for the Anbernic RG Rotate (T618)\n\n"
          "For education and research, as is, without any warranty. You use it at\n"
          "your own risk. A wrong write can leave the handheld unable to start.\n\n"
          "  1  Install the smackleOS loader\n"
          "  2  Put the original loader back\n"
          "  q  Quit\n")
    choice = input("Your choice: ").strip().lower()
    if choice not in ("1", "2"):
        print("Nothing was written.")
        return
    if choice == "1":
        image = boot_area("rotate-spl.img", verified(
            "rotate-spl.img", args.image.read_bytes(), IMAGE))
    found = args.backup.exists()
    if found:
        saved = load(args.backup)
        print(f"\nUsing the backup in {args.backup}")
    elif choice == "2":
        raise Stop(f"there is no backup in {args.backup}")
    else:
        backup(args.backup, flash, args.simulate)
        saved = load(args.backup)
    if choice == "1" and saved[0] == image:
        print("\nThe backup already holds the smackleOS loader. Nothing was written.")
        return
    print("\nSTEP 2 of 2, writing the loader. Unplug the handheld first."
          "\nThe backup must be from this handheld. Do not unplug the cable while it writes.")
    if input("Type WRITE to go on: ").strip() != "WRITE":
        raise Stop("not confirmed, nothing was written")
    write(image if choice == "1" else saved[0], saved[1], flash, args.simulate)
    if choice == "1":
        print("Put in the smackleOS card and switch it on. Without a card, Android starts.")


def main():
    parser = argparse.ArgumentParser(
        description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--backup", type=Path,
                        help="folder of the backup, one for each handheld (default: backup)")
    parser.add_argument("--image", type=Path, default=HERE/"rotate-spl.img")
    parser.add_argument("--simulate", choices=("ok", "mirror", "fail", "flaky", "silent",
                                              "noisy", "broken"),
                        help="use a simulated handheld, without USB")
    args = parser.parse_args()
    # A made-up backup must never reach a real handheld.
    if args.simulate and args.backup:
        parser.error("--simulate uses its own backup folder")
    args.backup = args.backup or HERE/("backup-simulated" if args.simulate else "backup")
    flash = None
    if args.simulate:
        print("SIMULATION, no handheld is used\n")
        # A made-up original loader.
        body = b"original loader " * 3800
        flash = b"DHTB" + bytes(4) + hashlib.sha256(body).digest() + bytes(8)
        flash += len(body).to_bytes(4, "little")
        flash = (flash.ljust(HEAD, b"\0") + body).ljust(SIZE, b"\0")
    guided(args, flash)


if __name__ == "__main__":
    code = 0
    try:
        main()
    except (Stop, OSError, subprocess.SubprocessError) as problem:
        print(f"\nSTOPPED: {problem}.")
        code = 1
    except (KeyboardInterrupt, EOFError):
        print("\nSTOPPED. If a write had started, run this program again.")
        code = 1
    sys.exit(code)
