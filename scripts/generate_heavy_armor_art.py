#!/usr/bin/env python3
"""Generates the heavy armor set's own art: item icons and worn sheets.

The heavy set drew the plate set's files until the maintainer asked for a look of its own, on the
item and on the player. Every pixel here is original Forgeweave art, so nothing carries a NOTICE.md
row, nothing lives under a `derived/` folder and nothing goes in the Legacy pack.

Three layers per piece, one for each part, tinted at render time by that part's `Material.color`:

* maille: the mail curtain at the neck, waist, elbow and knee, plus the dark behind the visor
* plating: the body of the piece
* plate: the large plate, drawn as the reinforcement riveted on top (cross, pauldrons, belt, cops)

The icons are drawn as one composite grid each, where the character says both which layer owns the
pixel and how light it is, so two layers never hide each other. All of it is pure grey on the tool
sprites' five-step ramp, lit from the top left, because a tint multiplies the grey underneath.

The worn sheets are the vanilla 64x32 armor layout. Sheet 1 also feeds the extra boxes that
`HeavyArmorModel` adds, from the hat area and the gaps around it, which every vanilla armor trim
leaves blank. `BOXES` mirrors that class; `HeavyArmorArtTest` fails if the two disagree.

Usage: python3 scripts/generate_heavy_armor_art.py
Requires Pillow (`pip install pillow`).
"""
from pathlib import Path

from PIL import Image

TEXTURES = Path(__file__).resolve().parent.parent / "src/main/resources/assets/forgeweave/textures"

# The five greys every tool sprite uses. The first two steps are both outline: the grids keep them
# apart only to say which side of a plate the light is on.
RAMP = (68, 68, 160, 196, 219, 251)
# Which layer a character belongs to, and its grey. "0" is the dark behind a visor or breath hole.
PIXELS = {
    **{char: ("plating", grey) for char, grey in zip("abcdef", RAMP)},
    **{char: ("plate", grey) for char, grey in zip("123456", RAMP)},
    **{char: ("maille", grey) for char, grey in zip("ABCDEF", RAMP)},
    "0": ("maille", 68),
}
LAYERS = ("maille", "plating", "plate")

ICONS = {
    "helmet": """
......1331......
....aa2631aa....
...bff2631eca...
..bffe2631eeca..
..bfee2631eeda..
..246666555431..
..100002600001..
..bfee2631eeda..
..bfee2631eeda..
..be0e2631e0da..
..bfee2631eeda..
..be0e2631e0da..
..bcdd2531ddca..
...aab2431baa...
...AEDAEDAEDA...
....AA.AA.AA....
""",
    "chestplate": """
.1221......1221.
126652....125531
1655431..1255431
2654431221344431
1544312552134331
1243bfeefcdc3321
1122bfeefcdc2211
.121bfeefcdc121.
.AE1bfeefcdc1EA.
.AD.bfeefcdb.DA.
..A.bfeefcdc.A..
...1655543331...
...1111111111...
..bfeddcbfedca..
..bedccabedcca..
..aaaaaaaaaaaa..
""",
    "leggings": """
................
..122222222221..
..265566554431..
..124444444321..
.1265feedcc2431.
.2655feaadc2541.
.2654fe..dc2441.
.1244ed..dc2431.
.1122ca..ca1211.
.126641..125541.
.265542..265431.
.124421..124421.
..bfeda..bfeda..
..bfeda..bfeda..
..aaaaa..aaaaa..
................
""",
    "boots": """
................
.122221..122221.
.266551..265541.
.124431..124431.
..bfeca..bfeca..
..bfeda..bfeda..
..bfeda..bfeda..
..acdca..acdca..
..AEDCA..AEDCA..
.abfeda..abfeda.
1224eda..abe4421
2665431..1365541
2554431..1355431
1111111..1111111
................
................
""",
}

# The broken plating: "x" knocks a pixel out, a letter re-shades it, "." keeps the intact one.
BROKEN = {
    "helmet": """
................
..........xx....
..........axx...
...........axx..
...a........ax..
................
................
....a.......ax..
...a.......axx..
............xx..
...........axx..
............ax..
................
...xx...........
................
................
""",
    "chestplate": """
................
................
................
................
................
.......xa.......
......axxa......
......xxxa......
.....axxa..a....
....a.xa..a.....
....xa...axx....
................
................
................
................
................
""",
    "leggings": """
................
................
................
................
.....xa...a.....
.....xxx........
......x...a.....
.........ax.....
.....a...xx.....
................
................
................
..xxa......ax...
..xx.a....axx...
..xxa......xx...
................
""",
    "boots": """
................
................
................
................
..xx.......ax...
..axa.....axx...
...a.......xx...
....a......ax...
................
.xxa......a.....
....xa...xxa....
................
................
................
................
................
""",
}


def rows(grid: str) -> list[str]:
    lines = grid.strip("\n").split("\n")
    assert len(lines) == 16 and all(len(line) == 16 for line in lines), grid
    return lines


