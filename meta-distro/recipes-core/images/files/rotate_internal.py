# SPDX-License-Identifier: MIT
"""Stage and inspect Linux boot v4 containers. No installer or device I/O."""
import gzip
from io import BytesIO
from hashlib import sha256
from pathlib import Path
from struct import Struct, unpack_from
import json
import os
import stat
import sys
import tarfile
import tempfile
import uuid

PAGE = 4096
MIB = 1024 * 1024
ENTRY = "rotate-cboot-entry.bin"
CBOOT_LOAD = 0x80080000
IMAGE_START = 0x80200000
ENTRY_BYTES = IMAGE_START - CBOOT_LOAD
AUDIO_START = 0x87400000
# Upper bounds from the OTA entries, not write extents for a live device.
LIMITS = {"boot": 64 * MIB, "vendor_boot": 100 * MIB}
DTBO_LIMIT = 8 * MIB
# include/android_bootimg.h in the pinned U-Boot fork.
BOOT = Struct("<8s4I4II1536sI")
VENDOR = Struct("<8s5I2048sI16sIIQ4I")
TABLE = Struct("<III32s16I")
CMD = b"console=tty0 rdinit=/init"
# The vendor parser requires a nonzero ramdisk AND table. A newc trailer
# consumes no filenames or executable content before the real initramfs.
EMPTY = (b"070701" + b"00000000" * 4 + b"00000001" + b"00000000" * 6
         + b"0000000b00000000TRAILER!!!\0").ljust(512, b"\0")


def require(ok, why):
    if not ok:
        raise ValueError(why)


def padded(blob):
    return blob + bytes(-len(blob) % PAGE)


def identity(blob):
    return {"bytes": len(blob), "sha256": sha256(blob).hexdigest()}


def check_init(archive, root_uuid):
    """Check actual newc entries, never extract or follow links in the archive."""
    pos, found = 0, False
    while True:
        head = archive[pos:pos + 110]
        require(len(head) == 110 and head[:6] == b"070701", "bad newc header")
        fields = [int(head[n:n + 8], 16) for n in range(6, 110, 8)]
        mode, size, namesz = fields[1], fields[6], fields[11]
        pos += 110
        require(0 < namesz <= 4096 and size >= 0, "bad newc lengths")
        name = archive[pos:pos + namesz]
        require(len(name) == namesz and name[-1] == 0 and not b"\0" in name[:-1],
                "bad newc filename")
        name = name[:-1].removeprefix(b"./")
        pos = (pos + namesz + 3) & ~3
        end = pos + size
        require(end <= len(archive), "truncated newc entry")
        if name == b"TRAILER!!!":
            require(found and not size and not any(archive[end:]), "wrong archive ending or missing init")
            return
        require(not name.startswith(b"/") and b".." not in name.split(b"/"), "unexpected newc path")
        require(not name.split(b"/")[-1].startswith((b"wcnmodem.bin", b"gnssmodem.bin")),
                "radio firmware in early userspace")
        if name == b"init":
            body = archive[pos:end]
            require(not found and stat.S_ISREG(mode) and mode & 0o111 and
                    root_uuid.encode() in body and b"PARTNAME=userdata" in body and
                    b"mmcblk0" not in body and b"exec switch_root /newroot /sbin/init" in body,
                    "wrong internal init")
            found = True
        pos = (end + 3) & ~3


def image_extent(kernel):
    require(len(kernel) >= 64 and kernel[56:60] == b'ARM\x64', "expected raw arm64 Image")
    offset, size, flags = unpack_from('<QQQ', kernel, 8)
    require(offset == 0 and flags == 10 and len(kernel) <= size <= AUDIO_START - IMAGE_START,
            "invalid kernel memory footprint")
    return size


