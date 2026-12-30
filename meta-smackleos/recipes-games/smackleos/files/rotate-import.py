# SPDX-License-Identifier: GPL-3.0-only
"""Import the smackleOS installer's optional files from read-only FAT, once."""
import os
import stat
import sys

FILES = ('pico8_64', 'pico8.dat', 'license.txt', 'version.txt')
DONE = '.rotate-imported-v1'
FLAGS = os.O_DIRECTORY | os.O_RDONLY | os.O_NOFOLLOW


def exists(folder, name):
    try:
        os.stat(name, dir_fd=folder, follow_symlinks=False)
        return True
    except FileNotFoundError:
        return False


def copy(boot, source, dest, target, limit, program=False):
    """Use a fresh destination and reject a short source before publication."""
    fd = os.open(source, os.O_RDONLY | os.O_NOFOLLOW | os.O_NONBLOCK, dir_fd=boot)
    with os.fdopen(fd, 'rb') as src:
        info = os.fstat(fd)
        if not stat.S_ISREG(info.st_mode) or not 0 < info.st_size <= limit:
            raise ValueError('invalid installer input size or type')
        if program:
            head = src.read(20)
            # Same ELF class, byte order, executable type and ISA as pico8.rs.
            if (head[:6] != b'\x7fELF\x02\x01' or head[16:18] not in (b'\x02\0', b'\x03\0')
                    or head[18:20] != b'\xb7\0'):
                raise ValueError('expected an AArch64 PICO-8 program')
            src.seek(0)
        out = os.open(target, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600, dir_fd=dest)
        with os.fdopen(out, 'wb') as dst:
            remaining = info.st_size
            while remaining:
                chunk = src.read(min(remaining, 65536))
                if not chunk:
                    raise ValueError('truncated installer input')
                dst.write(chunk)
                remaining -= len(chunk)
            dst.flush()
            try:
                os.fchmod(out, 0o755 if program else 0o644)
            except PermissionError:
                # exFAT has one mode for every file, set at the mount
                if program and not os.fstat(out).st_mode & 0o100:
                    raise
            os.fsync(out)


def pico(boot, bios):
    if not exists(boot, 'pico8'):
        return
    if exists(bios, 'PICO-8'):
        owner = os.open('PICO-8', FLAGS, dir_fd=bios)
        try:
            if os.listdir(owner):
                return  # Keep the entire owner's installation together.
        finally:
            os.close(owner)
    source = os.open('pico8', FLAGS, dir_fd=boot)
    try:
        if not all(exists(source, f) for f in FILES[:2]):
            if any(exists(source, f) for f in FILES[:2]):
                raise ValueError('incomplete PICO-8 installation')
            return
        stage = '.rotate-pico-' + os.urandom(12).hex()
        os.mkdir(stage, 0o700, dir_fd=bios)
        temp = os.open(stage, FLAGS, dir_fd=bios)
        try:
            for name in FILES:
                if name in FILES[:2] or exists(source, name):
                    copy(source, name, temp, name, (64 if name in FILES[:2] else 1) << 20,
                         program=name == 'pico8_64')
            os.fchmod(temp, 0o755)
            os.fsync(temp)
            # rename cannot replace a non-empty installation.
            os.rename(stage, 'PICO-8', src_dir_fd=bios, dst_dir_fd=bios)
            stage = None
            os.fsync(bios)
        finally:
            try:
                if stage:
                    for name in FILES:
                        if exists(temp, name):
                            os.unlink(name, dir_fd=temp)
                    os.rmdir(stage, dir_fd=bios)
            finally:
                os.close(temp)
    finally:
        os.close(source)


def provision(boot_dir, bios_dir, user_dir):
    user = os.open(user_dir, FLAGS)
    try:
        if exists(user, DONE):
            return
        boot = os.open(boot_dir, FLAGS)
        try:
            bios = os.open(bios_dir, FLAGS)
            try:
                pico(boot, bios)
            finally:
                os.close(bios)
            if exists(boot, 'smackleos-home.txt') and not exists(user, 'home-setup.txt'):
                temp = '.rotate-home-' + os.urandom(12).hex()
                try:
                    # homesys_setup reads HOMESYS_MAX * 9 + 512 minus one.
                    copy(boot, 'smackleos-home.txt', user, temp, 96 * 9 + 511)
                    os.link(temp, 'home-setup.txt', src_dir_fd=user, dst_dir_fd=user)
                finally:
                    if exists(user, temp):
                        os.unlink(temp, dir_fd=user)
        finally:
            os.close(boot)
        os.fsync(user)
        os.close(os.open(DONE, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600, dir_fd=user))
        os.fsync(user)
    finally:
        os.close(user)


if __name__ == '__main__':
    try:
        provision(*sys.argv[1:])
    except (OSError, ValueError) as error:
        print('rotate: installer import pending:', error, file=sys.stderr)
        sys.exit(1)
