#!/usr/bin/env python3
"""PokeDaisy's shelf on the home: a daisy in a pot, drawn by this script on a
32-cell grid, each cell 8 pixels of the 256 one. Two poses, 400 ms each: its
head upright, then leaning a cell to the right.

    pokedaisy-icon.py OUT_DIR    writes POKEDAISY.png (the first pose, the two
                                 poses' moving part under it) and
                                 POKEDAISY-still.png
Original work: shapes from code, no source image. Prints the moving part."""
import math
import sys
from pathlib import Path

from PIL import Image, ImageChops

N, CELL = 32, 8
INK = (28, 26, 36, 255)
PETAL, PETAL_DARK = (250, 246, 236, 255), (206, 200, 214, 255)
EYE, EYE_LIGHT = (240, 176, 44, 255), (255, 214, 92, 255)
STEM, LEAF = (62, 140, 74, 255), (104, 184, 92, 255)
POT, POT_LIGHT, POT_DARK = (196, 98, 62, 255), (226, 134, 92, 255), (150, 70, 46, 255)


def rect(g, x0, y0, x1, y1, color):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            g[y][x] = color


def outline(g):
    edge = [(x, y) for y in range(N) for x in range(N) if g[y][x] is None and any(
        0 <= x + i < N and 0 <= y + j < N and g[y + j][x + i] not in (None, INK)
        for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1)))]
    for x, y in edge:
        g[y][x] = INK


def pose(lean):
    g = [[None] * N for _ in range(N)]
    cx, cy = 15.5 + lean, 10
    rect(g, 15, 17, 16, 24, STEM)
    if lean:
        rect(g, 16, 17, 17, 19, STEM)
        rect(g, 15, 17, 15, 19, None)
    for x, y in ((11, 20), (12, 20), (12, 21), (13, 21), (14, 21), (13, 22), (14, 22),
                 (19, 18), (20, 18), (18, 19), (19, 19), (17, 20), (18, 20)):
        g[y][x] = LEAF
    for k in range(8):
        a = k * math.pi / 4
        px, py = cx + 5.4 * math.cos(a), cy + 5.4 * math.sin(a)
        for y in range(N):
            for x in range(N):
                d = math.hypot(x - px, y - py)
                if d < 2.5:
                    g[y][x] = PETAL if y < py + 1.2 else PETAL_DARK
    for y in range(N):
        for x in range(N):
            d = math.hypot(x - cx, y - cy)
            if d < 3.2:
                g[y][x] = EYE_LIGHT if y < cy - .5 and d < 2.4 else EYE
            elif d < 4.1:
                g[y][x] = INK
    rect(g, 9, 24, 22, 25, POT_LIGHT)
    rect(g, 10, 26, 21, 29, POT)
    rect(g, 10, 26, 21, 26, POT_DARK)
    outline(g)
    img = Image.new('RGBA', (N, N), (0, 0, 0, 0))
    for y in range(N):
        for x in range(N):
            if g[y][x]:
                img.putpixel((x, y), g[y][x])
    return img.resize((N * CELL, N * CELL), Image.NEAREST)


def main():
    out = Path(sys.argv[1])
    a, b = pose(0), pose(1)
    box = ImageChops.difference(a.convert('RGBa'), b.convert('RGBa')).getbbox()
    x, y, w, h = box[0], box[1], box[2] - box[0], box[3] - box[1]
    atlas = Image.new('RGBA', (max(256, 2 * w), 256 + h), (0, 0, 0, 0))
    atlas.paste(a, (0, 0))
    for i, p in enumerate((a, b)):
        atlas.paste(p.crop(box), (i * w, 256))
    atlas.save(out / 'POKEDAISY.png', optimize=True)
    a.resize((128, 128), Image.NEAREST).save(out / 'POKEDAISY-still.png', optimize=True)
    print(f'{x}, {y}, {w}, {h}', atlas.size)


if __name__ == '__main__':
    main()
