#!/usr/bin/env python3
"""Use the provisioned tester account on one explicitly selected Linux USB gadget."""
import argparse
import fcntl
import os
from pathlib import Path
import plistlib
import re
import select
import signal
import stat
import subprocess
import sys
import tempfile
import termios
import tty

GADGET = (0x1d6b, 0x0104)
REQUEST = b'\x05SSH!'
ACK = b'\x06'
# No user input in the proxy command line. The proxy uses its own explicit port.
PROXY = 'ProxyCommand="$SERIAL_PYTHON" -I -B "$SERIAL_CLIENT" --proxy'


def mac_ports(nodes, parent=None):
    for node in nodes:
        device = parent
        if 'idVendor' in node or 'idProduct' in node:
            device = (node.get('idVendor'), node.get('idProduct'))
        if device == GADGET and 'IOCalloutDevice' in node:
            yield node['IOCalloutDevice']
        yield from mac_ports(node.get('IORegistryEntryChildren', ()), device)


def is_gadget(port, sysfs=Path('/sys/class/tty')):
    if sys.platform == 'darwin' and re.fullmatch(r'/dev/cu\.usbmodem[-.A-Za-z0-9_]+', port):
        tree = subprocess.check_output(['/usr/sbin/ioreg', '-a', '-l', '-r', '-c', 'IOUSBHostDevice'],
                                       stderr=subprocess.DEVNULL, timeout=5)
        return port in mac_ports(plistlib.loads(tree))
    if sys.platform.startswith('linux') and re.fullmatch(r'/dev/ttyACM[0-9]+', port):
        dev = (sysfs/Path(port).name/'device').resolve(strict=True)
        for node in (dev, *dev.parents):
            if (node/'idVendor').exists() or (node/'idProduct').exists():
                return tuple(int((node/f).read_text().strip(),16)
                             for f in ('idVendor','idProduct')) == GADGET
    return False


def relay(line, source=0, sink=1):
    """Bound each direction separately so a slow reader cannot stall both."""
    for fd in (source, sink, line):
        os.set_blocking(fd, False)
    send, receive = bytearray(), bytearray()
    inputs = {source: send, line: receive}
    outputs = {line: send, sink: receive}
    while inputs or send or receive:
        can_read = [fd for fd, buf in inputs.items() if len(buf) < 65536]
        can_write = [fd for fd, buf in outputs.items() if buf]
        readable, writable, _ = select.select(can_read, can_write, [])
        for fd in writable:
            buf = outputs[fd]
            try:
                n = os.write(fd, buf)
            except BlockingIOError:
                continue
            if not n:
                raise OSError('zero-length write')
            del buf[:n]
        for fd in readable:
            try:
                data = os.read(fd, 16384)
            except BlockingIOError:
                continue
            if not data:
                inputs.clear()
                # Flush the SSH disconnect on client EOF. On USB hangup
                # only drain data already received from the device.
                (send if fd == line else receive).clear()
                break
            inputs[fd].extend(data)


def transport(fd, source=0, sink=1):
    old = termios.tcgetattr(fd)
    try:
        tty.setraw(fd)
        attrs = termios.tcgetattr(fd)
        attrs[0] &= ~(termios.IXOFF | termios.IXANY)
        attrs[2] &= ~getattr(termios, 'CRTSCTS', 0)
        attrs[2] |= termios.CLOCAL | termios.CREAD
        attrs[4] = attrs[5] = termios.B115200
        termios.tcsetattr(fd, termios.TCSANOW, attrs)
        if os.write(fd, REQUEST) != len(REQUEST) or not select.select([fd], [], [], 4)[0]:
            raise OSError('no serial response')
        if os.read(fd, 1) != ACK:
            raise OSError('invalid serial response')
        relay(fd, source, sink)
    finally:
        # Discard any final transport bytes before restoring canonical mode.
        termios.tcsetattr(fd, termios.TCSAFLUSH, old)


def proxy(port):
    if not is_gadget(port):
        raise OSError('expected the Linux CDC ACM device')
    fd = os.open(port, os.O_RDWR | os.O_NONBLOCK | os.O_NOCTTY | os.O_NOFOLLOW)
    try:
        info = os.fstat(fd)
        if not stat.S_ISCHR(info.st_mode) or info.st_rdev != os.stat(port).st_rdev:
            raise OSError('device changed')
        fcntl.ioctl(fd, termios.TIOCEXCL)
        transport(fd)
    finally:
        os.close(fd)


def session(port, hosts, key, shell=False, run=subprocess.run):
    import remote
    env = dict(PATH=os.defpath, LC_ALL='C', SHELL='/bin/sh', SERIAL_PORT=port,
               SERIAL_PYTHON=sys.executable, SERIAL_CLIENT=str(Path(__file__).resolve()))
    with tempfile.TemporaryDirectory() as work:
        pinned = Path(work)/'known_hosts'
        pinned.write_bytes(hosts.read_bytes())
        options = remote.key_options(pinned, key)
        cmd = ['ssh', *options, '-o', PROXY, '-o', 'ClearAllForwardings=yes',
               '-o', 'ServerAliveInterval=10', '-o', 'ServerAliveCountMax=2',
               '-tt' if shell else '-T', 'tester@127.0.0.1']
        if shell:
            return run(cmd, env=env).returncode
        data = bytes(range(256)) * 1024
        # The server reports UNKNOWN for the two non-socket endpoints.
        check = ('test "$(id -un)" = tester && test "$(id -u)" != 0 && '
                 'test "$SSH_CONNECTION" = "UNKNOWN 65535 UNKNOWN 65535" && '
                 'rotate-usb-check device && cat')
        result = run([*cmd, check], input=data, capture_output=True, timeout=60, env=env)
        if result.returncode or result.stdout != b'PASS USB device\n'+data:
            raise remote.Failure('USB session or transfer failed')
        print('PASS authenticated USB serial round trip (262144 bytes)')
        return 0


def main():
    if sys.argv[1:] == ['--proxy']:
        # OpenSSH also hangs up its proxy on exit. Finish on pipe EOF so
        # the last disconnect packet and terminal restoration can complete.
        signal.signal(signal.SIGHUP, signal.SIG_IGN)
        try:
            proxy(os.environ.get('SERIAL_PORT',''))
            return 0
        except (OSError, ValueError, termios.error, subprocess.SubprocessError, plistlib.InvalidFileException):
            print('USB transport unavailable',file=sys.stderr)
            return 1
    import remote
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('--port', required=True)
    cli.add_argument('--known-hosts', type=Path, required=True)
    cli.add_argument('--identity', type=Path, required=True)
    cli.add_argument('--shell', action='store_true', help='open a tester terminal instead of the binary check')
    args = cli.parse_args()
    try:
        return session(args.port, args.known_hosts, args.identity, args.shell)
    except (OSError, ValueError, remote.Failure, subprocess.SubprocessError):
        print('USB session failed. Check the Linux port, enrollment and verified host key.',file=sys.stderr)
        return 1


if __name__ == '__main__':
    sys.exit(main())
