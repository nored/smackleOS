"""Keep every verified build and switch between them. Never writes a device.

  release.py list
  release.py verify [ID]
  release.py rollback [ID]     default is the release that was active before
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import tempfile

from mirror import require, sha

LINE = re.compile(r'([0-9a-f]{64})  ([A-Za-z0-9._-]+)')


def folder(out, name):
    require(re.fullmatch('[0-9a-f]{16}', name), 'invalid release ID')
    return out/'releases'/name


def active(out, link='release'):
    path = out/link
    return Path(os.readlink(path)).name if path.is_symlink() else None


def point(out, link, name):
    """Replace one symlink atomically."""
    tmp = out/f'.{link}.tmp'
    tmp.unlink(missing_ok=True)
    tmp.symlink_to(Path('releases')/name)
    os.replace(tmp, out/link)


def listed(text):
    files = {}
    for line in text.splitlines():
        match = LINE.fullmatch(line)
        require(match and match[2] not in files, 'invalid checksum list')
        files[match[2]] = match[1]
    require('rotate-sd.img' in files, 'checksum list has no SD image')
    return files


def verify(out, name):
    path = folder(out, name)
    data = (path/'release.json').read_bytes()
    require(hashlib.sha256(data).hexdigest()[:16] == name, 'release record changed')
    record = json.loads(data)
    sums = {k: v['sha256'] for k, v in record['files'].items()}
    require(listed((path/'first.sha256').read_text()) == sums, 'checksum list changed')
    require((path/'first.mirror').read_text().strip() == record['mirror'], 'mirror identity changed')
    for file, entry in record['files'].items():
        image = path/'images'/file
        require(image.is_file() and image.stat().st_size == entry['size'] and
                sha(image) == entry['sha256'], f'{file} changed')
    return record


def switch(out, name):
    old = active(out)
    if old == name:
        return
    if old:
        point(out, 'release.previous', old)
    point(out, 'release', name)


def publish(out, deploy, sums, identity):
    """Copy the whole deploy directory. The listed files define the release."""
    text = sums.read_text()
    files = {name: dict(sha256=digest, size=(deploy/name).stat().st_size)
             for name, digest in sorted(listed(text).items())}
    data = json.dumps(dict(identity, files=files), indent=2, sort_keys=True).encode()+b'\n'
    name = hashlib.sha256(data).hexdigest()[:16]
    target = folder(out, name)
    if not target.exists():
        target.parent.mkdir(exist_ok=True)
        with tempfile.TemporaryDirectory(dir=target.parent, prefix='.new-') as tmp:
            stage = Path(tmp)/name
            shutil.copytree(deploy, stage/'images', symlinks=True)
            (stage/'release.json').write_bytes(data)
            (stage/'first.sha256').write_text(text)
            (stage/'first.mirror').write_text(identity['mirror']+'\n')
            stage.rename(target)
    # An incomplete copy or a damaged older copy never becomes active.
    verify(out, name)
    switch(out, name)
    return name


def rollback(out, name=None):
    name = name or active(out, 'release.previous')
    require(name, 'no earlier release')
    verify(out, name)
    switch(out, name)
    return name


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('action', choices=['list', 'verify', 'rollback', 'publish'])
    parser.add_argument('args', nargs='*')
    parser.add_argument('--out', type=Path, default=Path(__file__).resolve().parent.parent/'out')
    opts = parser.parse_args()
    out = opts.out
    if opts.action == 'publish':
        deploy, sums, key = opts.args
        identity = dict(host=os.environ['ROTATE_HOST'], review=os.environ['ROTATE_REVIEW'], mirror=key)
        print('Release', publish(out, Path(deploy), Path(sums), identity))
        return
    require(len(opts.args) <= 1, 'expected at most one release ID')
    name = opts.args[0] if opts.args else None
    if opts.action == 'list':
        for path in sorted(out.glob('releases/[0-9a-f]*')):
            mark = {active(out): 'active', active(out, 'release.previous'): 'previous'}.get(path.name, '')
            print(path.name, mark)
    elif opts.action == 'verify':
        name = name or active(out)
        require(name, 'no active release')
        verify(out, name)
        print('Verified', name)
    else:
        print('Active', rollback(out, name))


if __name__ == '__main__':
    main()
