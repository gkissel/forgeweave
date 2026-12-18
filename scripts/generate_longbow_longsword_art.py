#!/usr/bin/env python3
"""Draws the longbow's and the longsword's art: tool layers, draw stages, broken layers, modifier
overlays and the `hand_guard` part icon.

Both tools used to read as another weapon at inventory size, the longbow as the shortbow and the
longsword as the katana. The longbow is now a recurve that runs corner to corner with a wrapped
grip; the longsword has a fullered blade, a wide straight crossguard with block ends, and a
two-handed grip.

Everything here is original Forgeweave art and needs no NOTICE.md row. It lands on the paths the
Tinkers'-derived files had (see CLAUDE.md, "Derived texture organization"); those files now live in
the Legacy pack, where `derive_bow_draw_art.py`, `derive_broken_art.py` and
`derive_modifier_overlays.py` keep them.

Layers are greyscale because the game multiplies them by the part's material colour. Overlays are
drawn in their own colours and never tinted.

Usage: python3 scripts/generate_longbow_longsword_art.py, then the pattern, cast, clay cast and
material finish generators.
"""
from PIL import Image

from sprite_sets import DEFAULT_TEXTURES

# The shared grey ramp: outline, deep shadow, shadow, midtone, highlight. Light comes from the top left.
GREY = {"#": 68, "1": 160, "2": 196, "3": 219, "4": 251}

Cell = tuple[int, int]
Overlay = dict[str, list[Cell]]

LONGSWORD_HANDLE = """
................
................
................
................
................
................
................
................
................
.....#4.........
....#1#.........
...#4#..........
..#1#...........
..4#............
................
................
"""

LONGSWORD_HEAD = """
..............##
.............#4#
............#43#
...........#413#
..........#413#.
.........#413#..
........#413#...
.......#413#....
........13#.....
.........#......
................
................
................
................
................
................
"""

LONGSWORD_HEAD_BROKEN = """
................
................
................
................
................
.........#......
........#4#.....
.......#41#.....
........13#.....
.........#......
................
................
................
................
................
................
"""

# The crossguard and the pommel.
LONGSWORD_BINDING = """
................
................
................
................
................
..###...........
..#44#..........
..#344#.........
...##43#........
.....#33#.......
......#32##.....
.......#221#....
.##.....#11#....
#43#.....###....
#32#............
.##.............
"""

# The loose part: the same guard and pommel, moved together and centred on the canvas.
HAND_GUARD = """
................
................
................
...###..........
...#44#.........
...#344#........
....##43#.......
......#33#......
...##..#32##....
..#43#..#221#...
..#32#...#11#...
...##.....###...
................
................
................
................
"""

