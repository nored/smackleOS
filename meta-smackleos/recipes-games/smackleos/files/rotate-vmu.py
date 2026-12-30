# SPDX-License-Identifier: GPL-3.0-only
"""Seed Flycast 2021 once from the standalone VMU, never replace either save."""
import ctypes
import os
import stat
import sys


def rename_new(folder, old, new):
    """Rename within a folder unless the new name exists."""
    libc = ctypes.CDLL(None, use_errno=True)
    if libc.renameat2(folder, old.encode(), folder, new.encode(), 1):   # RENAME_NOREPLACE
        number = ctypes.get_errno()
        raise OSError(number, os.strerror(number), new)


def seed(source, directory):
    name = "vmu_save_A1.bin"
    with open(source, "rb", opener=lambda path, flags:
              os.open(path, flags | os.O_NOFOLLOW | os.O_NONBLOCK)) as src:
        before = os.fstat(src.fileno())
        if not stat.S_ISREG(before.st_mode) or not before.st_size:
            raise ValueError("invalid input")
        folder = os.open(directory, os.O_RDONLY | os.O_DIRECTORY | os.O_NOFOLLOW)
        try:
            temp = ".vmu-" + os.urandom(12).hex()
            fd = os.open(temp, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600, dir_fd=folder)
            try:
                with os.fdopen(fd, "wb") as out:
                    remaining = before.st_size
                    while remaining:
                        chunk = src.read(min(remaining, 65536))
                        if not chunk:
                            raise ValueError("short input")
                        out.write(chunk)
                        remaining -= len(chunk)
                    out.flush()
                    after = os.fstat(src.fileno())
                    if (before.st_mtime_ns, before.st_size, before.st_ctime_ns) != (
                            after.st_mtime_ns, after.st_size, after.st_ctime_ns):
                        raise ValueError("input changed")
                    os.utime(fd, ns=(before.st_atime_ns, before.st_mtime_ns))
                    os.fsync(fd)
                # Publish a link to the new copy. An existing name wins
                # even if it appeared during transfer or is a broken link.
                try:
                    os.link(temp, name, src_dir_fd=folder, dst_dir_fd=folder)
                except FileExistsError:
                    return False
                except PermissionError:
                    # exFAT has no links. The rename keeps an existing name too.
                    try:
                        rename_new(folder, temp, name)
                    except FileExistsError:
                        return False
                os.fsync(folder)
            finally:
                try:
                    os.unlink(temp, dir_fd=folder)
                except FileNotFoundError:
                    pass
            os.fsync(folder)
            return True
        finally:
            os.close(folder)


if __name__ == "__main__":
    try:
        seed(sys.argv[1], sys.argv[2])
    except (OSError, ValueError):
        sys.exit("Dreamcast VMU import failed. Check the original save and free space.")
