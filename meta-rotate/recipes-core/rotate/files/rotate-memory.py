# SPDX-License-Identifier: MIT
"""Check the same device-tree properties on the build host and running board."""
import os
import sys

DRAM = (0x80000000, 0xbffff000)
RESERVED = {
    'audio-mem': (0x87400000, 0x400000),
    'smem': (0x88000000, 0x40000),
    'pmsys': (0x88040000, 0x2c0000),
    'audiodsp-mem': (0x89000000, 0x600000),
    'cp-mem': (0x89600000, 0x4900000),
    'sml-mem': (0x94000000, 0x40000),
    'tos-mem': (0x94040000, 0x5fc0000),
    'sh-mem': (0x9a000000, 0x100000),
    'widevine-mem': (0xe3800000, 0xc800000),
    'faceid-mem': (0xfd270000, 0x500000),
}
# Union of fixed load windows before Linux starts. SD fits below audio.
# cboot also uses the space between U-Boot's log and the framebuffer
# and up to one boot slot for the combined ramdisk after the dump area.
LOAD_WINDOWS = ((0x80080000, 0x87400000), (0x9df00000, 0x9e000000),
                (0xa0000000, 0xa4000000))


def live(root):
    def properties(node):
        path = os.path.join(root, node.lstrip('/'))
        names = set(os.listdir(path))

        def get(name):
            if name not in names:
                return None
            with open(os.path.join(path, name), 'rb') as f:
                data = f.read(65537)
                if len(data) > 65536:
                    raise ValueError('oversized memory property')
                return data
        return get
    def children(node):
        path = os.path.join(root, node.lstrip('/'))
        return [entry.name for entry in os.scandir(path) if entry.is_dir(follow_symlinks=False)]
    properties.children = children
    return properties


def flattened(path):
    # Host-only dependency from dtc-native. Empty properties and missing
    # properties have different meanings, so enumerate names first.
    import subprocess
    def read(*args):
        return subprocess.check_output(['fdtget', *args], stderr=subprocess.DEVNULL,
                                       timeout=5).decode('ascii').split()

    def properties(node):
        names = set(read('-p', path, node))

        def get(name):
            if name not in names:
                return None
            return bytes(int(b, 16) for b in read('-t', 'bx', path, node, name))
        return get
    properties.children = lambda node: read('-l', path, node)
    return properties


def verify(properties):
    def check(node, required):
        get = properties(node)
        if get('status') not in (None, b'ok\0', b'okay\0'):
            raise ValueError('disabled node')
        for key, value in required.items():
            if get(key) != value:
                raise ValueError('unexpected memory property')

    def reg(extent):
        return b''.join(n.to_bytes(8, 'big') for n in extent)

    cells = {'#address-cells': (2).to_bytes(4, 'big'), '#size-cells': (2).to_bytes(4, 'big')}
    check('/', cells)
    check('/memory@80000000', {'device_type': b'memory\0', 'reg': reg(DRAM)})
    check('/reserved-memory', dict(cells, ranges=b''))
    for name, extent in RESERVED.items():
        check('/reserved-memory/'+name+'@'+format(extent[0], 'x'),
              {'reg': reg(extent), 'no-map': b'', 'reusable': None})
    for name in properties.children('/reserved-memory'):
        get = properties('/reserved-memory/' + name)
        if get('status') not in (None, b'ok\0', b'okay\0'):
            continue
        data = get('reg')
        if data is None:
            # Dynamic pools such as linux,cma are assigned later by Linux.
            size = get('size')
            if not size or len(size) != 8 or not any(size):
                raise ValueError('invalid dynamic reservation')
            continue
        if not data or len(data) % 16:
            raise ValueError('invalid reservation')
        for offset in range(0, len(data), 16):
            start = int.from_bytes(data[offset:offset+8], 'big')
            size = int.from_bytes(data[offset+8:offset+16], 'big')
            if start + size > 1 << 64:
                raise ValueError('reservation overflow')
            if size and any(start < high and start + size > low for low, high in LOAD_WINDOWS):
                raise ValueError('reservation overlaps boot data')


if __name__ == '__main__':
    try:
        if len(sys.argv) == 1:
            verify(live('/sys/firmware/devicetree/base'))
        elif len(sys.argv) == 3 and sys.argv[1] == '--dtb':
            import subprocess
            try:
                verify(flattened(sys.argv[2]))
            except subprocess.SubprocessError:
                raise ValueError('device tree reader failed') from None
        else:
            raise SystemExit(2)
    except (OSError, ValueError):
        sys.exit('FAIL firmware memory reservations')
    print('PASS firmware memory reservations')
