# smackleOS mk/build-small-cores.sh
CORE_ID = "snes9x"
LICENSE = "LicenseRef-snes9x-noncommercial"
LIC_FILES_CHKSUM = "file://${WORKDIR}/snes9x.notice;md5=3e1445ec93e58a72bcf209ff1b5dedaf"
NO_GENERIC_LICENSE[LicenseRef-snes9x-noncommercial] = "LICENSE"
CORE_REPO = "libretro/snes9x"
SRCREV = "204ea1c0b851f960cbf223075eb1c25641cb483c"
SRC_URI[sha256sum] = "506b07a775401f9357258fdae0fb0638a6e0f82093657d294aa51c046dcee67c"
CORE_SUBDIR = "libretro"
CORE_MAKE = "platform=unix GIT_VERSION=204ea1c"
CORE_LICENSES = "LICENSE"
LIC_FILES_CHKSUM:append = " file://LICENSE;md5=6691f801143624b98c1f074d27d27ba7"
require rotate-small.inc
