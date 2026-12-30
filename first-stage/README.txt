smackleOS first stage loader for the Anbernic RG Rotate (T618)

For education and research, as is, without any warranty. You use it at your
own risk. A wrong write can leave the handheld unable to start. Use it only on
an Anbernic RG Rotate.

The smackleOS card starts only after you have installed this loader once.
Without a card, the handheld starts Android as before.


INSTALL

1. Charge the handheld. Unpack this zip file completely. macOS and Linux need
   Python 3.9 or newer. Windows needs nothing, Python is in the zip file.
2. Start the installer.
     Windows   double-click install.bat, after the driver step below
     macOS     open Terminal, type "sh " with a space, drag install.sh
               into the window and press Enter
     Linux     open a terminal in this folder and run: sh install.sh
3. Choose 1 and follow the steps. The installer first saves the original
   loader in the folder "backup". Then you unplug the handheld, type WRITE and
   connect it once more.
4. Wait for "DONE AND VERIFIED".

Keep a copy of the folder "backup" on another disk. It is the way back. Use a
freshly unpacked folder for every other handheld.


WINDOWS DRIVER, ONCE

1. Download Zadig from https://zadig.akeo.ie and start it.
2. Choose Options, List All Devices.
3. Switch the handheld off, slide the screen open, hold Home/Back (the button
   between the sticks) and plug in the USB cable.
4. Select the device with the USB ID 1782 4D00, choose WinUSB and install it.
   Do not change any other device.
5. Unplug the handheld.


PUT THE ORIGINAL BACK

Start the installer from the same folder and choose 2. This also works when the
handheld does not start any more, because it uses the USB download mode of the
chip.


IF SOMETHING STOPS

Unplug the handheld, hold Volume Down and Power until it is off, and start the
installer again. It keeps using the backup it already made.


TESTED

The loader runs on one handheld. The write was done there from a Mac with an
earlier version of this tool. This version has been tested with a simulated
handheld on Windows, macOS and Linux.


SOURCES

rotate-spl.img   https://github.com/nored/smackleOS, from
                 https://github.com/beebono/ums512_spl (GPL-2.0-or-later)
parts/fdl*.bin   Download loaders of the Anbernic V1.44 firmware. They run in
                 memory only and are not installed. No license is known.
parts/spd_dump*  https://github.com/TomKing062/spreadtrum_flash
                 Windows and Linux files from https://github.com/beebono/distribution
                 macOS file built by first-stage/build-macos in the smackleOS code
libusb           https://github.com/libusb/libusb (LGPL-2.1-or-later)
python/          https://www.python.org, license in python/LICENSE.txt
