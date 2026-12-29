# SPDX-License-Identifier: MIT
"""Utilities for the image task. Operate on ordinary files only."""
from datetime import datetime, timezone
from hashlib import sha256
import gzip
from pathlib import Path
from struct import pack_into, unpack_from
import sys
import uuid

MIB = 1024 * 1024
# Match the Rotate vendor loader. It unpacks Image.gz from 0x82c00000 to
# 0x80200000, so the kernel with its BSS must end below the packed file.
# extlinux starts at 0x84d00000. The FDT grows in place before the initrd.
KERNEL_LIMIT = 0x82c00000 - 0x80200000
KERNEL_GZ_LIMIT = 0x84d00000 - 0x82c00000
EXTLINUX_SPACE = 0x84e00000 - 0x84d00000
FDT_LIMIT = 0x85000000 - 0x84e00000 - 0x3000
INITRD_LIMIT = 0x87400000 - 0x85000000  # Stock audio shared memory follows.
SECTOR = 512
GUID = "52db6f78-c47f-4ddb-8465-85120000000"
PARTITIONS = (
    ("uboot", 1, 16, "21686148-6449-6e6f-744e-656564454649"),
    ("RGROTATE_BT", 17, 128, "c12a7328-f81f-11d2-ba4b-00a0c93ec93b"),
    ("rgrotate-root", 145, None, "0fc63daf-8483-4772-8e79-3d69d8477de4"),
)


def require(ok, message):
    if not ok:
        raise ValueError(message)


def read_at(stream, offset, size):
    stream.seek(offset)
    data = stream.read(size)
    require(len(data) == size, "short image read")
    return data


def loader_frame(body, *, first_stage=False):
    """Unsigned DHTB frame read by the BootROM and by load_partition_with_header()."""
    # The SPL reads 1024 bytes past the payload and caps the sum at 1 MiB.
    limit = 61968 if first_stage else MIB - 1024
    require(0 < len(body) <= limit, "loader payload limit exceeded")
    header = bytearray(SECTOR)
    pack_into("<4sI", header, 0, b"DHTB", 1)
    header[8:40] = sha256(body).digest()
    pack_into("<I", header, 48, len(body))
    size = SECTOR + len(body) + 1024
    extent = 4 * MIB if first_stage else (size + SECTOR - 1) // SECTOR * SECTOR
    return bytes(header) + body + bytes(extent - SECTOR - len(body))


def loader_check(raw, package, *, first_stage=False):
    require(package.is_file() and not package.is_symlink(), "invalid package input")
    require(package.read_bytes() == loader_frame(raw.read_bytes(), first_stage=first_stage),
            "loader differs from Yocto payload")


def boot_limits(folder):
    packed = folder / "Image.gz"
    require(packed.stat().st_size <= KERNEL_GZ_LIMIT, "packed kernel exceeds SD boot load window")
    with gzip.open(packed) as src:
        head = src.read(64)
        require(len(head) == 64, "short image read")
        length = 64
        while block := src.read(MIB):
            length += len(block)
        offset, size, flags = unpack_from("<QQQ", head, 8)
        require(head[56:60] == b"ARM\x64" and offset == 0 and flags & 9 == 8,
                "unexpected arm64 Image load or relocation requirements")
        require(length <= size <= KERNEL_LIMIT,
                "kernel exceeds SD boot load window")
    with (folder / "ums512-rg-rotate.dtb").open("rb") as src:
        magic, size = unpack_from(">II", read_at(src, 0, 8))
        require(magic == 0xd00dfeed and 40 <= size <= src.seek(0, 2) <= FDT_LIMIT,
                "invalid board FDT")
    with (folder / "initramfs.cpio.gz").open("rb") as src:
        require(read_at(src, 0, 3) == b"\x1f\x8b\x08" and src.seek(0, 2) <= INITRD_LIMIT,
                "invalid compressed initramfs")
    path = folder / "extlinux/extlinux.conf"
    require(path.stat().st_size < EXTLINUX_SPACE, "extlinux exceeds SD boot load window")
    return path.read_text().split()


def boot_files(folder):
    config = boot_limits(folder)
    require(config == ("DEFAULT linux TIMEOUT 0 LABEL linux KERNEL /Image.gz "
                       "INITRD /initramfs.cpio.gz FDT /ums512-rg-rotate.dtb "
                       "APPEND console=ttynull vt.global_cursor_default=0 fbcon=logo-pos:center,logo-count:1 root=/dev/mmcblk0p3 rootwait rw").split(),
            "unexpected extlinux configuration")


