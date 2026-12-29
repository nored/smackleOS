#!/usr/bin/env python3
"""Read one RGSD report from an explicitly selected USB serial port."""
import argparse
import os
import re
import select
import sys
import termios
import time
import tty

COMMANDS = ("ping", "status", "buttons")


def exchange(fd, command, timeout=6):
    if command not in COMMANDS:
        raise ValueError("unsupported diagnostic request")
    limit = time.monotonic() + timeout
    request = ("\n" + command + "\n").encode()
    termios.tcflush(fd, termios.TCIFLUSH)
    if os.write(fd, request) != len(request):
        raise OSError("short serial write")
    buf = bytearray()
    while len(buf) < 32768:
        left = limit - time.monotonic()
        if left <= 0 or not select.select([fd], [], [], left)[0]:
            raise TimeoutError("no complete RGSD/1 reply")
        part = os.read(fd, 1024)
        if not part:
            raise OSError("USB disconnected")
        buf.extend(part)
        if any(c != 10 and not 32 <= c < 127 for c in part):
            raise ValueError("invalid serial data")
        if buf.endswith(b"\nEND\n"):
            lines = buf.decode("ascii").splitlines()
            if lines[0] != "RGSD/1" or "END" in lines[:-1]:
                raise ValueError("unexpected serial peer")
            rows = lines[1:-1]
            if command == "ping" and rows:
                raise ValueError("bad ping response")
            if command == "status" and not any(s.startswith("kernel ") for s in rows):
                raise ValueError("missing kernel result")
            if command == "buttons" and not any(s.startswith("buttons ") for s in rows):
                raise ValueError("missing button result")
            return rows
    raise ValueError("oversize diagnostic reply")


def query(port, command):
    fd = os.open(port, os.O_RDWR | os.O_NONBLOCK | os.O_NOCTTY | os.O_NOFOLLOW)
    try:
        attrs = termios.tcgetattr(fd)
        try:
            tty.setraw(fd)
            exchange(fd, "ping")
            return [] if command == "ping" else exchange(fd, command)
        finally:
            termios.tcsetattr(fd, termios.TCSANOW, attrs)
    finally:
        os.close(fd)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("port", help="/dev/cu.usbmodem… or /dev/ttyACM…")
    parser.add_argument("command", choices=COMMANDS, default="status", nargs="?")
    args = parser.parse_args()
    if not re.fullmatch(r"/dev/(?:cu\.usbmodem[\w.-]+|ttyACM\d+)", args.port):
        parser.error("select an explicit USB CDC ACM port")
    try:
        result = query(args.port, args.command)
    except (OSError, ValueError, termios.error) as error:
        sys.exit(str(error))
    print("RGSD/1", *result, sep="\n")


if __name__ == "__main__":
    main()
