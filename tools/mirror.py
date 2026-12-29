"""Record fetched archives and restore them into independent offline DL_DIRs."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import stat
import tempfile


def require(ok, message):
    if not ok:
        raise ValueError(message)


def sha(path):
    digest = hashlib.sha256()
    with path.open('rb') as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b''):
            digest.update(chunk)
    return digest.hexdigest()


def inventory(root):
    # The locked Git fetcher can populate git2/ from git2_*.tar.gz.
    # Never carry a bare clone, a lock or a trusted checksum stamp across.
    require(root.is_dir() and not root.is_symlink(), 'invalid download root')
    files = {}
    for parent, dirs, names in os.walk(root, onerror=raise_error):
        path = Path(parent)
        if path == root and 'git2' in dirs:
            dirs.remove('git2')
        for d in dirs:
            require(not (path / d).is_symlink(), 'linked download directory')
        for name in sorted(names):
            if name.endswith(('.done', '.lock')):
                continue
            entry = path / name
            require(stat.S_ISREG(entry.lstat().st_mode), 'non-regular download')
            require(not name.endswith(('.tmp', '.bad-checksum', '.part')) and
                    '_bad-checksum_' not in name, 'incomplete download')
            files[entry.relative_to(root).as_posix()] = sha(entry)
    require(any(k.startswith('git2_') and k.endswith('.tar.gz') for k in files),
            'missing Git mirror tarballs')
    return files


def raise_error(error):
    raise error


def seal(work, out, batch, identity):
    require(re.fullmatch(r'acquire\.[A-Za-z0-9]{8}', batch), 'invalid mirror name')
    files = inventory(work / batch / 'downloads')
    data = json.dumps(dict(identity=identity, batch=batch, files=files),
                      sort_keys=True, indent=2).encode() + b'\n'
    key = hashlib.sha256(data).hexdigest()
    (out / f'mirror.{key}.json').write_bytes(data)
    # Only switch the active mirror once the complete manifest is available.
    with tempfile.NamedTemporaryFile('w', dir=out, delete=False) as tmp:
        tmp.write(key + '\n')
    os.replace(tmp.name, out / 'mirror.current')
    return key


def restore(work, out, key, identity, dest, reuse=False):
    require(re.fullmatch('[a-f0-9]{64}', key), 'invalid mirror digest')
    data = (out / f'mirror.{key}.json').read_bytes()
    require(hashlib.sha256(data).hexdigest() == key, 'mirror index digest mismatch')
    record = json.loads(data)
    require(record['identity'] == identity, 'review or host image changed')
    batch = record['batch']
    require(re.fullmatch(r'acquire\.[A-Za-z0-9]{8}', batch), 'invalid mirror name')
    source = work / batch / 'downloads'
    files = inventory(source)
    require(files == record['files'], 'mirror contents changed')
    if dest.exists():
        require(reuse and inventory(dest) == files, 'existing or changed download directory')
        return
    # Stage in a sibling. A failure cannot publish a partially restored cache.
    with tempfile.TemporaryDirectory(dir=dest.parent) as tmp:
        staging = Path(tmp) / 'downloads'
        for name in files:
            target = staging / name
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(source / name, target)
        require(inventory(staging) == files, 'copy verification failed')
        staging.rename(dest)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('action', choices=['seal', 'restore', 'reuse'])
    parser.add_argument('name')
    parser.add_argument('dest', nargs='?', type=Path)
    args = parser.parse_args()
    identity = dict(host=os.environ['ROTATE_HOST'], review=os.environ['ROTATE_REVIEW'])
    require(re.fullmatch('sha256:[0-9a-f]{64}', identity['host']) and
            re.fullmatch('[0-9a-f]{64}', identity['review']), 'invalid host or review ID')
    work, out = Path('/work'), Path('/out')
    if args.action == 'seal':
        print(seal(work, out, args.name, identity))
    else:
        require(args.dest is not None, 'missing destination')
        restore(work, out, args.name, identity, args.dest, args.action == 'reuse')


if __name__ == '__main__':
    main()
