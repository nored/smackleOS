SUMMARY = "All primary and alternate Diatom cores"
LICENSE = "MIT"
PACKAGE_ARCH = "${MACHINE_ARCH}"
inherit packagegroup
RDEPENDS:${PN} = " \
    rotate-core-check \
    rotate-small-check \
    rotate-ds-check \
    libretro-a5200 \
    libretro-bluemsx \
    libretro-dsperate \
    libretro-fake08 \
    libretro-fbneo \
    libretro-fceumm \
    libretro-flycast2021 \
    libretro-freej2me-plus \
    libretro-gambatte \
    libretro-gearcoleco \
    libretro-genesis-plus-gx \
    libretro-gpsp \
    libretro-gw \
    libretro-handy \
    libretro-mame2003-plus \
    libretro-mednafen-ngp \
    libretro-mednafen-pce-fast \
    libretro-mednafen-supergrafx \
    libretro-mednafen-vb \
    libretro-mednafen-wswan \
    libretro-mgba \
    libretro-mupen64plus-next \
    libretro-neocd \
    libretro-opera \
    libretro-parallel-n64 \
    libretro-pcsx-rearmed \
    libretro-picodrive \
    libretro-pokedaisy-ds \
    libretro-pokedaisy-gba \
    libretro-pokedaisy-gbc \
    libretro-pokemini \
    libretro-ppsspp \
    libretro-prboom \
    libretro-prosystem \
    libretro-scummvm \
    libretro-snes9x \
    libretro-snes9x2010 \
    libretro-stella2014 \
    libretro-tic80 \
    libretro-vecx \
    libretro-yabasanshiro \
    "
