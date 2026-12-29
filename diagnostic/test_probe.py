import gzip
import os
import pty
import struct
import subprocess
import threading
import tty
import unittest

import pack
import usb


class Transport(unittest.TestCase):
    def simulate(self, request, response):
        master, slave = pty.openpty()
        tty.setraw(slave)
        seen = []

        def peer():
            seen.append(os.read(master, 128))
            for piece in response:
                os.write(master, piece)

        worker = threading.Thread(target=peer, daemon=True)
        worker.start()
        try:
            return usb.exchange(slave, request, timeout=1)
        finally:
            worker.join(1)
            os.close(slave)
            os.close(master)
            self.assertEqual(seen, [b"\n" + request.encode() + b"\n"])

    def test_fragmented(self):
        self.assertEqual(self.simulate("status", [b"RGSD/", b"1\nkernel /proc/sys/kernel/osrelease 7.1", b"\nEND\n"]),
                         ["kernel /proc/sys/kernel/osrelease 7.1"])

    def test_ping(self):
        self.assertEqual(self.simulate("ping", [b"RGSD/1\nEND\n"]), [])

    def test_buttons(self):
        self.assertEqual(self.simulate("buttons", [b"RGSD/1\nbuttons pad 304\nEND\n"]),
                         ["buttons pad 304"])

    def test_absent(self):
        with self.assertRaises(TimeoutError):
            self.simulate("status", [b"RGSD/1\n"])

    def test_malformed(self):
        for frame in [b"wrong\nEND\n", b"RGSD/1\n\x1b[A\nEND\n",
                      b"RGSD/1\nbuttons pad 123\nEND\n", b"RGSD/1\nerror unsupported\nEND\n"]:
            with self.assertRaises(ValueError):
                self.simulate("status", [frame])

    def test_no_shell(self):
        with self.assertRaises(ValueError):
            usb.exchange(-1, "sh")


class Archive(unittest.TestCase):
    def binary(self, ph=1):
        binary = bytearray(128)
        binary[:6] = b"\x7fELF\x02\x01"
        struct.pack_into("<H", binary, 18, 183)
        struct.pack_into("<Q", binary, 32, 64)
        struct.pack_into("<HH", binary, 54, 56, 1)
        struct.pack_into("<I", binary, 64, ph)
        return bytes(binary)

    def test_no_interpreter(self):
        with self.assertRaises(ValueError):
            pack.pack(self.binary(3))

    def test_valid(self):
        binary = self.binary()
        cpio = pack.pack(binary)
        self.assertEqual(cpio, pack.pack(binary))
        self.assertEqual(len(gzip.decompress(cpio)) % 512, 0)
        names = subprocess.check_output(["bsdtar", "-tf", "-"], input=cpio)
        self.assertEqual(names.splitlines(), [b"dev", b"proc", b"sys", b"dev/console", b"init"])
        self.assertEqual(subprocess.check_output(["bsdtar", "-xOf", "-", "init"], input=cpio), binary)


if __name__ == "__main__":
    unittest.main()
