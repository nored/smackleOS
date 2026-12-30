#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Give the ZyperOS sources the names of this fork.

    rename-upstream.py DIR...              ZyperOS sources
    rename-upstream.py --patches FILE...   its patches for other projects

Renames files, folders and text below every DIR. The build runs it after the
patches, so a newer ZyperOS version gets the same treatment. It stops when it
meets something that needs a look. DIR itself keeps its name. In a patch for
another project it changes the added lines alone: the description says who
wrote the patch, and the other lines are that project's. Name all patches of a
project together, since a later one can quote a line that an earlier one adds.

Kept, because the license and the credits need them: license files, copyright
lines, links to the ZyperOS project and the credits in KEEP."""
import os
import pathlib
import re
import sys

NAMES = (('ZyperOS', 'smackleOS'), ('zyperos', 'smackleos'), ('ZYPEROS', 'SMACKLEOS'),
         ('Zyper', 'Smackle'), ('zyper', 'smackle'), ('ZYPER', 'SMACKLE'), ('zyhome', 'smacklehome'),
         ('ZYHOME', 'SMACKLEHOME'))
NAME = re.compile('|'.join(old for old, _ in NAMES))
NEW = dict(NAMES)
LICENSES = re.compile(r'^(LICENSE.*|LICENSES|NOTICE.*|TRADEMARK.*|THIRD-PARTY.*|COPYING.*|.*\.notice)$')
KEEP = re.compile(r'''^.*(?:Copyright|Tarik\ Caramanico).*$
    | tarikbc/ZyperOS | [\w.-]*zyperos\.com
    | MENU_NOTE\("ZyperOS"\) | "ZyperOS\ Installer,\ Android" | "\ \(ZyperOS\ "''', re.X | re.M)
# Git's folder, and the patches and saved originals that quilt keeps
SKIP = ('.git', '.pc', 'patches')
# A comparison of the first letters: the count grows with the name.
FIRST = (re.compile(r'(\b(?:strn(?:case)?cmp|memcmp)\([^;"\n]*"([^"\n]*)"\s*,\s*)(\d+)(?=\s*\))'),
         re.compile(r'(\b(?:strn(?:case)?cmp|memcmp)\(\s*"([^"\n]*)"\s*,[^;"\n]*,\s*)(\d+)(?=\s*\))'))
# Texts with a fixed length: file, before, after. A USB drive has 8 letters for
# its maker and 16 for its name. The mark at the end of an upload has 16.
DRIVE = 'plastron/buildroot/package/usbdrive/src/inquiry.h'
TEXTS = ((DRIVE, '#define INQUIRY_VENDOR   "ZyperOS"', '#define INQUIRY_VENDOR   "Smackle"'),
         (DRIVE, '"ZyperOS Games partition"', '"Smackle Games partition"'),
         (DRIVE, '"ZyperOS Second card"', '"Smackle Second card"'),
         ('src/hare.c', '"--zyperos-pad--\\n"', '"--smackle-pad--\\n"'),
         ('res/web/app.js', "'--zyperos-pad--\\n'", "'--smackle-pad--\\n'"))
# Other lengths that belong to a name: file, before, after.
LENGTHS = (('src/syncfolders.c', '&& id[14]) return SG_SAVES', '&& id[16]) return SG_SAVES'),
           ('src/xfer_screen.c', 'for (p = name + 9; *p; p++)', 'for (p = name + 11; *p; p++)'),
           # Linux keeps 15 letters of a process name
           ('src/main.c', 'if (strcmp(comm, "zyperos-update"))', 'if (strcmp(comm, "smackleos-updat"))'),
           ('src/syncbios.c', 'if (l > 12 && !strcmp(name + l - 12, ".zyperos-new"))',
            'if (l > 14 && !strcmp(name + l - 14, ".zyperos-new"))'))
COUNTED = re.compile(r'(?:cmp|strstr|memcpy)\([^"\n;]*[+-]\s*(?:[2-9]|\d\d)\b[^"\n;]*"[^"\n]*(?:%s)'
                     r'|strstr\([^"\n;]*"[^"\n]*(?:%s)[^"\n]*"\)\s*\+' % (NAME.pattern, NAME.pattern))


def new_name(text):
    return NAME.sub(lambda m: NEW[m[0]], text)


def grow(match):
    literal, count = match[2], int(match[3])
    count += sum(len(NEW[m[0]]) - len(m[0]) for m in NAME.finditer(literal) if m.end() <= count)
    return match[1] + str(count)


def convert(text, path, code):
    problems = []
    for name, old, new in TEXTS:
        if path == name:
            if text.count(old) != 1:
                problems.append(f'{path}: {old} has changed, see TEXTS')
            text = text.replace(old, new)
    if code:
        for name, old, new in LENGTHS:
            if path == name:
                if text.count(old) != 1:
                    problems.append(f'{path}: "{old}" has changed, see LENGTHS')
                text = text.replace(old, new)
        for n, line in enumerate(text.split('\n') if not path.endswith('-check.c') else [], 1):
            if COUNTED.search(line) and not any(new in line for _, _, new in LENGTHS):
                problems.append(f'{path}:{n}: a number beside the name, see LENGTHS: {line.strip()[:110]}')
        for pattern in FIRST:
            text = pattern.sub(grow, text)
    out, at = [], 0
    for kept in KEEP.finditer(text):
        out += [new_name(text[at:kept.start()]), kept[0]]
        at = kept.end()
    return ''.join(out) + new_name(text[at:]), problems


def lock(text):
    """Cargo.lock with its packages in order again, which cargo --locked checks"""
    head, *packages = text.rstrip('\n').split('\n\n[[package]]\n')
    packages.sort(key=lambda p: re.match(r'name = "([^"]+)"', p)[1])
    return '\n\n[[package]]\n'.join([head] + packages) + '\n'


def run(top):
    problems, texts, moved = [], 0, 0
    for folder, folders, files in os.walk(top):
        folders[:] = [f for f in folders if not LICENSES.match(f) and f not in SKIP]
        for name in files:
            path = pathlib.Path(folder)/name
            if path.is_symlink():
                target = os.readlink(path)
                if new_name(target) != target:
                    path.unlink()
                    path.symlink_to(new_name(target))
                continue
            if LICENSES.match(name) or not path.is_file():
                continue
            data = path.read_bytes()
            if not NAME.search(data.decode('latin-1')):
                continue
            try:
                text = data.decode('utf-8')
            except UnicodeDecodeError:
                text = None
            if text is None or '\0' in text:
                problems.append(f'{path}: the name is in a binary file')
                continue
            text, found = convert(text, path.relative_to(top).as_posix(), name.endswith(('.c', '.h', '.cpp')))
            problems += [f'{top}/{line}' for line in found]
            if name == 'Cargo.lock':
                text = lock(text)
            path.write_bytes(text.encode('utf-8'))
            texts += 1
    for folder, folders, files in os.walk(top, topdown=False):
        if any(part in SKIP for part in pathlib.Path(folder).relative_to(top).parts):
            continue
        for name in files + folders:
            if NAME.search(name) and not LICENSES.match(name):
                target = pathlib.Path(folder)/new_name(name)
                if target.exists():
                    problems.append(f'{target} exists already')
                    continue
                (pathlib.Path(folder)/name).rename(target)
                moved += 1
    print(f'{top}: {texts} files changed, {moved} renamed')
    return problems


def patches(names):
    # Bytes in and out: some of these projects end their lines with CR LF
    texts = {name: pathlib.Path(name).read_bytes().split(b'\n') for name in names}
    renamed = lambda line: new_name(line.decode('latin-1')).encode('latin-1')
    ours = set()
    for lines in texts.values():
        for i, line in enumerate(lines):
            if line.startswith(b'+') and not line.startswith(b'+++ ') and b'Copyright' not in line:
                lines[i] = renamed(line)
                ours.add(lines[i][1:])
    for name, lines in texts.items():
        # A later patch may show or remove a line that an earlier one adds
        for i, line in enumerate(lines):
            if line[:1] in (b' ', b'-') and renamed(line) != line and renamed(line)[1:] in ours:
                lines[i] = renamed(line)
        pathlib.Path(name).write_bytes(b'\n'.join(lines))


if __name__ == '__main__':
    if sys.argv[1:2] == ['--patches']:
        patches(sys.argv[2:])
        sys.exit()
    wrong = [p for top in sys.argv[1:] for p in run(top)]
    if wrong:
        sys.exit('\n'.join(wrong))
