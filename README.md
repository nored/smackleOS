Hard at work!

# smackleOS

![Smackle the dachshund on a mountain meadow](.github/images/smackleos.png)

[![ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/C0S52DDZKB)

Smackle, the dachshund, is the mascot of smackleOS. If you like the project, you
can support it on [Ko-fi](https://ko-fi.com/C0S52DDZKB).

A Linux system for the Anbernic RG Rotate (Unisoc T618, UMS512), built with
Yocto. It boots from an SD card and leaves Android on the internal storage.
The menu is a fork of [ZyperOS](https://github.com/tarikbc/ZyperOS). This
project is independent of ZyperOS and Anbernic, and neither supports it.

This is a project for education and research. Everything here, the code, the
image and the first stage installer, is provided as is, without any warranty.
You use it at your own risk. It runs on one handheld so far.

## Install

You need an Anbernic RG Rotate, an SD card of 8 GB or more and a computer with
macOS, Linux or Windows. The files are in the
[releases](https://github.com/nored/smackleOS/releases).

**New to this?** The [step by step guide](skills/install/SKILL.md) covers every
step, what you should see and what to do when something stops. You can read it
yourself or let an AI tool that runs on your computer guide you. Give it this
sentence:

> Read https://github.com/nored/smackleOS/blob/main/skills/install/SKILL.md and
> help me install smackleOS on my Anbernic RG Rotate, one step at a time.

The tool explains and checks. You confirm every write yourself.

The short version:

1. **First stage loader, once per handheld.** Unpack
   `smackleos-1.1-first-stage.zip` and follow its `README.txt`. The installer
   saves the original loader, checks the copy, writes ours over USB and reads it
   back. It can also put the original back. A wrong write can leave the handheld
   unable to start.
2. **SD card.** Write `smackleos-1.1-sd.img.xz` to the card with
   [Raspberry Pi Imager](https://github.com/raspberrypi/rpi-imager/releases), option Use
   custom, or on macOS and Linux with `write-card.py`, which accepts only
   removable cards and reads back what it wrote. This erases the card.
3. Switch the handheld off, put in the card and switch it on.

Without the card the handheld starts Android. Never write the SD image to the
internal storage. It can leave the handheld unable to start.

The image contains no games, no console BIOS files and no music. It does contain
vendor firmware for the audio processor, the radios and the power controller, and
the installer contains two vendor download loaders. No license for these files is
known. They are not in this repository.

**Updating from an earlier version?** The first stage loader is the same as in
1.0, so only the card has to be written. That erases it. Copy your games and
saves from the drive `SMACKLEOS` to the computer first.

## PokeDaisy

![The PokeDaisy shelf on the home screen](.github/images/pokedaisy-shelf.png)

Put your Pokémon games into the Game Boy, Game Boy Color, Game Boy Advance or DS
folder and a PokeDaisy shelf appears on the home screen. It reads the header
inside each file, so zipped games and ROM hacks are found too. Games started
from this shelf run on [PokeDaisy](https://pokedaisy.com). The same game started
from its console's shelf runs on the core of that shelf.

- **Full screen map.** In Game Boy, Game Boy Color and Game Boy Advance games
  the map continues above and below the picture and fills the square screen.
  The switch is Aspect in the Companion's settings, and Zoom shows more of the
  map. PokeDaisy has to know the game's version. For other games Aspect says N/A.
- **Companion.** X opens it in Game Boy and Game Boy Advance games, L2 in DS
  games. It works with buttons and touch.
- **Quick menu.** Y opens it in Game Boy and Game Boy Advance games. In DS
  games, hold L2.

Saves made inside a game work on both cores. Save states belong to the core that
made them, so save inside the game before you change shelves. To hide the shelf,
open Settings, Display, Home Systems.

## Thank you

**[Tarik Caramanico](https://github.com/tarikbc)** wrote
[ZyperOS](https://github.com/tarikbc/ZyperOS), the menu you see when the
handheld starts, and published it under the GPL. Thank you, Tarik, and thank
you to everyone who contributes to ZyperOS. **[Eric Reinsmidt](https://github.com/ericreinsmidt)**
wrote [TortOS](https://github.com/ericreinsmidt/TortOS),
[plastron](https://github.com/ericreinsmidt/plastron) and
[Diatom](https://github.com/ericreinsmidt/diatom), where ZyperOS started.
Diatom runs the games here too.

Linux runs on this handheld because of these people.

- **[beebono](https://github.com/beebono)** (Noxwell) made the
  [first Linux port to the RG Rotate](https://github.com/beebono/rg-rotate-linux).
  The kernel here is built from beebono's tree.
- **[thwonp](https://github.com/thwonp)** found out how to get this chip into
  deep sleep and wrote it down in [base618](https://github.com/thwonp/base618).
  Many sleep, sound and USB fixes here are adapted from that kernel. The
  DSperate wrapper and the FAKE-08 patches come from
  [plorpOS](https://github.com/thwonp/plorpOS).
- **[crackerjacques](https://github.com/crackerjacques)** brought Armbian to
  the device. Six kernel patches here are theirs.
- **[TheGammaSqueeze](https://github.com/TheGammaSqueeze)** published the first
  stage loader source that beebono's loader is forked from.
- **Otto Pflüger** wrote the ums9230 mainline work that the kernel fork
  started from.
- The **[Armbian](https://github.com/armbian/build)**, **Linux**, **U-Boot**,
  **Mesa** and **[Yocto Project](https://www.yoctoproject.org)** developers.

The games run on other people's emulators. Thank you to the
[libretro](https://github.com/libretro) team and to the authors of every core
in the image.

| Systems | Projects |
| --- | --- |
| Nintendo | FCEUmm, Snes9x, Snes9x 2010, Gambatte, [mGBA](https://github.com/mgba-emu/mgba), gpSP, ParaLLEl N64, Mupen64Plus-Next, [DSperate](https://github.com/beebono/DSperate), Beetle VB, PokeMini, Game & Watch, [PokeDaisy](https://pokedaisy.com) |
| Sega | Genesis Plus GX, PicoDrive, YabaSanshiro, [Flycast](https://github.com/flyinghead/flycast) |
| Sony | PCSX ReARMed, [PPSSPP](https://github.com/hrydgard/ppsspp) |
| Arcade & SNK | FinalBurn Neo, MAME 2003-Plus, NeoCD, Beetle NGP |
| Atari, NEC & others | Stella 2014, ProSystem, a5200, Handy, Beetle PCE Fast, Beetle SuperGrafx, Beetle WonderSwan, blueMSX, Opera, [Gearcoleco](https://github.com/drhelius/Gearcoleco), vecx |
| Engines & fantasy consoles | [ScummVM](https://github.com/scummvm/scummvm), PrBoom, [FAKE-08](https://github.com/jtothebell/fake-08), [TIC-80](https://github.com/nesbox/TIC-80), [FreeJ2ME-Plus](https://github.com/TASEmulators/freej2me-plus), [OpenBOR](https://github.com/DCurrent/openbor) |

Three of the cores, for the Game Boy, the Game Boy Advance and the DS, are
PokeDaisy's:
Based on PokeDaisy by Lidor Itzhari - https://pokedaisy.com

Thank you as well to [ROCKNIX](https://github.com/ROCKNIX/distribution),
whose core versions ZyperOS follows for several systems, to
[PortMaster](https://portmaster.games), [SDL](https://www.libsdl.org),
[Syncthing](https://github.com/syncthing/syncthing) and
[libtelio](https://github.com/NordSecurity/libtelio), and to the font, sound
and library authors named in the
[ZyperOS third-party notices](https://github.com/tarikbc/ZyperOS/blob/main/THIRD-PARTY-LICENSES.md).
If your work is used here and your name is missing, please open an issue.

## Deep sleep

Deep sleep works. Current tests show about 3.5 mA with Wi-Fi and Bluetooth
off, and testing is ongoing.

## Licenses

A file with an SPDX line is under that license. Each patch is under the license
of the project it changes. [NOTICE](NOTICE) holds the ZyperOS notice and the
statement of changes. The recipes name the license of everything they build.
Several emulator cores forbid commercial use.

## Build

You need Git, Docker, Python 3 and curl. The build has only been run on an
Apple Silicon Mac, with Docker running arm64 Linux.

```sh
git clone https://github.com/nored/smackleOS.git
cd smackleOS
./prepare
./run fetch
./run build
```

| Command | What it does |
| --- | --- |
| `./prepare` | Fetches the submodules, packs the pinned sources, downloads the two firmware files without a repository, checks everything against `inputs.sha256` and creates the Docker build host |
| `./run fetch` | Downloads the source archives of all packages |
| `./run build` | Builds without network access |

The card image is `out/release/images/rotate-sd.img`. `ROTATE_JOBS=12 ./run build`
uses 12 parallel jobs instead of 6.

### Sources

| Submodule | Used for |
| --- | --- |
| [poky](https://git.yoctoproject.org/poky), [meta-openembedded](https://github.com/openembedded/meta-openembedded) | Yocto and the base system |
| [linux-mainline-sprd](https://github.com/beebono/linux-mainline-sprd) | Kernel |
| [u-boot-ums512](https://github.com/thwonp/u-boot-ums512) | U-Boot |
| [ums512_spl](https://github.com/beebono/ums512_spl) | First stage loader |
| [rg-rotate-linux](https://github.com/beebono/rg-rotate-linux) | Firmware for audio, Wi-Fi, Bluetooth and GPS |
| [ZyperOS](https://github.com/tarikbc/ZyperOS) | Menu and Diatom |

`pm_sys` (power controller) and `dsp_vbc` (speaker profile) have no repository.
`tools/firmware.py` downloads only their byte ranges from the V1.44 recovery package
that the [GammaOS guide](https://wiki.gammaos.net/install-anbernic-rg-rotate#stock-firmware-optional)
links.

An image you build contains this firmware. Check your rights before you pass it on.

## Contributing

Pull requests are welcome. If you work with an AI tool, point it at
[skills/contribute/SKILL.md](skills/contribute/SKILL.md). It explains the
layout, how to change the kernel, the hardware rules and the deep sleep checks.

## Layers

| Layer | Contents |
| --- | --- |
| meta-rotate | Machine, first stage loader, U-Boot, kernel, device tree, Mesa, init and services |
| meta-smackleos | SDL, ZyperOS, Diatom, the emulators and the port helpers |
| meta-distro | Distro settings, initramfs, root filesystem, image checks and the SD card image |

## First stage package

`first-stage/make-package out/release/images/rotate-spl.img FILE.zip` builds the
installer package on a Mac with the Xcode command line tools. `install.sh
--simulate ok` runs the installer with a simulated handheld.
