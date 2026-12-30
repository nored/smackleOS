# Include after the upstream libretro Makefile. EXTERNAL_ZLIB omits the
# bundled objects, but its include directory would still hide sysroot zlib.
INCFLAGS := $(filter-out -I$(FBNEO_LIB_DIR)/zlib,$(INCFLAGS))
