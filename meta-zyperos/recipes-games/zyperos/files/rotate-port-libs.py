# SPDX-License-Identifier: MIT
"""Run inside the real port namespace, before starting any downloaded code."""
import ctypes as c
import importlib
import os
import shutil
import sys


def check(rows):
    failures = []
    for row in rows:
        kind, name, package, target = row.rstrip().split("\t")
        if kind == "cmd":
            if not shutil.which(name):
                failures.append("missing command " + name)
        elif kind == "lib":
            try:
                c.CDLL(name, mode=os.RTLD_NOW | os.RTLD_LOCAL)
            except OSError as error:
                failures.append(f"{name} ({package}): {error}")
        elif kind == "python":
            try:
                importlib.import_module(name)
            except (ImportError, OSError) as error:
                failures.append(f"{name} ({package}): {error}")
        else:
            failures.append("unknown row type")
    return failures


def api(library, name, result, *args):
    function = getattr(library, name)
    function.argtypes = args
    function.restype = result
    return function


def collation():
    common = c.CDLL("libicuuc.so.78")
    version = (c.c_uint8 * 4)()
    api(common, "u_getVersion_78", None, c.POINTER(c.c_uint8))(version)
    if tuple(version[:2]) != (78, 3):
        raise RuntimeError("incorrect ICU release")
    i18n = c.CDLL("libicui18n.so.78")
    err = c.POINTER(c.c_int32)
    create = api(i18n, "ucol_open_78", c.c_void_p, c.c_char_p, err)
    compare = api(i18n, "ucol_strcollUTF8_78", c.c_int, c.c_void_p,
                  c.c_char_p, c.c_int32, c.c_char_p, c.c_int32, err)
    close = api(i18n, "ucol_close_78", None, c.c_void_p)
    for locale, order in ((b"de_DE", -1), (b"sv_SE", 1)):
        status = c.c_int32()
        collator = create(locale, c.byref(status))
        if not collator:
            raise RuntimeError("missing ICU locale")
        try:
            if status.value > 0:
                raise RuntimeError("ICU initialization failed")
            status.value = 0
            actual = compare(collator, "ä".encode(), -1, b"z", -1, c.byref(status))
            if status.value > 0 or actual != order:
                raise RuntimeError("ICU locale data mismatch")
        finally:
            close(collator)


def pixel():
    # A two by two software surface never requests display ownership.
    sdl = c.CDLL("libSDL2-2.0.so.0")
    gfx = c.CDLL("libSDL2_gfx-1.0.so.0")
    ptr, integer, mask = c.c_void_p, c.c_int, c.c_uint32
    create = api(sdl, "SDL_CreateRGBSurfaceFrom", ptr, ptr, integer, integer,
                 integer, integer, mask, mask, mask, mask)
    release = api(sdl, "SDL_FreeSurface", None, ptr)
    renderer = api(sdl, "SDL_CreateSoftwareRenderer", ptr, ptr)
    destroy = api(sdl, "SDL_DestroyRenderer", None, ptr)
    present = api(sdl, "SDL_RenderPresent", None, ptr)
    draw = api(gfx, "pixelRGBA", integer, ptr, c.c_int16, c.c_int16,
               c.c_uint8, c.c_uint8, c.c_uint8, c.c_uint8)
    pixels = (mask * 4)()
    surface = create(pixels, 2, 2, 32, 8, 255, 65280, 16711680, 4278190080)
    if not surface:
        raise RuntimeError("SDL2 surface creation failed")
    try:
        canvas = renderer(surface)
        if not canvas:
            raise RuntimeError("SDL2 software renderer unavailable")
        try:
            rc = draw(canvas, 1, 0, 0x11, 0x22, 0x33, 255)
            present(canvas)
            if rc or list(pixels) != [0, 0xff332211, 0, 0]:
                raise RuntimeError("SDL2_gfx pixel mismatch")
        finally:
            destroy(canvas)
    finally:
        release(surface)


if __name__ == "__main__":
    with open("/usr/share/rotate/ports.tsv") as table:
        rows = list(table)
    errors = check(rows)
    if len(rows) != 73:
        errors.append("incomplete ports inventory")
    for err in errors:
        print(err, file=sys.stderr)
    if errors:
        sys.exit(1)
    collation()
    pixel()
    print("PASS port commands, Python modules, runtime libraries, ICU locale data and SDL drawing")
