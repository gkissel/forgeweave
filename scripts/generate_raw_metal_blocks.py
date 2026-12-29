#!/usr/bin/env python3
"""Draws the raw storage blocks of cobalt and ardite (issue #1709), our own art.

Each block is a 16x16 map of shades, 0 the darkest, lit from the upper left. Cobalt is a heap of round
nuggets and ardite a stack of flat slabs, in the colours of the raw cobalt and raw ardite items. The
edges meet, so walls have no seam. No other texture is read.

Usage: python3 scripts/generate_raw_metal_blocks.py
Requires Pillow.
"""
from pathlib import Path

from PIL import Image

BLOCK_DIR = Path(__file__).resolve().parent.parent / "src/main/resources/assets/forgeweave/textures/block"

# Block name: (shades from darkest to lightest, map).
BLOCKS = {
    "raw_cobalt_block": ("003f97 004ab2 005ee2 1372f7 4c96fb 8ebdff", """
1111014432244332
0142143322143321
0122033221032221
1110112210012110
4321543101110014
3221433214321554
3210332102211443
2210121015111433
2101110154431322
1011421554332121
1113220444322110
4312101433221015
3211111332211044
2201432122110133
1113321111001112
0012211441115431"""),
    "raw_ardite_block": ("5e3300 7f4400 91540e b67428 c6945a f7c58b ffe4c5", """
4552311165551444
3321106544445234
3110654444431233
1544544433313111
4332534331100055
3332111110054453
3221233335344433
1110344444523421
0006444443123110
4464443331311544
4253443310333544
3214331135442144
3331110344444311
1113334544333100
3334442144331350
5114333311113445"""),
}


def draw(shades: str, rows: str) -> Image.Image:
    colors = [(*bytes.fromhex(shade), 255) for shade in shades.split()]
    lines = rows.split()
    if len(lines) != 16 or any(len(line) != 16 for line in lines):
        raise ValueError("a block map must be 16x16")
    image = Image.new("RGBA", (16, 16))
    for y, line in enumerate(lines):
        for x, shade in enumerate(line):
            image.putpixel((x, y), colors[int(shade)])
    return image


def main() -> None:
    for name, (shades, rows) in BLOCKS.items():
        draw(shades, rows).save(BLOCK_DIR / f"{name}.png")
        print(f"wrote {name}")


if __name__ == "__main__":
    main()