LONGSWORD_OVERLAYS: dict[str, Overlay] = {
    # Blade.
    "diamond": {"1e9c8c": [(8, 8), (9, 7)], "3fe0cb": [(10, 6), (11, 5)], "a8fff2": [(12, 4), (13, 3)]},
    "sharpness": {"cdbfae": [(8, 7), (9, 6), (10, 5)], "f6f1ea": [(11, 4), (12, 3), (13, 2), (14, 1)]},
    "silky": {"b8861f": [(9, 8), (10, 7)], "f2d25c": [(11, 6), (12, 5)], "fff0a8": [(13, 4), (14, 3)]},
    "fiery": {"8c2a04": [(7, 7), (8, 6), (10, 8), (11, 7)], "e0660f": [(8, 7), (9, 8), (9, 6), (10, 7)],
              "ffc53a": [(8, 8), (9, 7)], "fff0a0": [(10, 6)]},
    "beheading": {"2f1a52": [(14, 0), (15, 0), (13, 1), (15, 1), (12, 2), (15, 2), (11, 3), (15, 3)],
                  "8a58d6": [(14, 2), (12, 3), (14, 3), (13, 3)], "c9a2ff": [(14, 1), (13, 2)]},
    "necrotic": {"161616": [(11, 4), (11, 5), (9, 6), (9, 7)], "3c3c3c": [(12, 4), (10, 5), (10, 6)]},
    "bane_of_arthropods": {"4a0d1e": [(9, 5), (10, 4), (12, 6), (13, 5)], "8f2439": [(10, 5), (12, 5)],
                           "c65268": [(11, 4), (11, 5)]},
    "webbed": {"e8e6e2": [(8, 6), (9, 6), (10, 6), (11, 6), (12, 6)], "c9c5bf": [(10, 5), (10, 4), (10, 7), (9, 8)]},
    # Guard.
    "emerald": {"0c6b2c": [(5, 8), (7, 9)], "35d06a": [(6, 9)], "b6ffcf": [(6, 8)]},
    "reinforced": {"34244f": [(4, 8), (6, 7)], "7a55b5": [(4, 7), (5, 8)], "b08cf0": [(5, 7)]},
    "smite": {"8a6a1e": [(2, 5), (3, 5), (4, 5), (2, 6), (2, 7)], "e8c75a": [(4, 6), (3, 7), (4, 7)],
              "fff3bf": [(3, 6)]},
    "knockback": {"3d3d3d": [(11, 11), (11, 12), (9, 13), (10, 13), (11, 13)],
                  "6b6b6b": [(9, 11), (10, 12)], "9c9c9c": [(8, 10)], "a5793b": [(8, 11), (9, 12)],
                  "5c3d18": [(10, 11)]},
    "haste": {"5a0606": [(7, 11), (9, 10)], "c31212": [(8, 11)], "ff3b30": [(7, 10), (8, 10)]},
    "shulking": {"4d2850": [(5, 6), (9, 11)], "a881ac": [(4, 6), (8, 11)]},
    # Grip and pommel.
    "mending_moss": {"1f5d17": [(4, 10), (5, 11)], "4caa2c": [(5, 10), (4, 11)], "c8ea5e": [(3, 11)]},
    "soulbound": {"6f93a0": [(2, 12), (4, 12)], "bfe6d8": [(3, 13)], "f2fff8": [(3, 12)]},
    "luck": {"163c8c": [(2, 14)], "2f62cf": [(2, 13), (1, 14)], "8fb0ff": [(1, 13)]},
    "glowing": {"fff6b0": [(0, 13), (3, 14), (2, 15)], "fffde6": [(1, 12), (0, 14)]},
}

# The bow is symmetric across the arrow's line, so only the lower limb and the lower half of the
# string are written out; mirrored() swaps x and y for the other half. Limbs run from grip to tip.
# Stages 0 and 1 share a limb: the string moves first, the limbs bend from stage 2 (ToolArt#drawLayer).
LIMB = {
    0: [(4, 8), (4, 9), (4, 10), (4, 11), (3, 12), (2, 13), (1, 14), (0, 14)],
    2: [(4, 8), (4, 9), (4, 10), (4, 11), (4, 12), (3, 13), (2, 14), (1, 15)],
    3: [(4, 8), (4, 9), (4, 10), (4, 11), (5, 12), (5, 13), (4, 14), (3, 15)],
}
LIMB_SHADES = "23444334"

# The middle pixel of each stage is where ToolArt#ammoPosition puts the arrow's nock.
STRING = {
    0: [(4, 13), (5, 12), (6, 11), (7, 10), (8, 9)],
    1: [(4, 13), (5, 12), (6, 12), (7, 11), (8, 11), (9, 10), (10, 10)],
    2: [(4, 14), (5, 14), (6, 13), (7, 13), (8, 12), (9, 12), (10, 11)],
    3: [(6, 14), (7, 14), (8, 13), (9, 13), (10, 12), (11, 12)],
}
STRING_BROKEN = [(4, 13), (5, 12), (6, 12), (7, 13), (13, 4), (12, 5), (12, 6), (13, 7), (13, 8)]