def placement(prefix, kernel):
    """Decode the single A64 B instruction exactly as loaded by 1H10 cboot."""
    require(len(prefix) == ENTRY_BYTES and len(prefix) % PAGE == 0, "invalid entry length")
    word, = unpack_from("<I", prefix)
    require(word >> 26 == 0b000101 and not any(memoryview(prefix)[4:]),
            "unexpected cboot entry code or padding")
    imm = word & 0x3ffffff
    if imm & 0x2000000:
        imm -= 1 << 26
    pc = CBOOT_LOAD + 4 * imm
    require(pc == CBOOT_LOAD + len(prefix) == IMAGE_START and pc % (2 * MIB) == 0,
            "wrong cboot branch target")
    size = image_extent(kernel)
    # cboot reads the padded file. Linux then needs the full declared image.
    loaded = (len(kernel) + PAGE - 1) & -PAGE
    require(CBOOT_LOAD >= 0x80080000 and pc + max(loaded, size) <= AUDIO_START,
            "cboot read crosses reserved memory")
    return dict(reference_load=CBOOT_LOAD, reference_aligned=False,
                required_base_alignment=2*MIB, image_text_offset=0,
                image_entry=pc, image_end_exclusive=pc + size,
                kernel_field_offset=PAGE, image_file_offset=PAGE + len(prefix),
                ramdisk_file_offset=PAGE + len(prefix) + loaded,
                installed_loader_verified=False)


def check_inputs(kernel, dtb, initrd, root_uuid):
    image_extent(kernel)
    require(len(dtb) >= 40 and unpack_from(">II", dtb) == (0xd00dfeed, len(dtb))
            and b"Anbernic RG Rotate\0" in dtb and b"sprd,ums512-1h10\0" in dtb,
            "wrong Rotate DTB")
    # DT_ADR..framebuffer, including the larger vendor fixup reserve.
    require(len(dtb) <= 0x9e000000 - 0x9df00000 - 0x20000 and
            b"sprd,memory-region-auto\0" not in dtb, "unexpected DT relocation or size")
    require(0 < len(initrd) <= LIMITS["boot"], "initramfs size")
    with gzip.GzipFile(fileobj=BytesIO(initrd)) as stream:
        archive = stream.read(128 * MIB + 1)
    require(len(archive) <= 128 * MIB, "initramfs exceeds unpack budget")
    check_init(archive, root_uuid)


def containers(kernel, dtb, initrd, prefix):
    where = placement(prefix, kernel)
    require(where["ramdisk_file_offset"] + ((len(initrd) + PAGE - 1) & -PAGE) <= LIMITS["boot"],
            "aligned kernel and initramfs exceed boot slot")
    # cboot reads the generic cmdline through the legacy header at 64,
    # although v4 stores it at 44. Its vendor parser uses the v4 layout.
    head = BOOT.pack(b"ANDROID!", len(prefix) + len(kernel), len(initrd), 0, BOOT.size,
                     0, 0, 0, 0, 4, b"", 0)
    entry = TABLE.pack(len(EMPTY), 0, 1, b"", *([0] * 16))
    vendor = VENDOR.pack(b"VNDRBOOT", 4, PAGE, 0x8000, 0x5400000, len(EMPTY),
                         CMD, 0x100, b"", VENDOR.size, len(dtb), 0x1f00000,
                         len(entry), 1, TABLE.size, 0)
    return {"boot": padded(head) + prefix + padded(kernel) + padded(initrd),
            "vendor_boot": padded(vendor) + padded(EMPTY) + padded(dtb) + padded(entry)}


