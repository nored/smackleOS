# SPDX-License-Identifier: MIT
"""Generate original TIC-80 input for the image smoke test inside BitBake."""
from pathlib import Path
import struct
import zlib

# Each language writes its numeric id through the guest API. Lua also
# records the live button mask. The JavaScript probe travels as a PNG.
PROGRAMS = {
    'lua': (10, 'function TIC()\n pmem(0,10)\n pmem(1,btn())\nend\n'),
    'js': (12, 'function TIC() { pmem(0,12); }\n'),
    'moon': (13, '_G.TIC = ->\n  pmem(0, 13)\n'),
    'fennel': (14, '(global TIC (fn [] (pmem 0 14)))\n'),
    'squirrel': (15, 'function TIC() { pmem(0,15); }\n'),
    'wren': (16, 'class Game is TIC {\n  construct new() {}\n  TIC() { TIC.pmem(0, 16) }\n}\n'),
    'wasm': (17, '// script: wasm\n'),
    'janet': (18, '(import tic80)\n(defn TIC [] (tic80/pmem 0 18))\n'),
    'scheme': (19, '(define (TIC) (t80::pmem 0 19))\n'),
    'python': (20, 'def TIC():\n    pmem(0, 20)\n'),
    'yue': (21, '_G.TIC = ->\n  pmem(0, 21)\n'),
}


def wasm():
    # env.pmem(i32, i64) -> i32 and TIC() -> void. Import the four
    # pages already created by TIC-80. This module has no other imports.
    def field(data):
        assert len(data) < 128
        return bytes([len(data)]) + data

    def section(tag, data):
        return bytes([tag]) + field(data)

    body = b'\x00\x41\x00\x42\x11\x10\x00\x1a\x0b'  # drop(pmem(0,17))
    return (b'\0asm\x01\0\0\0'
            + section(1, b'\x02\x60\x02\x7f\x7e\x01\x7f\x60\x00\x00')
            + section(2, b'\x02'+field(b'env')+field(b'pmem')+b'\0\0'
                      + field(b'env')+field(b'memory')+b'\x02\x01\x04\x04')
            + section(3, b'\x01\x01')
            + section(7, b'\x01'+field(b'TIC')+b'\x00\x01')
            + section(10, b'\x01'+field(body)))


def png(cart):
    def chunk(tag, data):
        return struct.pack('>I',len(data))+tag+data+struct.pack('>I',zlib.crc32(tag+data))
    return (b'\x89PNG\r\n\x1a\n'
            + chunk(b'IHDR',struct.pack('>IIBBBBB',1,1,8,6,0,0,0))
            + chunk(b'IDAT',zlib.compress(b'\x00\x00\x00\x00\xff'))
            + chunk(b'caRt',zlib.compress(cart)) + chunk(b'IEND',b''))


def write_header(output):
    def chunk(kind, data):
        return struct.pack('<BHB',kind,len(data),0)+data
    table = []
    with output.open('w') as stream:
        for name, (identifier, code) in PROGRAMS.items():
            cart = chunk(17,b'') + chunk(5,code.encode()) + chunk(20,bytes([identifier]))
            if name == 'wasm':
                cart += chunk(19,wasm())
            if name == 'js':
                cart = png(cart)
            ext = 'png' if name == 'js' else 'tic'
            values = ','.join(map(str,cart))
            print(f'static const unsigned char probe_{name}[] = {{ {values} }};',file=stream)
            table.append(f'    {{ "{name}.{ext}", probe_{name}, sizeof probe_{name}, {identifier} }},')
        print('static const struct tic_probe tic_probes[] = {', *table, '};',sep='\n',file=stream)


if __name__ == '__main__':
    write_header(Path('tic-probes.h'))
