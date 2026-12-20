"""Draws the two 16x16 sprites of borderless clear glass (issue #1282).

Original art: 1.12 has no borderless glass, so there is no NOTICE.md row to write. The clear block
and the 16 stained colors share one pattern. The stained sprite is the same pattern at the opacity
of bordered stained clear glass, because a tint over the clear sprite would hardly show.

Three options were drawn for review. Option A ships; pass another letter and a folder to draw that one:

Usage: python3 scripts/generate_borderless_glass_texture.py [A|B|C] [output folder]
"""
import math
import sys
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/forgeweave/textures/block"
SIZE = 16

# B: (x, y, length) of each diagonal glint. They wrap around the edges, so none marks a block border.
GLINTS = [(2, 5, 3), (9, 1, 2), (13, 9, 3), (6, 12, 2), (15, 15, 2)]


def glints() -> dict:
    return {((x + i) % SIZE, (y - i) % SIZE): 1 for x, y, length in GLINTS for i in range(length)}


def frost(x: int, y: int) -> int:
    """-1, 0 or 1 from a few whole-period waves, so the mottling runs on across the edges."""
    turn = 2 * math.pi / SIZE
    wave = (math.sin(turn * (3 * x + 2 * y)) + math.sin(turn * (2 * x - 5 * y) + 1.3)
            + math.sin(turn * (5 * x + 4 * y) + 4.1))
    return 1 if wave > 0.9 else -1 if wave < -0.9 else 0


def draw(option: str, rgb: tuple, base: dict, step: dict) -> Image.Image:
    lit = glints()
    img = Image.new("RGBA", (SIZE, SIZE))
    for y in range(SIZE):
        for x in range(SIZE):
            level = {"A": 0, "B": lit.get((x, y), 0), "C": frost(x, y)}[option]
            img.putpixel((x, y), (*rgb, base[option] + level * step[option]))
    return img


def main() -> None:
    option = sys.argv[1] if len(sys.argv) > 1 else "A"
    out = Path(sys.argv[2]) if len(sys.argv) > 2 else OUT
    out.mkdir(parents=True, exist_ok=True)
    draw(option, (226, 243, 248), {"A": 26, "B": 14, "C": 62}, {"A": 0, "B": 52, "C": 12}) \
        .save(out / "borderless_clear_glass.png")
    # 234 grey at alpha 130 is the body of the bordered stained sprite.
    draw(option, (234, 234, 234), {"A": 130, "B": 122, "C": 166}, {"A": 0, "B": 44, "C": 12}) \
        .save(out / "borderless_clear_stained_glass.png")


if __name__ == "__main__":
    main()
