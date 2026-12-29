Hard at work!

# Rotate Linux

[![ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/C0S52DDZKB)

A Linux system for the Anbernic RG Rotate (Unisoc T618, UMS512), built with
Yocto. It boots from an SD card and leaves Android on the internal storage.
The menu is a modified ZyperOS. This project is independent of ZyperOS and
Anbernic, and neither supports it.

An SD image has been built and runs on one handheld. There is no public image
yet. The build needs vendor firmware for the audio processor, the radios and
the power controller. Its redistribution rights are unconfirmed, so it is not
in this repository.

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
| Nintendo | FCEUmm, Snes9x, Snes9x 2010, Gambatte, [mGBA](https://github.com/mgba-emu/mgba), gpSP, ParaLLEl N64, Mupen64Plus-Next, [DSperate](https://github.com/beebono/DSperate), Beetle VB, PokeMini, Game & Watch |
| Sega | Genesis Plus GX, PicoDrive, YabaSanshiro, [Flycast](https://github.com/flyinghead/flycast) |
| Sony | PCSX ReARMed, [PPSSPP](https://github.com/hrydgard/ppsspp) |
| Arcade & SNK | FinalBurn Neo, MAME 2003-Plus, NeoCD, Beetle NGP |
| Atari, NEC & others | Stella 2014, ProSystem, a5200, Handy, Beetle PCE Fast, Beetle SuperGrafx, Beetle WonderSwan, blueMSX, Opera, [Gearcoleco](https://github.com/drhelius/Gearcoleco), vecx |
| Engines & fantasy consoles | [ScummVM](https://github.com/scummvm/scummvm), PrBoom, [FAKE-08](https://github.com/jtothebell/fake-08), [TIC-80](https://github.com/nesbox/TIC-80), [FreeJ2ME-Plus](https://github.com/TASEmulators/freej2me-plus), [OpenBOR](https://github.com/DCurrent/openbor) |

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

The build is not reproducible from this repository alone yet. `prepare`,
`inputs` and `run` need helper scripts, pinned source trees and vendor firmware
that are not included.

The BitBake target is `rotate-image`, the machine is `rg-rotate` and the distro
is `rotate`. BitBake runs in a Docker container without network access.

## Contributing

Pull requests are welcome. If you work with an AI tool, point it at
[skills/contribute/SKILL.md](skills/contribute/SKILL.md). It explains the
layout, how to change the kernel, the hardware rules and the deep sleep checks.

## Layers

| Layer | Contents |
| --- | --- |
| meta-rotate | Machine, first stage loader, U-Boot, kernel, device tree, Mesa, init and services |
| meta-zyperos | SDL, ZyperOS, Diatom, the emulators and the port helpers |
| meta-distro | Distro settings, initramfs, root filesystem, image checks and the SD card image |

The image contains no games, no console BIOS files and no music.

## SD card and internal storage

A card image starts only on a handheld that already has the matching first
stage loader. Never write the SD image to the internal storage. There is no
installer for it, and a wrong write can leave the handheld unable to start.
