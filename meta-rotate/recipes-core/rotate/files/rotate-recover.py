# SPDX-License-Identifier: MIT
"""Build a private application seed and recover packaged files before launch."""
import hashlib
import json
import os
from pathlib import Path
import shutil
import stat
import sys

CARD = 'mnt/SDCARD'
# rotate-games binds the Linux side of the card folder here.
LINUX_CARD = 'var/lib/rotate-card'
SEED = 'usr/share/smackleos/card'
APP = 'smackleOS'
INDEX = 'rotate-files.json'
PENDING = '.rotate-restore'
ESSENTIAL = ('launch.sh', 'device.sh', 'smackleos.elf', 'systems.cfg', 'diatom',
             'rotate-exit.sh', 'VERSION', 'portkeys', 'openbor/OpenBOR')
EXEC = {'launch.sh', 'smackleos.elf', 'diatom', 'portkeys', 'openbor/OpenBOR'}


def require(ok, detail):
    if not ok:
        raise ValueError(detail)


def sync_dir(folder):
    fd = os.open(folder, os.O_RDONLY | os.O_DIRECTORY | os.O_NOFOLLOW)
    try:
        os.fsync(fd)
    finally:
        os.close(fd)


def directory(parent, subpath, create=False):
    for part in Path(subpath).parts:
        require(part not in ('/', '..', '.'), 'invalid directory name')
        child = parent/part
        if create and not child.exists() and not child.is_symlink():
            child.mkdir(mode=0o755)
            sync_dir(parent)
        require(stat.S_ISDIR(child.lstat().st_mode), 'expected real directory')
        parent = child
    return parent


def attributes(path):
    info = path.lstat()
    require(stat.S_ISREG(info.st_mode), 'expected regular file')
    digest = hashlib.sha256()
    with path.open('rb') as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b''):
            digest.update(chunk)
    return [stat.S_IMODE(info.st_mode), info.st_size, digest.hexdigest()]


def inventory(folder):
    files = {}
    def visit(path):
        for entry in sorted(path.iterdir()):
            if stat.S_ISDIR(entry.lstat().st_mode):
                visit(entry)
            else:
                name = entry.relative_to(folder).as_posix()
                flags = attributes(entry)
                require(not flags[0] & 0o7000, 'unexpected special permission bits')
                files[name] = flags
    visit(folder)
    for name in ESSENTIAL:
        require(name in files and files[name][1] > 0, 'incomplete application tree')
        if name in EXEC:
            require(files[name][0] & 0o111, 'missing execute permission')
    cores = [name for name in files if name.startswith('cores/') and name.endswith('_libretro.so')]
    require(len(cores) == 38 and all(files[name][1] for name in cores), 'incomplete core set')
    return files


def card_layout(root, epoch):
    """Image task only. Keep user folders outside the application seed."""
    card = directory(root, CARD)
    cfg = directory(card, APP)/'systems.cfg'
    require(stat.S_ISREG(cfg.lstat().st_mode), 'expected regular systems.cfg')
    folders = [row.split('|')[2].strip() for row in cfg.read_text().splitlines()
               if row.startswith('sys|') and row.count('|') >= 3]
    require(len(folders) == len(set(folders)) == 46, 'unexpected system folders')
    require(all(name and name not in ('.', '..') and '/' not in name
                for name in folders), 'invalid system folder')
    for name in ('Music', 'Menu Music', 'Audiobooks', 'Saves', 'Bios', 'Roms'):
        directory(card, name, create=True)
    for name in folders:
        folder = directory(card/'Roms', name, create=True)
        os.utime(folder, (epoch, epoch))
    for name in ('Music', 'Menu Music', 'Audiobooks', 'Saves', 'Bios', 'Roms', ''):
        os.utime(card/name, (epoch, epoch))


