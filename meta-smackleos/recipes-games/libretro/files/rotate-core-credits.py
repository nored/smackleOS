"""Preserve file-specific notices from the pinned emulator source trees."""
from pathlib import Path
import re


def credits(source, name):
    root = Path(source)
    parts = []
    # The libretro-common MIT grants can be specific to a single file.
    # Retain the upstream headers with their path, including bundled tools.
    for path in sorted(root.rglob('*')):
        rel = path.relative_to(root)
        if name == 'fbneo' and rel.parts[:2] == ('projectfiles','xcode'):
            continue
        if any(part.startswith('.') for part in rel.parts):
            continue  # in particular Quilt's .pc backup tree
        if path.suffix not in ('.h', '.c', '.cpp', '.hpp', '.cxx') or not path.is_file():
            continue
        if path.is_symlink():
            raise ValueError(f'Unexpected symlink in {name}')
        for header in re.findall(rb'/\*.*?\*/', path.read_bytes(), re.S):
            if b'permission is hereby granted, free of charge' in header.lower():
                parts.append(str(rel).encode()+b'\n'+header+b'\n')
    if not parts:
        raise ValueError(f'No embedded MIT notices in {name}')
    (root/'MIT-NOTICES').write_bytes(b'\n'.join(parts))
    if name == 'bluemsx':
        data = root/'system/bluemsx'
        (root/'CBIOS-NOTICE').write_bytes((data/'Machines/MSX2 - C-BIOS/cbios.txt').read_bytes())
        headers = []
        for xml in sorted((data/'Databases').glob('msx*.xml')):
            comment = re.search(rb'<!--.*?-->', xml.read_bytes(), re.S)
            if not comment or '©'.encode() not in comment[0]:
                raise ValueError('missing blueMSX database attribution')
            headers.append(xml.name.encode()+b'\n'+comment[0])
        (root/'MSX-DATABASE-NOTICES').write_bytes(b'\n'.join(headers)+b'\n')
    if name == 'opera':
        import hashlib
        import zlib
        header = (root/'opera_boot.h').read_bytes()
        encoded = bytes(int(v,16) for v in re.findall(rb'0x([0-9a-f]{2})\b',header))
        raw = zlib.decompress(encoded)
        if (len(encoded) != 7270 or len(raw) != 131072 or
                hashlib.sha256(raw).hexdigest() != '6cbd0664c36e64c315b699b43dfc27c176597ef8f393279f199986fa5b6ba3bb'):
            raise ValueError('Opera Boot content differs')
    extra = {
        'mame2003_plus': [('src/libretro-deps/libFLAC/stream_decoder.c', 31, 'FLAC-NOTICE'),
                          ('src/lib/zlib/unzip.h', 41, 'MINIZIP-NOTICE')],
        'opera': [('libopera/opera_arm.c', 29, 'FREEDO-NOTICE'),
                  ('opera_boot.h', 10, 'OPERA-BOOT-NOTICE')],
        'bluemsx': [('Src/VideoChips/V9938.c', 13, 'V9938-NOTICE')],
        'picodrive': [('cpu/sh2/mame/sh2.c', 26, 'SH2-NOTICE')],
        'mednafen_wswan': [('mednafen/wswan/v30mz.c', 18, 'V30MZ-NOTICE')],
        'neocd': [('src/3rdparty/z80/z80.cpp', 18, 'Z80-NOTICE'),
                  ('src/3rdparty/ym/ym2610.cpp', 16, 'YM2610-NOTICE')],
    }
    for path, end, filename in extra.get(name, []):
        data = (root/path).read_bytes().splitlines(keepends=True)
        (root/filename).write_bytes(b''.join(data[:end]))