def verify(kind, data, kernel, dtb, initrd, prefix):
    """Read back via the offsets used in loader_nvm.c, including all padding."""
    require(PAGE <= len(data) <= LIMITS[kind], "invalid " + kind + " extent")
    if kind == "boot":
        require(unpack_from("<8s4I", data) == (b"ANDROID!", ENTRY_BYTES + len(kernel), len(initrd), 0, 1584)
                and not any(data[24:40]) and unpack_from("<I", data, 40)[0] == 4
                and not any(data[44:PAGE]),
                "unexpected boot header")
        # Independently inspect the bytes in the published file. Derive
        # the generic ramdisk offset from the same size field cboot uses.
        actual = data[PAGE:PAGE+ENTRY_BYTES]
        parsed = placement(actual, data[PAGE+ENTRY_BYTES:PAGE+ENTRY_BYTES+len(kernel)])
        field_size, = unpack_from("<I", data, 8)
        require(parsed["ramdisk_file_offset"] == PAGE + ((field_size + PAGE - 1) & -PAGE),
                "cboot ramdisk offset mismatch")
        sections = [prefix, kernel, initrd]
    else:
        require(unpack_from("<8s5I", data) == (b"VNDRBOOT", 4, 4096, 32768, 88080384, 512)
                and data[28:28+len(CMD)] == CMD and not any(data[28+len(CMD):2076])
                and unpack_from("<I16sIIQ4I", data, 2076) ==
                    (256, bytes(16), 2128, len(dtb), 32505856, 108, 1, 108, 0)
                and not any(data[2128:PAGE]), "unexpected vendor boot header")
        sections = [EMPTY, dtb, bytes.fromhex("00020000 00000000 01000000") + bytes(96)]
    cursor = PAGE
    for part in sections:
        end = cursor + len(part)
        require(data[cursor:end] == part, "payload mismatch in " + kind)
        cursor = ((end + PAGE - 1) // PAGE) * PAGE
        require(not any(data[end:cursor]), "nonzero payload padding")
    require(cursor == len(data), "wrong container padding")


def root_identity(path, root_uuid):
    require(path.is_file() and not path.is_symlink(), "invalid root image path")
    digest = sha256()
    with path.open('rb') as f:
        sb = f.read(2048)[1024:]
        require(len(sb) == 1024 and sb[56:58] == b"\x53\xef" and
                sb[104:120] == uuid.UUID(root_uuid).bytes and
                sb[120:136].rstrip(b'\0') == b'rgrotate-root', "unexpected ext4 identity")
        blocks = unpack_from('<I', sb, 4)[0] | (unpack_from('<I', sb, 336)[0] << 32)
        log = unpack_from('<I', sb, 24)[0]
        require(log <= 6 and blocks * (1024 << log) == path.stat().st_size,
                "ext4 geometry differs from root image")
        f.seek(0)
        for chunk in iter(lambda: f.read(MIB), b''):
            digest.update(chunk)
    return {"bytes": path.stat().st_size, "sha256": digest.hexdigest(), "uuid": root_uuid}


def overlay_table(tree):
    # Stock version 0 DT table with a single Linux overlay and no board-ID selection.
    require(40 <= len(tree) <= DTBO_LIMIT - 64 and
            unpack_from(">II", tree) == (0xd00dfeed, len(tree)) and
            all(item in tree for item in (b"/chosen\0", b"anbernic,rotate-internal\0", b"linux-v4\0"))
            and b"__fixups__\0" not in tree, "invalid internal overlay")
    return Struct(">16I").pack(0xd7b7ab1e, 64+len(tree), 32, 32, 1, 32, 2048, 0,
                              len(tree), 64, 0, 0, 0, 0, 0, 0) + tree


def verify_overlay(data, tree):
    require(104 <= len(data) <= DTBO_LIMIT and unpack_from(">8I", data) ==
            (0xd7b7ab1e,len(data),32,32,1,32,2048,0), "invalid DTBO header")
    length, offset = unpack_from(">II", data, 32)
    require(offset == 64 and not any(data[40:64]) and length == len(tree) and
            data[offset:] == tree, "invalid DTBO entry")


def stage(kernel_path, dtb_path, initrd_path, root_path, root_uuid, output, overlay_path, entry_path):
    def read(path, limit):
        require(path.is_file() and 0 < path.stat().st_size <= limit, "invalid " + path.name)
        return path.read_bytes()
    kernel, dtb, initrd = (read(kernel_path, LIMITS["boot"]), read(dtb_path, MIB),
                           read(initrd_path, LIMITS["boot"]))
    check_inputs(kernel, dtb, initrd, root_uuid)
    tree = read(overlay_path, DTBO_LIMIT)
    require(not entry_path.is_symlink(), "linked cboot prefix")
    prefix = read(entry_path, ENTRY_BYTES)
    payloads = containers(kernel, dtb, initrd, prefix)
    payloads["dtbo"] = overlay_table(tree)
    record = {"schema": 3, "status": "unsigned-staging", "machine": "rg-rotate",
              "placement": placement(prefix, kernel),
              "inputs": {"cboot_entry": identity(prefix), "Image": identity(kernel), "dtb": identity(dtb),
                         "overlay": identity(tree), "initramfs": identity(initrd)},
              "userdata": root_identity(root_path, root_uuid)}
    with tempfile.TemporaryDirectory(dir=output) as temp:
        for name, blob in payloads.items():
            path = Path(temp)/("rotate-internal-" + name + ".staging")
            path.write_bytes(blob)
            actual = path.read_bytes()
            if name == "dtbo":
                verify_overlay(actual, tree)
            else:
                verify(name, actual, kernel, dtb, initrd, prefix)
            record[name] = identity(actual)
        manifest = Path(temp)/'rotate-internal-staging.json'
        manifest.write_text(json.dumps(record, sort_keys=True, indent=2) + '\n')
        for path in sorted(Path(temp).iterdir(), key=lambda p:p == manifest):
            os.replace(path, output/path.name)


# Keep the layout pin independent of the installed inventory. A different
# partition name, capacity or ordinal needs a new review, even on a new OTA.
LAYOUT = "993fb571a8ef2b1b8cb883c0452d7279597e30048d2881cb3d089ebbd1e76c8f"
RECOVERY = "28dd32bcdaab9aef5b7426d9d67b5805cb06870f5246d72c973c947d1dd47fd0"
ROOT = "rotate-internal-rootfs-rg-rotate.rootfs.ext4"
REVIEW = "rotate-internal-review.json"
STAGING = "rotate-internal-staging.json"
BUNDLE = "rotate-internal-recovery.tar"
SUPPORT = ("usr/share/rotate/stock-emmc.tsv", "usr/share/rotate/stock-recovery.sha256",
           "usr/sbin/rotate-emmc-backup", "usr/sbin/rotate-enroll-internal",
           "usr/bin/rotate-storage-check", "usr/bin/rotate-layout-check",
           "usr/libexec/rotate/owner-profile")


def partition_policy(layout, staged):
    require(sha256(layout).hexdigest() == LAYOUT, "unexpected stock inventory")
    by_number = {}
    for row in layout.decode("ascii").splitlines():
        name, capacity, role, number = row.split("\t")
        size = None if capacity == "variable" else int(capacity)*MIB
        item = dict(label=name, number=int(number), category=role, reference_bytes=size)
        stem, suffix = name[:-2], name[-2:]
        if role in ("board", "firmware"):
            purpose = "preserve"
        elif role == "chain":
            if name == "misc":
                purpose = "preserve-slot-control"
            elif stem == "uboot":
                purpose = "verify-installed-loader"
            else:
                purpose = "preserve-trust-state"
        elif role == "boot":
            require(suffix in ("_a", "_b"), "unpaired boot label")
            if stem in ("boot", "vendor_boot", "dtbo"):
                require(0 < staged[stem]["bytes"] <= size, "staging exceeds slot")
                purpose = "linux-slot-candidate"
                item["candidate"] = "rotate-internal-" + stem + ".staging"
            else:
                require(stem in ("init_boot", "dtb"), "unreviewed boot label")
                purpose = "resolve-loader-dependency"
        elif role == "os":
            purpose = {"super":"retire-dynamic-system", "metadata":"resolve-update-and-encryption",
                       "cache":"retire-android-cache"}[name]
        elif role == "data" and name == "userdata":
            purpose = "migrate-and-check-root-capacity"
            item["candidate"] = ROOT
        elif role == "review":
            purpose = "hold-for-content-review"
        else:
            raise ValueError("unreviewed storage role")
        item["purpose"] = purpose
        by_number[int(number)] = item
    require(set(by_number) == set(range(1,75)), "incomplete partition policy")
    return [by_number[i] for i in sorted(by_number)]


def recovery_bundle(target, members):
    """Include only public review inputs. Never walk the SD filesystem or host backup directory."""
    with tarfile.open(target, "x:", format=tarfile.USTAR_FORMAT) as stream:
        for name, blob in sorted(members.items()):
            info = tarfile.TarInfo(name)
            info.size = len(blob)
            info.mode = 0o644
            stream.addfile(info, BytesIO(blob))
    with tarfile.open(target, "r:") as stream:
        require(stream.getnames() == sorted(members), "unexpected recovery bundle members")
        for item in stream.getmembers():
            require(item.isreg() and item.mode == 0o644 and not (item.mtime or item.uid or item.gid)
                    and stream.extractfile(item).read() == members[item.name], "recovery bundle mismatch")


def review(deploy, sd_root, root_uuid, output, overlay):
    """G4 compares the published internal files against the SD build's inputs."""
    deploy = deploy.resolve(strict=True)
    sd_root = sd_root.resolve(strict=True)

    def local(folder, name, limit=None):
        actual = (folder/name).resolve(strict=True)
        require(actual.is_relative_to(folder) and actual.is_file() and
                0 < actual.stat().st_size <= (limit or 2**63), "invalid review input " + name)
        return actual

    support, members = {}, {}
    for name in SUPPORT:
        path = local(sd_root, name, MIB)
        require(path == sd_root/name, "linked recovery file")
        blob = path.read_bytes()
        support[name] = identity(blob)
        if path.name in ("stock-emmc.tsv", "stock-recovery.sha256", "rotate-emmc-backup"):
            members[path.name] = blob
    require(support[SUPPORT[1]]["sha256"] == RECOVERY, "changed recovery reference")
    config = local(deploy, "rotate-kernel.config", 4*MIB).read_bytes()
    options = set(config.splitlines())
    require({b"CONFIG_RELOCATABLE=y", b"CONFIG_ARM64_4K_PAGES=y"} <= options,
            "kernel placement configuration")
    with tempfile.TemporaryDirectory(dir=output) as temp:
        expected = Path(temp)
        entry = local(deploy, ENTRY, ENTRY_BYTES)
        require(entry == deploy/ENTRY, "linked cboot prefix")
        stage(local(deploy, "Image", LIMITS["boot"]), local(deploy, "ums512-rg-rotate.dtb", MIB),
              local(deploy, "rotate-internal-initramfs-rg-rotate.cpio.gz", LIMITS["boot"]),
              local(deploy, ROOT), root_uuid, expected, overlay, entry)
        for path in expected.iterdir():
            actual = local(deploy, path.name, path.stat().st_size)
            require(actual == deploy/path.name and identity(actual.read_bytes()) == identity(path.read_bytes()),
                    "inconsistent internal deployment " + path.name)
        record = (expected/STAGING).read_bytes()
        staged = json.loads(record)
        policy = partition_policy(members["stock-emmc.tsv"], staged)
        report = dict(schema=2, machine="rg-rotate", status="unsigned-staging", installable=False,
                      staging_manifest=identity(record), kernel_config=identity(config),
                      sd_recovery=support, partitions=policy,
                      outside_partitions=["preserve-gpt-and-gaps", "separate-boot0-and-boot1",
                                          "exclude-rpmb"],
                      placement=staged["placement"],
                      unresolved=["confirm-installed-cboot-load-and-entry", "verified-firmware-and-signatures",
                                  "both-linux-boot-paths", "current-device-and-update-state",
                                  "private-backups-and-restore", "data-migration-and-capacity",
                                  "interruption-recovery", "device-authorization"])
        target = expected/REVIEW
        target.write_text(json.dumps(report, sort_keys=True, indent=2) + "\n", encoding="ascii")
        members.update({STAGING:record, REVIEW:target.read_bytes()})
        recovery_bundle(expected/BUNDLE, members)
        os.replace(expected/BUNDLE, output/BUNDLE)
        os.replace(target, output/REVIEW)


if __name__ == "__main__":
    if sys.argv[1] == "--review":
        review(Path(sys.argv[2]), Path(sys.argv[3]), sys.argv[4], Path(sys.argv[5]), Path(sys.argv[6]))
    else:
        stage(*map(Path,sys.argv[1:5]),sys.argv[5],Path(sys.argv[6]),Path(sys.argv[7]),Path(sys.argv[8]))
