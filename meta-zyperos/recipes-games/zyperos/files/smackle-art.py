#!/usr/bin/env python3
"""Put the pictures of Smackle, the dachshund, into the launcher's source.
smackle-art.py PICTURES SOURCE WEB    after smackle-art.patch

Writes SOURCE/src/smackle-sprites.h, and the loading loop, the picture on About
and the web pages' pictures under the names ZyperOS has for its own. Needs no
image library."""
import json
import pathlib
import re
import struct
import sys
import zlib

HEADS = ('rest', 'blink', 'happy', 'sad', 'wrong', 'asleep', 'ears-1', 'ears-2', 'landing')
BODIES = ('stand', 'glad-0', 'glad-1', *(f'walk-{i}' for i in range(8)), *(f'run-{i}' for i in range(8)),
          'jump-up', 'jump-top', 'jump-down', 'lying', *(f'crawl-{i}' for i in range(4)),
          *(f'doze-{i}' for i in range(4)), *(f'curled-{i}' for i in range(3)),
          *(f'yawn-{i}' for i in range(4)), *(f'fly-{i}' for i in range(4)))
LETTERS = '.kCEFMITOHJQV'      # none, then the palette's colours in their order


def read_png(path):
    """Width, height and rows of (r, g, b, a)"""
    data = path.read_bytes()
    if data[:8] != b'\x89PNG\r\n\x1a\n':
        sys.exit(f'{path} is no PNG')
    at, packed, palette, clear = 8, b'', b'', b''
    while at < len(data):
        size, kind = struct.unpack('>I4s', data[at:at + 8])
        part = data[at + 8:at + 8 + size]
        at += 12 + size
        if kind == b'IHDR':
            w, h, depth, colour, _, _, lace = struct.unpack('>IIBBBBB', part)
        elif kind == b'PLTE':
            palette = part
        elif kind == b'tRNS':
            clear = part
        elif kind == b'IDAT':
            packed += part
    if depth != 8 or lace or colour not in (2, 3, 6):
        sys.exit(f'{path}: only 8 bit colour or palette pictures are read')
    n = {2: 3, 3: 1, 6: 4}[colour]
    raw, old, rows = zlib.decompress(packed), bytearray(w * n), []
    for y in range(h):
        kind, line = raw[y * (w * n + 1)], bytearray(raw[y * (w * n + 1) + 1:(y + 1) * (w * n + 1)])
        for x in range(w * n):
            a, b, c = line[x - n] if x >= n else 0, old[x], old[x - n] if x >= n else 0
            if kind == 1:
                add = a
            elif kind == 2:
                add = b
            elif kind == 3:
                add = (a + b) // 2
            elif kind == 4:
                p = a + b - c
                add = min((abs(p - a), 0, a), (abs(p - b), 1, b), (abs(p - c), 2, c))[2]
            else:
                add = 0
            line[x] = (line[x] + add) & 255
        old = line
        if colour == 3:
            rows.append([(*palette[3 * v:3 * v + 3], clear[v] if v < len(clear) else 255) for v in line])
        else:
            rows.append([(*line[x:x + 3], line[x + 3] if n == 4 else 255) for x in range(0, w * n, n)])
    return w, h, rows


def write_png(path, rows):
    raw = b''.join(b'\0' + bytes(v for p in row for v in p) for row in rows)
    part = lambda kind, data: struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))
    path.write_bytes(b'\x89PNG\r\n\x1a\n' + part(b'IHDR', struct.pack('>IIBBBBB', len(rows[0]), len(rows), 8, 6, 0, 0, 0)) +
                     part(b'IDAT', zlib.compress(raw, 9)) + part(b'IEND', b''))


def cells(path, size):
    """A picture as the palette's numbers, 0 for none"""
    w, h, rows = read_png(path)
    if (w, h) != size:
        sys.exit(f'{path} is {w} x {h} and not {size[0]} x {size[1]}')
    try:
        return [[palette.index(p[:3]) if p[3] == 255 else {0: 0}[p[3]] for p in row] for row in rows]
    except (ValueError, KeyError):
        sys.exit(f'{path} has a colour that is not in palette.txt')


def box(grids):
    at = [(x, y) for g in grids for y, r in enumerate(g) for x, v in enumerate(r) if v]
    return min(x for x, _ in at), min(y for _, y in at), max(x for x, _ in at) + 1, max(y for _, y in at) + 1


def table(name, size, names, grids, start):
    out = f'enum {{ {", ".join(start + n.upper().replace("-", "_") for n in names)} }};\n' if start else ''
    out += f'static const uint8_t {name}[{len(names)}][{size[1]}][{size[0]}] = {{\n'
    for n in names:
        out += f'\t{{ /* {n} */\n' + ''.join('\t\t{ ' + ','.join(map(str, r)) + ' },\n' for r in grids[n]) + '\t},\n'
    return out + '};\n'


def sprites(path):
    heads = '\n'.join(f'#define SMACKLE_{name}_W {w}\n#define SMACKLE_{name}_H {h}\n#define SMACKLE_{name}_ROWS {b[3] - b[1]}'
                      for name, (w, h), b in (('LARGE', (48, 40), box([large['rest']])), ('SMALL', (28, 24), box([small['rest']]))))
    path.write_text('/* Smackle\'s pictures, made by smackle-art.py. Each cell is a colour of zy_rgb. */\n'
                    f'#define SMACKLE_RGB {{ 0, {", ".join("0x%02X%02X%02X" % c for c in palette[1:11])} }}\n{heads}\n'
                    '#ifdef SMACKLE_HEADS\n' + table('smackle_large', (48, 40), HEADS, large, 'SMACKLE_') +
                    table('smackle_small', (28, 24), HEADS, small, '') + '#endif\n#ifdef SMACKLE_BODIES\n' +
                    table('smackle_body', (48, 42), BODIES, body, 'SMACKLE_') + '#endif\n')


