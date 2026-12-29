import contextlib
import io
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

import reader


class Recovery(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tmp = tempfile.TemporaryDirectory()
        cls.addClassCleanup(cls.tmp.cleanup)
        cls.work = Path(cls.tmp.name)
        cls.sim = reader.prepare(cls.work, simulate=True)
        native = cls.work/"native"
        native.mkdir()
        cls.host = reader.prepare(native)

    def test_pins(self):
        data = reader.loaders()
        for bad in (data[:-1], data + b"x", b"!" + data[1:], data[:-1] + bytes([data[-1] ^ 1])):
            out = subprocess.run([self.host,"check"], input=bad, capture_output=True)
            self.assertEqual(out.returncode, 1)
        subprocess.run([self.host,"check"], input=data, check=True)

    def test_reject_other_actions(self):
        self.assertEqual(subprocess.call([self.host,"flash"]), 2)

    def test_simulation(self):
        data = subprocess.check_output([self.sim], timeout=20)
        dest = self.work/"capture"
        with contextlib.redirect_stdout(io.StringIO()) as reports:
            reader.save_pair(data, dest)
        self.assertIn("differs from stock", reports.getvalue())
        for i, marker in enumerate((b"~", b"}")):
            file = dest/f"boot{i}.img"
            self.assertEqual(file.read_bytes(), b"DHTB" + marker*(reader.SIZE - 4))
        with self.assertRaises(FileExistsError):
            reader.save_pair(data, dest)
        with self.assertRaises(ValueError):
            reader.save_pair(data[:-1], self.work/"partial")

    def test_abort(self):
        for fault in ("SIM_SHORT", "SIM_BAD_CRC"):
            out = subprocess.run([self.sim], env={**os.environ, fault:"1"},
                                 timeout=10, capture_output=True)
            self.assertEqual(out.returncode, 1, out.stderr)
            self.assertEqual(out.stdout, b"")


if __name__ == "__main__":
    unittest.main()
