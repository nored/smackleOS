"""Add /rotate-test/authorized_keys to the FAT32 partition of the bench image."""
import struct
import sys

START, SIZE = 17 << 20, 128 << 20


def add(image, key):
    with open(image, "r+b") as f:
        f.seek(START)
        fat = bytearray(f.read(SIZE))
        bps, spc, res, nfats = struct.unpack_from("<HBHB", fat, 11)
        spf, = struct.unpack_from("<I", fat, 36)
        root, = struct.unpack_from("<I", fat, 44)
        if (bps, nfats, fat[82:90]) != (512, 2, b"FAT32   ") or len(key) > spc * bps:
            raise SystemExit("unexpected FAT32 layout or key size")
        data = (res + nfats * spf) * bps
        clus = spc * bps
        total = (struct.unpack_from("<I", fat, 32)[0] * bps - data) // clus
        table = lambda c: res * bps + c * 4
        get = lambda c: struct.unpack_from("<I", fat, table(c))[0] & 0xfffffff
        off = lambda c: data + (c - 2) * clus

        def put(c, value):
            for n in range(nfats):
                struct.pack_into("<I", fat, table(c) + n * spf * bps, value)

        free = [c for c in range(2, total + 2) if get(c) == 0][:3]
        if len(free) < 3:
            raise SystemExit("FAT is full")
        folder, file, extra = free
        # Find a free root directory slot, following the cluster chain.
        c, slot = root, None
        while slot is None:
            for pos in range(off(c), off(c) + clus, 32):
                if fat[pos:pos + 11] == b"ROTATE~1   ":
                    raise SystemExit("a rotate-test folder already exists")
            names = [p for p in range(off(c), off(c) + clus, 32) if fat[p] == 0]
            if len(names) >= 3:  # two entries and the end marker
                slot = names[0]
            elif get(c) >= 0xffffff8:
                put(c, extra)
                put(extra, 0xfffffff)
                fat[off(extra):off(extra) + clus] = bytes(clus)
                for p in names:  # unused, not the end of the directory
                    fat[p] = 0xe5
                slot = off(extra)
            else:
                c = get(c)

        def long(name, short):
            total = 0
            for b in short:
                total = ((total & 1) << 7 | total >> 1) + b & 0xff
            chars = name + "\0" * (len(name) % 13 != 0)
            count = -(-len(chars) // 13)
            units = chars.encode("utf-16le").ljust(count * 26, b"\xff")
            out = b""
            for n in range(count, 0, -1):
                u = units[(n - 1) * 26:n * 26]
                out += bytes([n | (0x40 if n == count else 0)]) + u[:10] + b"\x0f\0" + bytes([total]) + u[10:22] + b"\0\0" + u[22:]
            return out

        def entry(short, attr, cluster, size):
            return short + bytes([attr]) + bytes(8) + struct.pack("<HHHHI", cluster >> 16, 0, 0x5c21, cluster & 0xffff, size)

        put(folder, 0xfffffff)
        put(file, 0xfffffff)
        item = long("rotate-test", b"ROTATE~1   ") + entry(b"ROTATE~1   ", 0x10, folder, 0)
        fat[slot:slot + len(item)] = item
        inner = entry(b".          ", 0x10, folder, 0) + entry(b"..         ", 0x10, 0, 0) + \
            long("authorized_keys", b"AUTHOR~1   ") + entry(b"AUTHOR~1   ", 0x20, file, len(key))
        fat[off(folder):off(folder) + clus] = inner.ljust(clus, b"\0")
        fat[off(file):off(file) + clus] = key.ljust(clus, b"\0")
        for sector in (1, 7):  # free space hints are now unknown
            if fat[sector * bps:sector * bps + 4] == b"RRaA":
                struct.pack_into("<II", fat, sector * bps + 488, 0xffffffff, 0xffffffff)
        f.seek(START)
        f.write(fat)


if __name__ == "__main__":
    with open(sys.argv[2], "rb") as k:
        add(sys.argv[1], k.read())
