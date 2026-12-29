#!/usr/bin/env python3
"""Ask the CM4 test image for a report. Adds the cm4 request to diagnostic/usb.py."""
from pathlib import Path
import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]/"diagnostic"))
import usb
usb.COMMANDS += ("cm4",)
if __name__ == "__main__":
    usb.main()