# Wrapped in bands, and one pixel thicker than the limbs, so it shows with any material.
GRIP = {(5, 6): "4", (6, 5): "4", (6, 6): "1", (4, 7): "1", (7, 4): "1",
        (5, 7): "3", (7, 5): "3", (4, 8): "4", (8, 4): "4"}


def mirrored(cells: list[Cell]) -> list[Cell]:
    return list(dict.fromkeys(cells + [(y, x) for x, y in cells]))


def longbow_overlays(stage: int) -> dict[str, Overlay]:
    """Every longbow overlay at one draw stage. The fixed ones sit on the grip and on the root of the
    limbs, which no stage moves; the rest follow the limb or the string."""
    limb, string = LIMB[stage if stage > 1 else 0], STRING[stage]
    return {
        "emerald": {"0c6b2c": [(6, 5), (6, 7)], "35d06a": [(6, 6)], "b6ffcf": [(5, 6)]},
        "diamond": {"1e9c8c": mirrored([(4, 11)]), "3fe0cb": mirrored([(4, 10)]), "a8fff2": mirrored([(4, 9)])},
        "reinforced": {"34244f": mirrored([(5, 7)]), "7a55b5": mirrored([(4, 8)]), "b08cf0": mirrored([(4, 7)])},
        "knockback": {"3d3d3d": mirrored([(4, 6)]), "a5793b": [(5, 5)], "9c9c9c": mirrored([(5, 6)])},
        "smite": {"8a6a1e": mirrored([(3, 10), (5, 10)]), "e8c75a": mirrored([(4, 10)])},
        "beheading": {"2f1a52": mirrored([(3, 8), (3, 9)]), "8a58d6": mirrored([(4, 8), (5, 9)]),
                      "c9a2ff": mirrored([(4, 9)])},
        "necrotic": {"161616": mirrored([(3, 10), (5, 10)]), "3c3c3c": mirrored([(4, 10), (4, 9)])},
        "mending_moss": {"1f5d17": [(5, 8), (3, 8)], "4caa2c": [(4, 8), (5, 7)], "c8ea5e": [(4, 7)]},
        "soulbound": {"6f93a0": mirrored([(6, 7)]), "bfe6d8": mirrored([(5, 7)]), "f2fff8": [(6, 6)]},
        "bane_of_arthropods": {"4a0d1e": [limb[4]], "8f2439": [limb[3]], "c65268": [limb[2]]},
        "fiery": {"8c2a04": mirrored([limb[1]]), "e0660f": mirrored([limb[2], limb[5]]),
                  "ffc53a": mirrored(limb[3:5])},
        "haste": {"c31212": mirrored(string[:1]), "ff3b30": mirrored(string[1:3])},
        "sharpness": {"cdbfae": mirrored([limb[5]]), "f6f1ea": mirrored(limb[6:])},
        "shulking": {"4d2850": mirrored([limb[5]]), "a881ac": mirrored([limb[4]])},
        "silky": {"b8861f": mirrored(limb[1:6:2]), "fff0a8": mirrored(limb[2:6:2])},
        "webbed": {"e8e6e2": mirrored([limb[3], (limb[3][0] + 1, limb[3][1]), (limb[4][0] - 1, limb[4][1])]),
                   "c9c5bf": mirrored([limb[1], (limb[1][0] + 1, limb[1][1])])},
        "glowing": {"fff6b0": mirrored(string[::2]), "fffde6": mirrored(string[1::2])},
    }


# The overlays ModifierArt#STAGED_OVERLAYS lists for the longbow.
STAGED = {
    1: ("haste", "glowing"),
    2: ("bane_of_arthropods", "fiery", "haste", "sharpness", "shulking", "silky", "webbed", "glowing"),
    3: ("bane_of_arthropods", "fiery", "haste", "sharpness", "shulking", "silky", "webbed", "glowing"),
}


