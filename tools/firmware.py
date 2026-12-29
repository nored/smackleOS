#!/usr/bin/env python3
"""Download pm_sys and dsp_vbc from the RG Rotate V1.44 recovery package.

Only the two byte ranges are requested, never the whole 6.7 GB package.
Both files are checked against fixed SHA-256 values before they are kept."""
import argparse
import hashlib
import os
from pathlib import Path
import struct
import subprocess
import tempfile

URL = ('https://drive.usercontent.google.com/download?'
       'id=1dPmJk1nY9gvTtups1CF1hXQ-WHGoiF3P&export=download&confirm=t')
PM_SYS = dict(name='pm_sys-1.44.bin', start=231827456, size=1048576,
              sha='2a408c4e2721bb57480bf512a8615da70153e62a663f7d3b3681fbc929a37e9d')
# One LZ4 cluster of the EROFS vendor partition holds the whole profile.
DSP_VBC = dict(name='dsp_vbc', start=4330604544, size=4096, length=112604,
               sha='c6e8198854b3e5e4f1c113025a1c67a5d4ce8212ec96e2a8cc49cf76fd43b6db')


def fetch(start, size):
    data = subprocess.check_output([
        'curl', '-q', '--proto', '=https', '--proto-redir', '=https', '-fsSL',
        '--connect-timeout', '12', '--max-time', '180', '--retry', '2',
        '--range', f'{start}-{start + size - 1}', '--max-filesize', str(size), URL])
    if len(data) != size:
        raise ValueError(f'Expected {size} bytes, received {len(data)}')
    return data


def lz4_block(data, length):
    """Decode one raw LZ4 block."""
    out = bytearray()
    pos = 0

    def extend(count):
        nonlocal pos
        if count == 15:
            while True:
                byte = data[pos]
                pos += 1
                count += byte
                if byte != 255:
                    break
        return count

    while pos < len(data):
        token = data[pos]
        pos += 1
        count = extend(token >> 4)
        out += data[pos:pos + count]
        pos += count
        if pos >= len(data):
            break
        offset, = struct.unpack_from('<H', data, pos)
        pos += 2
        count = extend(token & 15) + 4
        if not 0 < offset <= len(out) or len(out) + count > length:
            raise ValueError('Invalid LZ4 block')
        for _ in range(count):
            out.append(out[-offset])
    if len(out) != length:
        raise ValueError('Unexpected LZ4 length')
    return bytes(out)


def verify(data, entry):
    if hashlib.sha256(data).hexdigest() != entry['sha']:
        raise ValueError(f"{entry['name']} does not match its checksum")
    return data


def stage(folder, entry, unpack=lambda data: data):
    path = folder / entry['name']
    if path.exists():
        verify(path.read_bytes(), entry)
        return
    data = verify(unpack(fetch(entry['start'], entry['size'])), entry)
    folder.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=folder) as temp:
        staged = Path(temp) / entry['name']
        staged.write_bytes(data)
        os.chmod(staged, 0o644)
        os.replace(staged, path)
    print('Fetched', path)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('folder', type=Path)
    args = parser.parse_args()
    stage(args.folder, PM_SYS)
    stage(args.folder, DSP_VBC,
          lambda data: lz4_block(data.lstrip(b'\0'), DSP_VBC['length']))


if __name__ == '__main__':
    main()