def make_seed(root, epoch):
    """Image recipe only. Copy the packaged application before first use."""
    app = directory(root, CARD + '/' + APP)
    manifest = inventory(app)
    seed = directory(root, SEED, create=True)
    require(not any(seed.iterdir()), 'unexpected existing seed')
    # No hard links. Updates to the live application must not affect recovery.
    (seed/APP).mkdir(mode=0o755)
    for name in sorted(manifest):
        target = seed/APP/name
        target.parent.mkdir(mode=0o755, parents=True, exist_ok=True)
        shutil.copy(app/name, target)
    index = seed/INDEX
    index.write_text(json.dumps(manifest, sort_keys=True, separators=(',', ':')) + '\n')
    index.chmod(0o644)
    for folder, dirs, names in os.walk(seed, topdown=False):
        for name in names:
            os.utime(Path(folder)/name, (epoch, epoch))
        os.utime(folder, (epoch, epoch))
    verify(root, live=True)


def verify(root, live=False):
    seed = directory(root, SEED)
    folder = directory(seed, APP)
    # Derive filenames by walking real directories. Never use an index
    # entry to choose a destination before checking the whole tree.
    manifest = inventory(folder)
    index = seed/INDEX
    require(stat.S_ISREG(index.lstat().st_mode), 'missing index')
    require(manifest == json.loads(index.read_text()), 'recovery seed integrity failure')
    if live:
        app = directory(root, CARD + '/' + APP)
        require(manifest == inventory(app), 'application differs from seed')
        for name in manifest:
            require(not (folder/name).samefile(app/name), 'seed and live application share an inode')
    return manifest


def repair(root):
    manifest = verify(root)
    seed = root/SEED/APP
    card = directory(root, LINUX_CARD if os.path.ismount(root/LINUX_CARD) else CARD)
    work = card/PENDING
    if not work.exists():
        work.mkdir(mode=0o700)
        sync_dir(card)
    owner = work.lstat()
    require(stat.S_ISDIR(owner.st_mode) and owner.st_uid == os.geteuid()
            and owner.st_mode & 0o077 == 0, 'invalid recovery workspace')
    pending = work/'copy'
    require(all(p == pending for p in work.iterdir()), 'unknown files in recovery workspace')
    if pending.exists() or pending.is_symlink():
        require(stat.S_ISREG(pending.lstat().st_mode), 'unexpected recovery entry')
        pending.unlink()
    app = directory(card, APP, create=True)
    changed = []
    # Check every destination before publishing anything. The temporary
    # copy and live directory must be on the same filesystem for rename.
    for name, metadata in manifest.items():
        dest = app/name
        parent = directory(app, Path(name).parent, create=True)
        require(parent.stat().st_dev == owner.st_dev, 'unexpected mount in application')
        if not dest.is_symlink() and not dest.exists():
            changed.append(name)
            continue
        if attributes(dest) != metadata or (seed/name).samefile(dest):
            changed.append(name)
    changed.sort(key=lambda name: (name == 'launch.sh', name == 'VERSION', name))
    for name in changed:
        dest = app/name
        with (seed/name).open('rb') as src, pending.open('xb') as dst:
            shutil.copyfileobj(src, dst, 1024 * 1024)
            dst.flush()
            os.fchmod(dst.fileno(), manifest[name][0])
            os.fsync(dst.fileno())
        require(attributes(pending) == manifest[name], 'recovery copy verification failed')
        os.replace(pending, dest)
        sync_dir(dest.parent)
        sync_dir(work)
    work.rmdir()
    sync_dir(card)
    return len(changed)


if __name__ == '__main__':
    try:
        if sys.argv[1:] == ['--verify']:
            verify(Path('/'))
            print('PASS application recovery seed')
        elif sys.argv[1:] == ['--repair'] and os.geteuid() == 0:
            print('rotate-session: restored %d application files' % repair(Path('/')))
        else:
            sys.exit(2)
    except (OSError, ValueError) as error:
        print('rotate-session: recovery failed (%s)' % type(error).__name__, file=sys.stderr)
        sys.exit(1)
