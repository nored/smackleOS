---
name: contribute-to-rotate-linux
description: Work on smackleOS, the Yocto system for the Anbernic RG Rotate (Unisoc T618, UMS512). Use for kernel, device tree, power, sleep, sound, input, the menu, Diatom or emulator changes in this repository, for hardware tests on the handheld, and for preparing a pull request.
---

# Contributing to smackleOS

This file is for AI coding tools and for the people using them. Read it before
changing code or touching a handheld.

## Limits

- [README.md](../../README.md) explains how to build the image. Never claim that
  you built or booted an image if you did not.
- Hardware tests need a handheld that runs this system. [The install
  skill](../install/SKILL.md) explains how to install it.
- Never add vendor firmware, game files, console BIOS files, private keys,
  Wi-Fi passwords or device serial numbers.

## Repository layout

| Path | Contents |
| --- | --- |
| `meta-rotate/recipes-kernel/linux` | Kernel recipe and patches, including the device tree |
| `meta-rotate/recipes-bsp` | First stage loader and U-Boot |
| `meta-rotate/recipes-core/rotate/files` | Services for power, sleep, USB, storage and updates |
| `meta-rotate/recipes-connectivity` | Wi-Fi, Bluetooth and SSH |
| `meta-smackleos/recipes-games/smackleos` | smackleOS and Diatom patches, port helpers |
| `meta-smackleos/recipes-games/libretro` | Emulator cores |
| `meta-distro` | Distro settings, initramfs, image and its checks |
| `sources` | Submodules with the pinned upstream sources. Do not edit them |
| `tools` | Scripts used by the build |
| `bench` | Test tools for a handheld with root access |

## Kernel changes

1. Create the kernel tree. It downloads the pinned kernel and puts each patch
   of the recipe in its own commit on the branch `rotate`.

   ```sh
   skills/contribute/kernel-tree ../rotate-kernel
   cd ../rotate-kernel && git reset --hard rotate
   ```

   Use a case-sensitive file system. Linux has files whose names differ only
   in case, so a checkout on a default macOS or Windows disk is incomplete.
2. Read the whole driver on the path you change, and the patches that already
   touch it. `git log -p rotate -- FILE` shows them.
3. Compile what you changed for arm64. The base configuration is
   `ums512_defconfig`. The recipe changes it in `do_configure`.
4. Export the change with `git diff` as
   `meta-rotate/recipes-kernel/linux/files/rotate-SUBJECT.patch`. Start the file with
   a `Subject:` line, the reason for the change and an `Upstream-Status:` line.
   Name the source commit and its author if you adapted someone's work.
5. Add the file to the end of `SRC_URI` in `linux-rotate_7.1.bb`. The order there
   is the order in which patches are applied.
6. Run `kernel-tree` again with a new directory. It stops at the first patch
   that does not apply.

`do_compile` in the same recipe checks the finished device tree. If you change a
pin, supply or address, update the matching check.

## Changes to smackleOS, Diatom and other programs

The recipe pins the upstream commit and lists the patches in order. Apply them to
that commit before you write a new one. `patchdir=` marks patches for a second
source tree. Keep the upstream copyright lines and [NOTICE](../../NOTICE). The
ZyperOS name, logo and mascot are trademarks and must not be used for new
branding.

The source keeps the names that ZyperOS uses, and so do the patches in
`meta-smackleos/recipes-games/smackleos/files`. The build renames everything
after the patches with `meta-smackleos/files/rename-upstream.py`. New files of
this project use the smackleOS names from the start.

To move to a newer ZyperOS version:

1. Change the commit in `inputs` and in the recipes, and the sums in
   `inputs.sha256`.
2. Fix the patches that no longer apply.
3. Run `rename-upstream.py --patches FILE...` once on all patches for other projects that
   you copy from `mk/patches` of ZyperOS.
4. If the rename stops, read the lines it names. They hold a number that depends
   on the length of the name. Add them to `LENGTHS` or `TEXTS` in the script.

## Hardware rules

These mistakes can leave the handheld unable to start or make it hang.

- Never write to the internal eMMC. The first stage loads the secure firmware
  from it, and the vendor firmware and the unit's calibration are there. Do not
  run `first-stage/flash.py` unless the person who owns the handheld asked for
  it and has a verified backup.
- Before writing an SD card, show the person the target disk and its size, and
  wait for a yes.
- Do not clear bits `0x1e0000` of the always-on register EB1 during suspend. It
  hangs the handheld until Power is held down.
- Do not read display controller registers while the panel is off, or registers
  of a block whose power domain is off. The bus hangs.
- Do not unbind the `sprd-marlin3` Wi-Fi and Bluetooth driver. The system freezes.

The last two come from the
[base618 notes for this chip](https://github.com/thwonp/base618/blob/main/AGENTS.md),
which list more of them.

## Behaviour to preserve

- A closed handheld does nothing. Only opening it wakes it.
- Wi-Fi stays off until the user turns it on.
- SSH and other debug access are off in the image. The image contains no keys.
- Sleep turns Wi-Fi and Bluetooth off, and wake restores only what was on.
- A sleeping game continues where it stopped.

## Access to a handheld

1. Put a public SSH key on the games partition as `Developer/NAME.pub`.
2. In About, hold L2 and R2 for 5 seconds and turn on Developer Mode.
3. Connect by SSH as `tester` over Wi-Fi or the USB network.

`tester` has no root rights. The tools in `bench` need a root login, which has to
be set up on the card first.

## Deep sleep checks

A successful suspend does not prove deep sleep. Read the counters of the power
management unit at `0x327e0000` before and after. In debugfs they are in
`regmap/dummy-syscon@0x00000000327e0000/registers`. Each must rise by one per
suspend.

| Offset | Counter |
| --- | --- |
| `0x758` | CPU cluster |
| `0x770` | Main system, deep |
| `0x784` | Memory, deep |
| `0x788` | Main system, light |

`bench/deepcount LABEL SECONDS ROUNDS` does this with timed suspends. Run it after
every change to the kernel, the loader or a driver that holds a clock.

Measure current with the cable out. Use `charge_now` of the `sc27xx-fgu` battery
gauge before and after, not the percentage. Sleep at least 150 seconds, because
the gauge counts in steps of several microampere-hours. With both radios off the
reference value is about 3.5 mA. Leaving Wi-Fi on costs about 18 mA more. The
menu's Auto Off can switch an idle handheld off after a test.

## Pull requests

- One subject per pull request.
- Say what changed, why, and what you tested. List what you did not test.
- Give measured values with the method. Do not estimate them.
- Keep existing SPDX lines and add one to each new source file.
- Do not add co-author or "generated by" lines for AI tools.
- Leave out chat logs, plans and status notes.

Good places to start are reports from a second handheld, sleep current over a
whole night, and a script that copies the vendor firmware from the user's own
handheld, so that the image does not have to contain it.