def paint(cells: dict[Cell, tuple[int, int, int, int]]) -> Image.Image:
    image = Image.new("RGBA", (16, 16))
    for cell, colour in cells.items():
        image.putpixel(cell, colour)
    return image


def grid(rows: str) -> Image.Image:
    lines = rows.strip("\n").split("\n")
    assert len(lines) == 16 and all(len(line) == 16 for line in lines), "a sprite is 16x16"
    return paint({(x, y): (GREY[key],) * 3 + (255,)
                  for y, line in enumerate(lines) for x, key in enumerate(line) if key != "."})


def outlined(fill: dict[Cell, str]) -> Image.Image:
    """`fill` with a one-pixel outline around it."""
    edge = {(x + dx, y + dy): "#" for x, y in fill for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))
            if 0 <= x + dx < 16 and 0 <= y + dy < 16}
    return paint({cell: (GREY[key],) * 3 + (255,) for cell, key in (edge | fill).items()})


def string_layer(cells: list[Cell]) -> Image.Image:
    return paint({cell: (GREY["2"],) * 3 + (255,) for cell in cells})


def overlay(pixels: Overlay) -> Image.Image:
    return paint({cell: (*bytes.fromhex(colour), 255) for colour, cells in pixels.items() for cell in cells})


def flattened(*layers: Image.Image) -> Image.Image:
    image = Image.new("RGBA", (16, 16))
    for layer in layers:
        image.alpha_composite(layer)
    return image


def check_on_tool(name: str, art: Image.Image, tool: Image.Image) -> None:
    floating = [(x, y) for y in range(16) for x in range(16)
                if art.getpixel((x, y))[3] and not tool.getpixel((x, y))[3]]
    if floating:
        raise ValueError(f"{name} floats off the tool at {floating}")


def longsword() -> dict[str, Image.Image]:
    layers = {"longsword_handle": grid(LONGSWORD_HANDLE), "longsword_head": grid(LONGSWORD_HEAD),
              "longsword_binding": grid(LONGSWORD_BINDING)}
    tool = flattened(*layers.values())
    mods = {f"mods/longsword_{modifier}": overlay(pixels) for modifier, pixels in LONGSWORD_OVERLAYS.items()}
    for name, art in mods.items():
        check_on_tool(name, art, tool)
    return layers | mods | {"longsword_head_broken": grid(LONGSWORD_HEAD_BROKEN)}


def longbow() -> dict[str, Image.Image]:
    sprites = {"longbow_binding": outlined(GRIP), "longbow_string_broken": string_layer(STRING_BROKEN)}
    for stage in range(4):
        suffix = f"_draw{stage}" if stage else ""
        limb = outlined(dict(zip(LIMB[stage if stage > 1 else 0], LIMB_SHADES)))
        upper = limb.transpose(Image.Transpose.TRANSPOSE)
        string = string_layer(mirrored(STRING[stage]))
        sprites[f"longbow_string{suffix}"] = string
        if stage != 1:
            sprites |= {f"longbow_limb{suffix}": upper, f"longbow_limb2{suffix}": limb}
        tool = flattened(upper, limb, sprites["longbow_binding"], string)
        for modifier, pixels in longbow_overlays(stage).items():
            art = overlay(pixels)
            # An overlay with no art for this stage keeps its undrawn one, so that has to fit too.
            staged = not stage or modifier in STAGED[stage]
            check_on_tool(f"longbow_{modifier} at stage {stage}", art if staged
                          else sprites[f"mods/longbow_{modifier}"], tool)
            if staged:
                sprites[f"mods/longbow_{modifier}{suffix}"] = art
    return sprites


def main() -> None:
    sprites = {f"derived/tools/{name}": art for name, art in (longsword() | longbow()).items()}
    sprites["derived/item/hand_guard"] = grid(HAND_GUARD)
    for name, art in sprites.items():
        art.save(DEFAULT_TEXTURES / f"{name}.png")
    print(f"wrote {len(sprites)} sprites")


if __name__ == "__main__":
    main()
