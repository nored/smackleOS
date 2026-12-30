# smackleOS mk/fetch-vendor.sh
CORE_ID = "mednafen_pce_fast"
LICENSE = "GPL-2.0-only & BSD-3-Clause & MIT & Zlib"
LIC_FILES_CHKSUM = "file://${WORKDIR}/mednafen_pce_fast.notice;md5=a0ffc061ec71bd571123b63b816e3d5e"
CORE_REFERENCE_SHA256 = "861204b008dfadc76109cce72c26b275ba584657473dddf19fe646e562cd8d0e"
CORE_REPO = "libretro/beetle-pce-fast-libretro"
SRCREV = "bebe2b13a840fbfd45cb501f5cd0efe01bdb1735"
SRC_URI[sha256sum] = "509ce18c6d1191fdea45ce45d2f1224de6b3cd15a8acd53a8816a8ac6a191e35"
CORE_LICENSES = "COPYING mednafen/tremor/COPYING deps/libchdr/LICENSE.txt deps/lzma-19.00/LICENSE deps/zstd/LICENSE MIT-NOTICES"
LIC_FILES_CHKSUM:append = " file://COPYING;md5=6e233eda45c807aa29aeaa6d94bc48a2 file://mednafen/tremor/COPYING;md5=db1b7a668b2a6f47b2af88fb008ad555 file://deps/libchdr/LICENSE.txt;md5=bbefe6d56c3df4080ce1f8e0541c2b34 file://deps/lzma-19.00/LICENSE;md5=3d1ec3e25748dcd6bbe8f0fb938a4fcf file://deps/zstd/LICENSE;md5=0822a32f7acdbe013606746641746ee8 file://MIT-NOTICES;md5=d1eb5f767fb5f4c620d53df0713a1dfd"
CORE_OPTIONS = "HAVE_CHD=1 SYSTEM_ZLIB=1"
require rotate-rebuilt.inc