def loading(folder):
    old = sorted(folder.glob('zyper-*.png'))
    if [p.name for p in old] != [f'zyper-{i:02d}.png' for i in range(12)]:
        sys.exit(f'{folder} does not have the 12 loading pictures')
    for i, path in enumerate(old):
        w, h, rows = read_png(art/'loading'/f'{i:02d}.png')
        if (w, h) != (60, 58):
            sys.exit(f'Loading picture {i} is {w} x {h}')
        write_png(path, [[p for p in row for _ in range(2)] for row in rows for _ in range(2)])


def about(path):
    w, h, rows = read_png(art/'about.png')
    if (w, h) != (300, 400):
        sys.exit(f'The picture on About is {w} x {h}')
    radius = 24
    for y in range(h):
        for x in range(w):
            cx, cy = min(max(x + .5, radius), w - radius), min(max(y + .5, radius), h - radius)
            far = ((x + .5 - cx) ** 2 + (y + .5 - cy) ** 2) ** .5
            rows[y][x] = (*rows[y][x][:3], round(255 * min(1, max(0, radius + .5 - far))))
    write_png(path, rows)


def svg(path, size, grid):
    out = ''
    dx, dy = (size[0] - len(grid[0])) // 2, (size[1] - len(grid)) // 2
    for c in range(1, len(palette)):
        d = ''
        for y, r in enumerate(grid):
            for m in re.finditer(LETTERS[c] + '+', ''.join(LETTERS[v] for v in r)):
                d += f'M{m.start() + dx} {y + dy}h{len(m[0])}v1h-{len(m[0])}z'
        if d:
            out += '<path fill="#%02X%02X%02X" d="%s"/>' % (*palette[c], d)
    path.write_text(f'<svg viewBox="0 0 {size[0]} {size[1]}" xmlns="http://www.w3.org/2000/svg" '
                    f'shape-rendering="crispEdges" role="img" aria-label="Smackle">{out}</svg>\n')


def web(folder):
    for name, pose in (('zyper', 'rest'), ('zyper-shut', 'blink'), ('zyper-wrong', 'wrong'), ('zyper-land', 'landing')):
        svg(folder/f'{name}.svg', (30, 29), small[pose])
    svg(folder/'icon.svg', (21, 21), cells(art/'icon.png', (21, 21)))
    for name, logo in (('mark', 'dark'), ('mark-light', 'light')):
        (folder/f'{name}.svg').write_bytes((art/f'logo-{logo}.svg').read_bytes())


def runs(row):
    return re.sub(r'(.)\1*', lambda m: m[1] + (str(len(m[0])) if len(m[0]) > 1 else ''), ''.join(LETTERS[v] for v in row))


def play(path):
    """His sleep on the second player's page"""
    text = path.read_text()
    start = text.index('window.P2ART = ') + 15
    data = json.loads(text[start:].rstrip().rstrip(';'))
    ours = re.compile(r'(down|doze|nap)-')
    data['s'] = {k: v for k, v in data['s'].items() if not ours.match(k)}
    frames = {'down-0': 'stand', 'down-1': 'lying', 'doze-shut': 'doze-3'}
    frames |= {f'doze-{i}': f'doze-{(i * 3 + 3) // 7}' for i in range(8)} | {f'nap-{i}': f'curled-{i}' for i in range(3)}
    used = {v for n in frames.values() for r in body[n] for v in r if v}
    for v in used:
        letter = LETTERS[v]
        if letter == 'k':
            continue
        if letter in data['pal']:
            sys.exit(f'The colour letter {letter} is taken on the second player\'s page')
        data['pal'][letter] = '#%02X%02X%02X' % palette[v]
    # The line round him has a letter of its own: k is the page's
    data['pal']['n'] = '#%02X%02X%02X' % palette[1]
    b = box([body[n] for n in frames.values()])
    for name, n in frames.items():
        data['s'][name] = [runs(r[b[0]:b[2]]).replace('k', 'n') for r in body[n][b[1]:b[3]]]
    data['nap'] = {'down': 2, 'doze': 8, 'frames': 3, 'zee': [31 - b[0], 25 - b[1]]}
    path.write_text(text[:start] + json.dumps(data, separators=(',', ':')) + ';\n')


art, source, pages = map(pathlib.Path, sys.argv[1:4])
palette = [None] + [tuple(int(line[i:i + 2], 16) for i in (1, 3, 5))
                    for line in (art/'palette.txt').read_text().splitlines() if line]
if len(palette) != len(LETTERS) or palette[11:] != [(255, 0, 255), (128, 0, 128)]:
    sys.exit('palette.txt needs ten colours, then the cape and its lining')
large = {n: cells(art/'head-large'/f'{n}.png', (48, 40)) for n in HEADS}
small = {n: cells(art/'head-small'/f'{n}.png', (28, 24)) for n in HEADS}
FILES = {'glad': 'happy', 'curled': 'asleep'}
body = {n: cells(art/'body'/f'{re.sub("^[a-z]+", lambda m: FILES.get(m[0], m[0]), n)}.png', (48, 42)) for n in BODIES}
sprites(source/'src/smackle-sprites.h')
loading(source/'design/illustrations/loading')
about(source/'design/brand/zyper-photo.png')
web(pages/'res/web')
play(pages/'res/web/play/art.js')
