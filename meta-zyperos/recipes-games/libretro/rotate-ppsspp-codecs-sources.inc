# Release gitlinks in parent-first order. See quality/psp-sources.tsv.
SRC_URI += "https://codeload.github.com/hrydgard/ppsspp-ffmpeg/tar.gz/1e3b4965632f60b1d85360261d1b9dd45444bc71;downloadfilename=libretro-ppsspp-ffmpeg-1e3b4965632f60b1d85360261d1b9dd45444bc71.tar.gz;name=ppsspp-ffmpeg"
SRC_URI[ppsspp-ffmpeg.sha256sum] = "61b67072116fce28a64cfe82c1789af513f3c6de6712124646ad047b86be4b69"
S = "${WORKDIR}/ppsspp-ffmpeg-1e3b4965632f60b1d85360261d1b9dd45444bc71"
SRC_URI += "https://codeload.github.com/FFmpeg/gas-preprocessor/tar.gz/cbe88474ec196370161032a3863ec65050f70ba4;downloadfilename=libretro-ppsspp-ffmpeg-gas-preprocessor-cbe88474ec196370161032a3863ec65050f70ba4.tar.gz;name=ppsspp-ffmpeg-gas-preprocessor"
SRC_URI[ppsspp-ffmpeg-gas-preprocessor.sha256sum] = "21be073c30ad4ab1622ee4c122d6246da1cd1d72b3a9852583b42d6efff84f88"
CORE_TREES += "gas-preprocessor-cbe88474ec196370161032a3863ec65050f70ba4:gas-preprocessor"

require rotate-core-trees.inc
