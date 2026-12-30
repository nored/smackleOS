---
name: install-smackleos
description: Install smackleOS on an Anbernic RG Rotate together with its owner. Flash the first stage loader over USB, write the SD card, check the first start, put the original loader back. Use when someone wants to install, set up, flash, update the card or undo smackleOS, or when a card does not start.
---

# Installing smackleOS

You guide a person who may never have flashed anything. You prepare and check,
they press the keys. Explain each step in one or two plain sentences before it
happens, in their language, and wait for their answer.

## Tell them first

- It works only on the **Anbernic RG Rotate**. Ask which handheld they have. Stop
  at any other model.
- It is for education and research, as is, without any warranty. The loader is
  written to the internal storage. If that goes wrong, the handheld can be
  unable to start until the original is written back.
- The SD card is erased completely. Ask what is on it and whether they have a
  copy.
- Android stays on the handheld and starts when no card is in it.
- The installer has written the loader and the original on one real handheld,
  from a Mac. The Windows and Linux versions have only been tested with a
  simulated one.

Go on only after a clear yes.

## What they need

- The handheld, charged, and its USB data cable
- An SD card of 8 GB or more and a card reader
- A computer with macOS, Windows on x86-64 or Linux on x86-64. macOS and Linux
  also need Python 3.9 or newer. Check with `python3 --version`

## Rules for you

- Never type `WRITE`, the disk name or a password for them, and never pipe an
  answer into the installer or `write-card.py`. They run these commands in their
  own terminal. Tell them exactly what to enter.
- Never write to the card with `dd` or another tool if `write-card.py` refuses it.
  Find out why.
- Never write the SD image to the handheld's internal storage, and never write
  any internal partition by hand.
- Use only files from the release that match `SHA256SUMS`.
- Never call a step done before its success message is there. Quote it.
- After an error, read the whole message, look below and explain it. Do not try
  the same thing again and again.
- Do not delete the folder `backup`. It is the way back.

## Step 1: Download

Make a new folder, for example `smackleos` in Downloads. Download all of these
from the [latest release](https://github.com/nored/smackleOS/releases/latest):
`SHA256SUMS`, `smackleos-1.1-first-stage.zip`, `smackleos-1.1-sd.img.xz`, and on macOS
and Linux also `write-card.py`.

Compare the checksums:

| System | Command in that folder |
| --- | --- |
| macOS | `shasum -a 256 smackleos-* write-card.py` |
| Linux | `sha256sum smackleos-* write-card.py` |
| Windows | `Get-FileHash smackleos-*` in PowerShell |

Each value has to match its line in `SHA256SUMS`.

## Step 2: First stage loader

Needed once per handheld. Skip it if smackleOS already ran on this handheld.

1. Unpack `smackleos-1.1-first-stage.zip` completely and read its `README.txt`.
2. Windows only, once: install the WinUSB driver with Zadig as `README.txt`
   describes. Check that they selected USB ID `1782 4D00` before they click.
3. They start the installer: `sh install.sh` in a terminal in the unpacked folder,
   or a double click on `install.bat` on Windows. Linux asks for their password.
4. They choose `1`. When it says CONNECT THE HANDHELD NOW, they
   1. unplug the handheld and hold Power until it is off,
   2. slide the screen open,
   3. hold Home/Back and plug in the cable.

   The handheld is then in download mode. Its screen stays completely black.
   Tell them this before they connect, so that they do not think it is broken or
   press Power. The installer says HANDHELD FOUND when the connection works. It
   has to be waiting before they connect, because download mode ends quickly on
   its own.
5. It saves the original loader in the folder `backup`. Have them unplug the
   handheld and copy that folder to a second place.
6. They type `WRITE` and connect the handheld the same way once more. The cable
   stays in until the installer has finished.

Success: `DONE AND VERIFIED`. If it says that the backup already holds the
smackleOS loader, this handheld is ready and nothing was written.

## Step 3: SD card

The card goes into the computer, not into the handheld.

### macOS and Linux

```sh
python3 write-card.py list
sudo python3 write-card.py write DISK smackleos-1.1-sd.img.xz
```

[write-card.py](write-card.py) is next to this file and in the release. Put it into
the download folder. It shows only removable cards.

1. Run `list` yourself and show them the result.
2. Ask them to confirm the card by its size and contents. If more than one is
   listed, have them unplug the others.
3. They run the `write` command. It checks the download, shows the card and asks
   for its name.

Success: `CARD WRITTEN AND VERIFIED`.

### Windows

Use [Raspberry Pi Imager](https://github.com/raspberrypi/rpi-imager/releases).
They choose Use custom as the operating system, then the file
`smackleos-1.1-sd.img.xz`, then their card. No extra settings are applied. Imager
checks the card after writing. Windows may offer to format the card afterwards.
They must decline.

## Step 4: First start

1. Unplug the USB cable. With the cable in, the handheld shows the charging
   screen first, and Power has to be held for two seconds.
2. Switch the handheld off, put in the card and switch it on.
3. Smackle the dachshund appears, then the menu. The first start also creates the
   games partition on the rest of the card.

Ask what they see. Do not assume that it worked.

After the first start the card has a drive called `SMACKLEOS` that Windows, macOS
and Linux can read. Games go into the folders in `Roms`, BIOS files into `Bios`. The
handheld has to be switched off before the card is taken out. The image contains no
games. Do not help to find copies of games they do not own.

Wi-Fi is off until they switch it on in the menu.

Pokémon games also appear on a PokeDaisy shelf on the home screen, shortly after
the next start. The [README](../../README.md#pokedaisy) describes it.

## If something goes wrong

| What they see | What to do |
| --- | --- |
| The installer keeps waiting for the handheld | Another USB data cable, a port directly on the computer, screen open. Home/Back has to be held before the cable goes in |
| The USB port cannot be opened | Windows: the WinUSB driver is missing. Linux: start it with `sh install.sh` so that it can ask for the password |
| `no complete and repeatable read` | Nothing was written if this was step 1 of the installer. Unplug, switch off, start again |
| `NOT VERIFIED` or `VERIFY FAILED` | Do not switch the handheld on. Start the installer again from the same folder and choose the same option |
| Android starts with the card in | The loader is not installed, or the card is not seated. Check the card first, then step 2 |
| "No system found" with a sad Smackle | The loader works, the card does not. Write the card again |
| Black screen with the card in | Hold Power until it is off, take the card out and start again. If Android starts, write the card again |
| Nothing starts, with or without a card | Put the original back, see below |

## Putting the original back

From the same unpacked folder, with its `backup` folder, they start the installer
and choose `2`. It uses the USB download mode of the chip, which does not depend on
the loader. Never use a backup from another handheld.

If this does not help, collect the full output of the installer and open an
[issue](https://github.com/nored/smackleOS/issues). Remove personal data such as
user names in paths first.
