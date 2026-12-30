"""One notice file for the vendored crates: name, license, own license texts."""
import hashlib
from pathlib import Path
import re
import tomllib

NAMES = re.compile(r'(?i)^(un)?(licen[cs]e|copying|notice|copyright)')


def notices(vendor):
    texts, rows = {}, []
    for crate in sorted(Path(vendor).iterdir()):
        with open(crate/'Cargo.toml', 'rb') as f:
            package = tomllib.load(f)['package']
        used = []
        for file in sorted(crate.iterdir()):
            if not NAMES.match(file.name) or not file.is_file():
                continue
            text = file.read_text(errors='replace').replace('\r\n', '\n').strip()
            if not text:
                continue
            key = hashlib.sha256(text.encode()).hexdigest()
            used.append(texts.setdefault(key, (len(texts) + 1, text))[0])
        licence = package.get('license') or ('see text' if used else None)
        if not licence:
            raise SystemExit('No license declared: ' + crate.name)
        authors = ', '.join(package.get('authors', []))
        rows.append('%s %s\n    License: %s\n%s%s    Texts: %s\n' % (
            package['name'], package['version'], licence,
            '    Authors: %s\n' % authors if authors else '',
            '    Source: %s\n' % package['repository'] if package.get('repository') else '',
            ', '.join(map(str, used)) or 'standard text in /usr/share/common-licenses'))
    if not rows:
        raise SystemExit('No crates')
    head = ('Rust libraries vendored with smackle-meshnet. Some of them are used only\n'
            'while building or on other systems. Numbers refer to the texts below.\n\n')
    body = ''.join('\n===== Text %d =====\n\n%s\n' % value for value in texts.values())
    return head + '\n'.join(rows) + body


if __name__ == '__main__':
    import sys
    Path(sys.argv[2]).write_text(notices(sys.argv[1]), encoding='utf-8')
