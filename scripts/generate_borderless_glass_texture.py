"""Draws the 16x16 sprites of the two borderless clear glass families (issue #1282).

Original art: 1.12 has no borderless glass, so there is no NOTICE.md row to write. The plain family
is one even tint. The glinting family adds a few faint diagonal glints.

Each family has three sprites: the clear block, the block its 16 stained colors share, and the icon
of the clear block. The stained one has the opacity of bordered stained clear glass, because a tint
over the clear sprite would hardly show. The icon is a stronger aqua, because the clear sprite
disappears in an inventory slot.

Usage: python3 scripts/generate_borderless_glass_texture.py
"""
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/forgeweave/textures"
SIZE = 16

# (x, y, length) of each diagonal glint. They wrap around the edges, so none marks a block border.
GLINTS = [(2, 5, 3), (9, 1, 2), (13, 9, 3), (6, 12, 2), (15, 15, 2)]

CLEAR = (226, 243, 248)
STAINED = (234, 234, 234)
ICON = (150, 230, 245, 150)
ICON_GLINT = (255, 255, 255, 255)


def draw(path: str, body: tuple, glint: tuple = None) -> None:
    img = Image.new("RGBA", (SIZE, SIZE), body)
    if glint:
        for x, y, length in GLINTS:
            for i in range(length):
                img.putpixel(((x + i) % SIZE, (y - i) % SIZE), glint)
    img.save(OUT / path)


def main() -> None:
    draw("block/borderless_clear_glass.png", (*CLEAR, 26))
    draw("block/borderless_clear_stained_glass.png", (*STAINED, 130))
    draw("item/borderless_clear_glass.png", ICON)
    draw("block/glinting_borderless_clear_glass.png", (*CLEAR, 14), (*CLEAR, 66))
    draw("block/glinting_borderless_clear_stained_glass.png", (*STAINED, 122), (*STAINED, 166))
    draw("item/glinting_borderless_clear_glass.png", ICON, ICON_GLINT)


if __name__ == "__main__":
    main()