def icon_layers(piece: str) -> dict[str, Image.Image]:
    images = {layer: Image.new("RGBA", (16, 16)) for layer in LAYERS}
    for y, line in enumerate(rows(ICONS[piece])):
        for x, char in enumerate(line):
            if char != ".":
                layer, grey = PIXELS[char]
                images[layer].putpixel((x, y), (grey, grey, grey, 255))
    broken = images["plating"].copy()
    for y, line in enumerate(rows(BROKEN[piece])):
        for x, char in enumerate(line):
            if char == "." or not broken.getpixel((x, y))[3]:
                continue
            grey = 0 if char == "x" else PIXELS[char][1]
            broken.putpixel((x, y), (0, 0, 0, 0) if char == "x" else (grey, grey, grey, 255))
    return {**images, "plating_broken": broken}


# The boxes HeavyArmorModel adds: sheet, texture offset, size and the layer that paints them.
BOXES = {
    "crest": (1, 32, 2, 2, 2, 8, "plate"),
    "slab": (1, 29, 1, 8, 5, 1, "plating"),
    "bevor": (1, 36, 13, 6, 4, 1, "plating"),
    "pauldron": (1, 42, 0, 5, 4, 6, "plate"),
    "cuff": (1, 48, 10, 4, 2, 4, "plate"),
    "greave": (1, 53, 0, 4, 5, 1, "plating"),
    "knee": (2, 32, 0, 4, 3, 2, "plate"),
    "tasset": (2, 44, 0, 1, 5, 4, "plate"),
}


class Sheet:
    """One worn sheet: an image per layer, painted a face at a time."""

    def __init__(self) -> None:
        self.images = {layer: Image.new("RGBA", (64, 32)) for layer in LAYERS}

    def dot(self, layer: str, x: int, y: int, grey: int) -> None:
        self.images[layer].putpixel((x, y), (grey, grey, grey, 255))

    def clear(self, x: int, y: int) -> None:
        for image in self.images.values():
            image.putpixel((x, y), (0, 0, 0, 0))

    def plate(self, layer: str, x: int, y: int, w: int, h: int, dim: int = 0) -> None:
        """A bevelled plate: lit along the top and left, shaded right and bottom.

        There is no outline grey. A dark edge on every plate turns to noise once a dozen of them
        meet on a body, where the geometry already separates them.
        """
        for j in range(h):
            for i in range(w):
                level = 4 if j * 2 < h else 3
                if i == w - 1 or (j == h - 1 and h > 1):
                    level = 2
                elif i == 0 or j == 0:
                    level = 5 if j <= h // 2 else 4
                self.dot(layer, x + i, y + j, RAMP[max(2, level - dim)])

    def mail(self, x: int, y: int, w: int, h: int) -> None:
        """Upright ribs of mail, darker along the bottom edge of a strip taller than one pixel."""
        for j in range(h):
            for i in range(w):
                rib = 2 if i % 2 else 3
                self.dot("maille", x + i, y + j, RAMP[rib - 1 if j and j == h - 1 else rib])


def box_faces(u: int, v: int, w: int, h: int, d: int) -> list[tuple[int, int, int, int, int]]:
    """Vanilla's box unwrap as (x, y, width, height, dim): right, front, left, back, top."""
    return [(u, v + d, d, h, 1), (u + d + w, v + d, d, h, 1), (u + 2 * d + w, v + d, w, h, 1),
            (u + d, v, w, d, 0), (u + d, v + d, w, h, 0)]


def paint_boxes(sheet: Sheet, index: int) -> None:
    for name, (number, u, v, w, h, d, layer) in BOXES.items():
        if number != index:
            continue
        for face, (x, y, fw, fh, dim) in enumerate(box_faces(u, v, w, h, d)):
            # A plate set flat against the armor hides its back, so that area stays free for others.
            if face == 2 and name in ("slab", "bevor", "greave"):
                continue
            sheet.plate(layer, x, y, fw, fh, dim)