def normalize_fat(stream, epoch):
    """mcopy -m alone does not guarantee reproducible creation and access fields."""
    when = datetime.fromtimestamp(epoch, timezone.utc)
    require(1980 <= when.year <= 2107, "epoch outside FAT date range")
    date = (when.year - 1980) << 9 | when.month << 5 | when.day
    time = when.hour << 11 | when.minute << 5 | when.second // 2
    bpb = read_at(stream, 0, SECTOR)
    sector, spc, reserved, fats = unpack_from("<HBHB", bpb, 11)
    total, length = unpack_from("<II", bpb, 32)
    root, = unpack_from("<I", bpb, 44)
    require(sector == SECTOR and spc and not (spc & (spc - 1)) and reserved and
            fats == 2 and length and bpb[82:90] == b"FAT32   " and
            total * SECTOR == stream.seek(0, 2), "unexpected FAT32 layout")
    start = reserved + length * fats
    limit = (total - start) // spc + 2
    require(2 < limit <= length * SECTOR // 4, "invalid FAT capacity")
    pending, visited = [root], set()
    while pending:
        cluster = pending.pop()
        require(2 <= cluster < limit and cluster not in visited, "invalid FAT directory chain")
        visited.add(cluster)
        offset = (start + (cluster - 2) * spc) * SECTOR
        block = bytearray(read_at(stream, offset, spc * SECTOR))
        for pos in range(0, len(block), 32):
            attr = block[pos + 11]
            if block[pos] == 0:
                break
            if block[pos] == 0xe5 or attr == 0x0f:
                continue  # never change deleted entries or UTF-16 long names
            pack_into("<BHHH", block, pos + 13, 0, time, date, date)
            pack_into("<HH", block, pos + 22, time, date)
            if attr & 0x10 and block[pos:pos + 11] not in (b".          ", b"..         "):
                high, = unpack_from("<H", block, pos + 20)
                low, = unpack_from("<H", block, pos + 26)
                pending.append(high << 16 | low)
        stream.seek(offset)
        stream.write(block)
        nxt, = unpack_from("<I", read_at(stream, reserved * SECTOR + cluster * 4, 4))
        nxt &= 0xfffffff
        if nxt < 0xffffff8:
            pending.append(nxt)


def verify_disk(stream, files, root_uuid):
    """Check policy after sgdisk verifies GPT CRCs and both tables."""
    header = read_at(stream, SECTOR, SECTOR)
    require(header[:8] == b"EFI PART" and header[56:72] == uuid.UUID(GUID + "0").bytes_le,
            "wrong disk ID")
    table, count, size = unpack_from("<QII", header, 72)
    require((table, count, size) == (2, 128, 128), "unexpected GPT table geometry")
    entries = read_at(stream, table * SECTOR, size * count)
    require(len(files) == 3 and not any(entries[3 * size:]), "unexpected partition count")
    for n, (path, (name, start, mb, kind)) in enumerate(zip(files, PARTITIONS)):
        length = path.stat().st_size
        require(path.is_file() and length, "empty or invalid " + name)
        capacity = (mb or (length + MIB - 1) // MIB) * MIB
        ent = entries[n * size:(n + 1) * size]
        first, last, attrs = unpack_from("<QQQ", ent, 32)
        require(ent[:16] == uuid.UUID(kind).bytes_le and
                ent[16:32] == uuid.UUID(GUID + str(n + 1)).bytes_le and
                ent[56:].decode("utf-16le").rstrip("\0") == name and not attrs and
                first * SECTOR == start * MIB and (last + 1 - first) * SECTOR == capacity and
                length <= capacity, "wrong partition layout for " + name)
        if n == 1:
            require(length == capacity, "FAT partition size mismatch")
        if n == 2:
            sb = read_at(stream, start * MIB + 1024, 136)
            require(sb[56:58] == b"\x53\xef" and sb[104:120] == uuid.UUID(root_uuid).bytes and
                    sb[120:].rstrip(b"\0") == b"rgrotate-root", "unexpected root filesystem")
        stream.seek(start * MIB)
        with path.open("rb") as src:
            while chunk := src.read(MIB):
                require(stream.read(len(chunk)) == chunk, name + " content mismatch")
        remaining = capacity - length
        while remaining:
            length = min(remaining, MIB)
            require(stream.read(length) == bytes(length), "nonempty padding in " + name)
            remaining -= length


if __name__ == "__main__":
    action, image, *args = sys.argv[1:]
    require(Path(image).is_file(), "expected an image file")
    if action in ("loader", "spl"):
        loader_check(Path(image), Path(args[0]), first_stage=action == "spl")
    elif action == "pack":
        Path(args[0]).write_bytes(loader_frame(Path(image).read_bytes()))
    elif action == "boot":
        boot_files(Path(args[0]))
        with open(image, "r+b") as stream:
            normalize_fat(stream, int(args[1]))
    elif action == "check":
        with open(image, "rb") as stream:
            verify_disk(stream, [Path(arg) for arg in args[:-1]], args[-1])
    else:
        raise SystemExit("expected spl, pack, loader, boot or check")
