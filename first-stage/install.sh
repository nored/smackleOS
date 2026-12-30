#!/bin/sh
# Start the installer on macOS and Linux.
cd "$(dirname "$0")" || exit 1
if ! command -v python3 >/dev/null; then
    echo "Python 3 is missing. Install it and start this again."
    exit 1
fi
if [ "$(uname)" = Linux ] && [ "$(id -u)" != 0 ]; then
    echo "Access to the USB port needs your password."
    exec sudo python3 flash.py "$@"
fi
exec python3 flash.py "$@"
