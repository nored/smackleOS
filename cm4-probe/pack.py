# SPDX-License-Identifier: MIT
"""Deterministic initramfs with one static executable and no disk-based root."""
import gzip
import io
from pathlib import Path
import struct
import sys


def pack(program, firmware=()):
    if (program[:6] != b'\x7fELF\x02\x01' or program[18:20] != b'\xb7\x00'
            or len(program) > 4 * 1024**2):
        raise ValueError('expected a small AArch64 ELF')
    ph, = struct.unpack_from('<Q', program, 32)
    width, count = struct.unpack_from('<HH', program, 54)
    if not count or any(struct.unpack_from('<I', program, ph + i*width)[0] == 3
                        for i in range(count)):
        raise ValueError('no dynamic interpreter allowed')
    archive = io.BytesIO()
    for ino, (name, mode, body) in enumerate((
        ('dev', 0o040755, b''), ('proc', 0o040555, b''), ('sys', 0o040555, b''),
        ('dev/console', 0o020600, b''), ('init', 0o100755, program),
        ('lib', 0o040755, b''), ('lib/firmware', 0o040755, b''),
        ('lib/firmware/sprd', 0o040755, b''),
        *(('lib/firmware/sprd/' + name, 0o100644, body) for name, body in firmware),
        ('TRAILER!!!', 0, b'')), 1):
        major, minor = (5, 1) if name == 'dev/console' else (0, 0)
        fields = (ino, mode, 0, 0, 1, 0, len(body), 0, 0, major, minor, len(name)+1, 0)
        archive.write(b'070701' + ''.join('%08x' % n for n in fields).encode())
        archive.write(name.encode() + b'\0')
        archive.write(b'\0' * (-archive.tell() % 4))
        archive.write(body)
        archive.write(b'\0' * (-archive.tell() % 4))
    archive.write(b'\0' * (-archive.tell() % 512))
    return gzip.compress(archive.getvalue(), compresslevel=9, mtime=0)


def verify(folder):
    from rotate_disk import boot_limits
    expected = ("DEFAULT probe TIMEOUT 0 LABEL probe KERNEL /Image "
                "INITRD /initramfs.cpio.gz FDT /ums512-rg-rotate.dtb "
                "APPEND console=tty0 rdinit=/init ro panic=0")
    if boot_limits(folder) != expected.split():
        raise ValueError("unexpected diagnostic command line")


if __name__ == '__main__':
    tree = Path(sys.argv[2])
    (tree/'initramfs.cpio.gz').write_bytes(pack(
        Path(sys.argv[1]).read_bytes(), [(Path(p).name, Path(p).read_bytes()) for p in sys.argv[3:]]))
    verify(tree)