def sheet_one() -> Sheet:
    """Helmet, chestplate and boots."""
    sheet = Sheet()
    # Helmet: a closed helm. Crown, then four walls with a mail curtain along the bottom.
    sheet.plate("plating", 8, 0, 8, 8)
    for x in (0, 16, 24):
        sheet.plate("plating", x, 8, 8, 7, 0 if x == 24 else 1)
        sheet.mail(x, 15, 8, 1)
        sheet.plate("plate", x, 10, 8, 2, 1)
    sheet.plate("plating", 8, 8, 8, 8)
    for x in range(8, 16):
        sheet.dot("plating", x, 11, RAMP[0])
        sheet.dot("plating", x, 13, RAMP[1])
        if x in (9, 10, 13, 14):
            sheet.clear(x, 12)  # the eye slit, open so the wearer's eyes show
    for x in (9, 14):
        sheet.dot("plating", x, 15, RAMP[0])
    for y in range(8, 16):
        sheet.dot("plate", 11, y, RAMP[5])
        sheet.dot("plate", 12, y, RAMP[2])
        sheet.dot("plate", 27, y, RAMP[4])
        sheet.dot("plate", 28, y, RAMP[2])
    for y in range(8):
        sheet.dot("plate", 11, y, RAMP[4])
        sheet.dot("plate", 12, y, RAMP[2])

    # Chestplate: plated front and back, mail under the arms and below the belt.
    sheet.plate("plating", 20, 16, 8, 4)
    for x in (16, 28):
        sheet.mail(x, 20, 4, 12)
        sheet.plate("plating", x, 21, 4, 3, 1)
        sheet.plate("plating", x, 24, 4, 3, 1)
    sheet.plate("plating", 20, 20, 8, 8)
    sheet.plate("plating", 32, 20, 8, 4)
    sheet.plate("plating", 32, 24, 8, 4)
    for y in range(20, 28):
        sheet.dot("plating", 23, y, RAMP[5])
        sheet.dot("plating", 24, y, RAMP[2])
    for x, w in ((16, 4), (20, 8), (28, 4), (32, 8)):
        sheet.plate("plate", x, 28, w, 2)
        sheet.mail(x, 30, w, 2)
    sheet.dot("plate", 23, 28, RAMP[0])
    sheet.dot("plate", 24, 28, RAMP[0])

    # Arms: plated over the shoulder, mail at the elbow, a full gauntlet below.
    sheet.plate("plate", 44, 16, 4, 4)
    sheet.plate("plating", 48, 16, 4, 4, 2)
    for x in range(40, 56, 4):
        dim = 0 if x == 44 else 1
        sheet.plate("plating", x, 20, 4, 4, dim)
        sheet.mail(x, 24, 4, 2)
        sheet.plate("plate", x, 26, 4, 2, dim)
        sheet.plate("plating", x, 28, 4, 4, dim)

    # Boots: a plated shin down to the sole, mail showing above the top edge.
    sheet.plate("plating", 8, 16, 4, 4, 2)
    for x in range(0, 16, 4):
        dim = 0 if x == 4 else 1
        sheet.mail(x, 24, 4, 1)
        sheet.plate("plating", x, 25, 4, 3, dim)
        sheet.plate("plating", x, 28, 4, 2, dim)
        sheet.plate("plate", x, 30, 4, 2, dim)

    paint_boxes(sheet, 1)
    # A rim of the large plate around the breastplate slab and the bevor, over the same boxes.
    for x in range(30, 38):
        sheet.dot("plate", x, 2, RAMP[4])
    for y in range(3, 7):
        sheet.dot("plate", 30, y, RAMP[4])
        sheet.dot("plate", 37, y, RAMP[2])
    for y in range(3, 7):
        sheet.dot("plating", 33, y, RAMP[5])  # the same keel the icon has
        sheet.dot("plating", 34, y, RAMP[2])
    for x in (38, 41):
        for y in (15, 17):
            sheet.dot("plating", x, y, RAMP[0])  # breath holes
    for y in range(14, 18):
        sheet.dot("plate", 39, y, RAMP[4])  # the helmet's cross carries on down the bevor
        sheet.dot("plate", 40, y, RAMP[2])
    # A dark line along the pauldron's lower edge parts it from the plate below.
    for x in range(42, 64):
        sheet.dot("plate", x, 9, RAMP[0])
    return sheet


def sheet_two() -> Sheet:
    """Leggings: a belt on the body, plated thighs and shins, mail behind the knee."""
    sheet = Sheet()
    for x, w in ((16, 4), (20, 8), (28, 4), (32, 8)):
        sheet.mail(x, 26, w, 1)
        sheet.plate("plate", x, 27, w, 2)
        sheet.plate("plating", x, 29, w, 3)
    for x in range(0, 16, 4):
        dim = 0 if x == 4 else 1
        sheet.plate("plating", x, 20, 4, 3, dim)
        sheet.plate("plating", x, 23, 4, 2, dim)
        sheet.mail(x, 25, 4, 2)
        sheet.plate("plating", x, 27, 4, 4, dim)
        sheet.mail(x, 31, 4, 1)
    paint_boxes(sheet, 2)
    return sheet


def main() -> None:
    icons = TEXTURES / "tools"
    worn = TEXTURES / "entity/equipment"
    written = 0
    for piece in ICONS:
        for layer, image in icon_layers(piece).items():
            image.save(icons / f"heavy_{piece}_{layer}.png")
            written += 1
    for folder, sheet in (("humanoid", sheet_one()), ("humanoid_leggings", sheet_two())):
        for layer, image in sheet.images.items():
            image.save(worn / folder / f"heavy_{layer}.png")
            written += 1
    print(f"wrote {written} files")


if __name__ == "__main__":
    main()
