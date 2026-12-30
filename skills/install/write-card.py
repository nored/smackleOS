#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Write a smackleOS SD card on macOS or Linux and read it back.

  write-card.py list                       show the cards this tool accepts
  sudo python3 write-card.py write DISK FILE.img.xz

Only removable disks between 4 GB and 2.2 TB are accepted, and never one that
holds a mounted system folder. The tool compares the file with SHA256SUMS in the
same folder, shows the card, and writes only after you type its name. Everything
on the card is erased. It comes as is, without any warranty."""
import argparse
import hashlib
import json
import lzma
import os
from pathlib import Path
import plistlib
import subprocess
import sys

STEP = 4 << 20
LEAST, MOST = 4_000_000_000, 2_200_000_000_000
MAC = sys.platform == "darwin"


class Stop(Exception):
    pass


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


def output(*command):
    return subprocess.run(command, check=True, stdout=subprocess.PIPE).stdout


def mac_cards(images):
    found = []
    listing = plistlib.loads(output("diskutil", "list", "-plist"))
    for name in listing["WholeDisks"]:
        info = plistlib.loads(output("diskutil", "info", "-plist", name))
        bus = info.get("BusProtocol")
        if info.get("Internal") and bus != "Secure Digital":
            continue
        if not info.get("RemovableMedia"):
            continue
        if bus not in ("USB", "Secure Digital") and not (images and bus == "Disk Image"):
            continue
        parts = next((d for d in listing["AllDisksAndPartitions"]
                      if d["DeviceIdentifier"] == name), {})
        volumes = [p for p in [parts, *parts.get("Partitions", [])] if p.get("MountPoint")]
        found.append(dict(name=name, size=info.get("Size", 0), label=info.get("MediaName") or "",
                          holds=[p.get("VolumeName") or p["DeviceIdentifier"] for p in volumes],
                          mounts=[p["MountPoint"] for p in volumes]))
    return found


def linux_cards(images):
    found = []
    columns = "NAME,TYPE,SIZE,RM,HOTPLUG,TRAN,MODEL,LABEL,MOUNTPOINT,RO"
    for disk in json.loads(output("lsblk", "-J", "-b", "-o", columns))["blockdevices"]:
        yes = {key: str(disk.get(key)).lower() in ("1", "true") for key in ("rm", "hotplug", "ro")}
        loop = images and disk["type"] == "loop"
        if yes["ro"] or not (loop or disk["type"] == "disk"):
            continue
        # Built-in readers report mmc cards as hotplug, internal eMMC does not.
        if not loop and not yes["rm"] and not (disk["name"].startswith("mmcblk") and yes["hotplug"]):
            continue
        volumes, todo = [], [disk]
        while todo:
            item = todo.pop()
            volumes.append(item)
            todo += item.get("children") or []
        found.append(dict(name=disk["name"], size=int(disk["size"]), label=(disk.get("model") or "").strip(),
                          holds=[v["label"] for v in volumes if v.get("label")],
                          mounts=[v["mountpoint"] for v in volumes if v.get("mountpoint")]))
    return found


def cards(images=False):
    allowed = ("/Volumes/",) if MAC else ("/media/", "/run/media/", "/mnt/")
    found = mac_cards(images) if MAC else linux_cards(images)
    return [c for c in found if LEAST <= c["size"] <= MOST
            and all(m.startswith(allowed) for m in c["mounts"])]


def describe(card):
    holds = ", ".join(card["holds"]) or "no named volumes"
    return f"{card['name']}  {card['size'] / 1e9:.1f} GB  {card['label']}  holds: {holds}"


def check_file(path):
    bar, total = Bar("Checking file"), path.stat().st_size
    sums = path.with_name("SHA256SUMS")
    if not sums.is_file():
        raise Stop("SHA256SUMS is missing. Download it into the same folder")
    want = dict(reversed(line.split(maxsplit=1)) for line in sums.read_text().splitlines() if line)
    digest = hashlib.sha256()
    with path.open("rb") as source:
        while data := source.read(STEP):
            digest.update(data)
            bar.show(source.tell() / total)
    if want.get(path.name) != digest.hexdigest():
        raise Stop(f"{path.name} does not match SHA256SUMS. Download it again")


def release(card):
    if MAC:
        output("diskutil", "unmountDisk", card["name"])
    else:
        for mount in sorted(card["mounts"], reverse=True):
            output("umount", mount)


def write(card, path):
    device = f"/dev/{'r' if MAC else ''}{card['name']}"
    written, size = hashlib.sha256(), 0
    # How far the compressed file has been read is the share of the work done.
    bar, total = Bar("Writing"), path.stat().st_size
    with path.open("rb") as packed, lzma.open(packed) as source, open(device, "r+b", buffering=0) as target:
        while data := source.read(STEP):
            if len(data) % 512:
                raise Stop("the image has an unexpected size")
            written.update(data)
            size += len(data)
            view = memoryview(data)
            while view:
                view = view[target.write(view):]
            bar.show(min(0.99, packed.tell() / total))
        if not MAC:
            os.fsync(target.fileno())
    output("sync")
    if not MAC:
        output("blockdev", "--flushbufs", device)
    bar.show(1)
    bar = Bar("Reading back")
    read, left = hashlib.sha256(), size
    with open(device, "rb", buffering=0) as target:
        while left:
            data = target.read(min(STEP, left))
            if not data:
                break
            read.update(data)
            left -= len(data)
            bar.show(1 - left / size)
    if left or read.digest() != written.digest():
        raise Stop("the card does not hold what was written. Try another card")


def main():
    parser = argparse.ArgumentParser(
        description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--disk-images", action="store_true", help=argparse.SUPPRESS)
    actions = parser.add_subparsers(dest="action", required=True)
    actions.add_parser("list")
    act = actions.add_parser("write")
    act.add_argument("disk")
    act.add_argument("file", type=Path)
    args = parser.parse_args()
    if not MAC and not sys.platform.startswith("linux"):
        raise Stop("this tool is for macOS and Linux. Use Raspberry Pi Imager on Windows")
    found = cards(args.disk_images)
    if args.action == "list":
        print("\n".join(map(describe, found)) or "No SD card found.")
        return
    name = args.disk.removeprefix("/dev/")
    card = next((c for c in found if c["name"] == name), None)
    if not card:
        raise Stop(f"{name} is not a removable card. Run the list command")
    if os.geteuid() != 0:
        raise Stop("start it with sudo")
    if args.file.suffixes[-2:] != [".img", ".xz"]:
        raise Stop("give the .img.xz file of the release")
    check_file(args.file)
    print("\nEverything on this card will be erased:\n  " + describe(card))
    if input(f"Type {name} to go on: ").strip() != name:
        raise Stop("not confirmed, nothing was written")
    # The card can have been swapped while the question was open.
    if card not in cards(args.disk_images):
        raise Stop("the card changed, nothing was written")
    release(card)
    write(card, args.file)
    if MAC:
        subprocess.run(["diskutil", "eject", name], stdout=subprocess.DEVNULL)
    print("CARD WRITTEN AND VERIFIED. Take it out.")


if __name__ == "__main__":
    try:
        main()
    except (Stop, OSError, EOFError, lzma.LZMAError, subprocess.CalledProcessError) as problem:
        sys.exit(f"STOPPED: {problem or 'no answer, nothing was written'}.")
    except KeyboardInterrupt:
        sys.exit("STOPPED. If writing had started, write the card again.")
