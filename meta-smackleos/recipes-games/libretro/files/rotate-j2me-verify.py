# SPDX-License-Identifier: MIT
"""Check unpacked content as mk/build-freej2me.sh does, without extracting it."""
import hashlib
from pathlib import Path, PurePosixPath
import sys
import tarfile
import zipfile

APP = 'freej2me_plus-lr.jar'
ARCHIVE = 'freej2me_plus_runtime_linux-arm64.tar.gz'
PREFIX = 'freej2me_plus_runtime/linux-arm64/'
APP_SHA = '318086740e74187c4700faf2ec7730e1941dc00f2c6f134a46eae2560510eeda'
RUNTIME_SHA = '73dc97a543d942b4ad40f569e41d82e2bbb85011c459ae9f51a46fab172b4e23'


def require(valid, reason):
    if not valid:
        raise ValueError('FreeJ2ME: '+reason)


def add(files, path, data):
    require(str(PurePosixPath(path)) == path and '..' not in path.split('/')
            and not path.startswith('/') and '\n' not in path and '\\' not in path
            and path not in files, 'unexpected entry '+path)
    files[path] = hashlib.sha256(data).hexdigest()


def tree(files):
    lines = (f'{files[key]}  ./{key}\n'.encode() for key in sorted(files))
    return hashlib.sha256(b''.join(lines)).hexdigest()


def verify(root):
    app = root/APP
    archive = root/ARCHIVE
    require(all(p.is_file() and not p.is_symlink() for p in (app,archive)), 'missing package files')
    jar_files = {}
    with zipfile.ZipFile(app) as jar:
        for entry in jar.infolist():
            if entry.is_dir():
                continue
            data = jar.read(entry)
            require(entry.date_time == (1980,1,1,0,0,0), 'JAR timestamps')
            add(jar_files, entry.filename, data)
            if entry.filename.endswith('.class'):
                require(data[:4] == b'\xca\xfe\xba\xbe' and data[6:8] == b'\0\x34', 'expected Java 8 bytecode')
        require(b'Main-Class: org.recompile.freej2me.Libretro' in jar.read('META-INF/MANIFEST.MF'),
                'wrong frontend')
    require('org/recompile/freej2me/Libretro.class' in jar_files and tree(jar_files)==APP_SHA,
            'application tree differs from smackleOS')

    with archive.open('rb') as stream:
        require(stream.read(8)[4:] == bytes(4), 'gzip timestamp')
    files = {}
    embedded = PREFIX+'bin/'+APP
    times = set()
    with tarfile.open(archive,mode='r|gz') as tar:
        for entry in tar:
            name = entry.name
            require(entry.uid == entry.gid == 0, 'archive ownership')
            times.add(entry.mtime)
            if entry.isdir():
                require(name in ('freej2me_plus_runtime',PREFIX[:-1]) or
                        (name.startswith(PREFIX) and '..' not in name.split('/')), 'directory '+name)
                continue
            require(entry.isfile() and name.startswith(PREFIX), 'unexpected runtime member '+name)
            data = tar.extractfile(entry).read()
            add(files,name,data)
            if name in (PREFIX+'bin/java',PREFIX+'lib/jspawnhelper'):
                require(entry.mode & 0o111 == 0o111, 'not executable '+name)
            if name in (PREFIX+'bin/java',PREFIX+'lib/jspawnhelper') or name.endswith('.so'):
                require(data[:6] == b'\x7fELF\x02\x01' and data[18:20] == b'\xb7\x00',
                        'wrong runtime architecture '+name)
    require(len(times)==1, 'runtime timestamps')
    require(files.pop(embedded,None) == hashlib.sha256(app.read_bytes()).hexdigest(),
            'inconsistent embedded application')
    for item in ('bin/java','lib/modules','lib/server/libjvm.so','lib/jspawnhelper',
                 'lib/libawt_headless.so','lib/libfontmanager.so','lib/libjsound.so',
                 'lib/fonts/DejaVuSans.ttf','lib/fonts/LICENSE-DejaVu','lib/fontconfig.properties'):
        require(PREFIX+item in files,'missing '+item)
    require(tree(files)==RUNTIME_SHA, 'runtime tree differs from smackleOS')


if __name__ == '__main__':
    verify(Path(sys.argv[1]))
    print('Verified FreeJ2ME application and ARM64 runtime',APP_SHA,RUNTIME_SHA)
