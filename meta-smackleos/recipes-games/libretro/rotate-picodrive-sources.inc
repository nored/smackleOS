# The ARM64 build uses FAME instead of the ARM32 Cyclone generator.
SRC_URI += "https://codeload.github.com/irixxxx/libchdr/tar.gz/e62ac5995b1c7ef65ece35293914843b8ee57d49;downloadfilename=libretro-picodrive-pico-cd-libchdr-e62ac5995b1c7ef65ece35293914843b8ee57d49.tar.gz;name=picodrive-pico-cd-libchdr"
SRC_URI[picodrive-pico-cd-libchdr.sha256sum] = "59b99005d3d6317a0d1e45e1c4abf0e551070dbf32c8fdc66ed5b4ae6d8ea702"
CORE_TREES += "libchdr-e62ac5995b1c7ef65ece35293914843b8ee57d49:pico/cd/libchdr"
SRC_URI += "https://codeload.github.com/digital-sound-antiques/emu2413/tar.gz/a2dfc20ff507e4fd075cd325620bcea655e2c1f7;downloadfilename=libretro-picodrive-pico-sound-emu2413-a2dfc20ff507e4fd075cd325620bcea655e2c1f7.tar.gz;name=picodrive-pico-sound-emu2413"
SRC_URI[picodrive-pico-sound-emu2413.sha256sum] = "bd816079cfbf13c56a260c095d6b8e260c2f877e5b13f50d4e570b96e8b92830"
CORE_TREES += "emu2413-a2dfc20ff507e4fd075cd325620bcea655e2c1f7:pico/sound/emu2413"
SRC_URI += "https://codeload.github.com/mackron/dr_libs/tar.gz/dd762b861ecadf5ddd5fb03e9ca1db6707b54fbb;downloadfilename=libretro-picodrive-platform-common-dr-libs-dd762b861ecadf5ddd5fb03e9ca1db6707b54fbb.tar.gz;name=picodrive-platform-common-dr-libs"
SRC_URI[picodrive-platform-common-dr-libs.sha256sum] = "8f0be8a4aa27cd4ddaba41acbb845b1641964f2cc2f5a5f7b4b72f73368c1c12"
CORE_TREES += "dr_libs-dd762b861ecadf5ddd5fb03e9ca1db6707b54fbb:platform/common/dr_libs"
SRC_URI += "https://codeload.github.com/irixxxx/libpicofe/tar.gz/9ed5822606dd7ff20a782a882e8fd611cb53ba88;downloadfilename=libretro-picodrive-platform-libpicofe-9ed5822606dd7ff20a782a882e8fd611cb53ba88.tar.gz;name=picodrive-platform-libpicofe"
SRC_URI[picodrive-platform-libpicofe.sha256sum] = "458519aaa70916528e593f1f052aa45f704670fba094b409478a8197e6f076a7"
CORE_TREES += "libpicofe-9ed5822606dd7ff20a782a882e8fd611cb53ba88:platform/libpicofe"
require rotate-core-trees.inc
