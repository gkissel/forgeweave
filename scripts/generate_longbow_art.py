#!/usr/bin/env python3
"""Draws the longbow's art: tool layers, draw stages, the broken string and the modifier overlays.

The longbow used to read as the shortbow at inventory size. It is now a horn bow: limbs that bow out
from a wrapped grip and end in tips hooked back the other way.

Everything here is original Forgeweave art and needs no NOTICE.md row. It lands on the paths the
Tinkers'-derived files had (see CLAUDE.md, "Derived texture organization"); those files now live in
the Legacy pack, where `derive_bow_draw_art.py`, `derive_broken_art.py` and
`derive_modifier_overlays.py` keep them.

Layers are greyscale because the game multiplies them by the part's material colour. Overlays are
drawn in their own colours and never tinted.

Usage: python3 scripts/generate_longbow_art.py, then python3 scripts/generate_material_finishes.py.
"""
from PIL import Image

from sprite_sets import DEFAULT_TEXTURES

# The shared grey ramp: outline, deep shadow, shadow, midtone, highlight. Light comes from the top left.
GREY = {"#": 68, "1": 160, "2": 196, "3": 219, "4": 251}

Cell = tuple[int, int]
Overlay = dict[str, list[Cell]]

# The bow is symmetric across the arrow's line, so only the lower limb and the lower half of the
# string are written out; mirrored() swaps x and y for the other half. Limbs run from grip to tip.
# Stages 0 and 1 share a limb: the string moves first, the limbs bend from stage 2 (ToolArt#drawLayer).
LIMB = {
    0: [(3, 8), (2, 9), (2, 10), (2, 11), (3, 12), (3, 13), (2, 14), (1, 14), (0, 13)],
    2: [(3, 8), (2, 9), (2, 10), (3, 11), (4, 12), (4, 13), (3, 14), (2, 14), (1, 13)],
    3: [(3, 8), (3, 9), (3, 10), (4, 11), (5, 12), (5, 13), (4, 14), (3, 14), (2, 13)],
}
LIMB_SHADES = "234443334"

# The middle pixel of each stage is where ToolArt#ammoPosition puts the arrow's nock.
STRING = {
    0: [(5, 13), (6, 12), (7, 11), (8, 10), (9, 9)],
    1: [(5, 13), (6, 12), (7, 11), (8, 11), (9, 10), (10, 10)],
    2: [(5, 14), (6, 13), (7, 13), (8, 12), (9, 12), (10, 11)],
    3: [(6, 14), (7, 14), (8, 13), (9, 13), (10, 12), (11, 12)],
}
STRING_BROKEN = [(5, 13), (6, 12), (7, 12), (8, 13), (13, 5), (12, 6), (12, 7), (13, 8), (13, 9)]

# Wrapped in bands, and one pixel thicker than the limbs, so it shows with any material.
GRIP = {(5, 5): "4", (6, 6): "2", (4, 6): "1", (6, 4): "1", (5, 6): "1", (6, 5): "1",
        (4, 7): "4", (7, 4): "4", (5, 7): "3", (7, 5): "3"}


def mirrored(cells: list[Cell]) -> list[Cell]:
    return list(dict.fromkeys(cells + [(y, x) for x, y in cells]))


def longbow_overlays(stage: int) -> dict[str, Overlay]:
    """Every longbow overlay at one draw stage. The fixed ones sit on the grip and on the root of the
    limbs, which no stage moves; the rest follow the limb or the string."""
    limb, string = LIMB[stage if stage > 1 else 0], STRING[stage]
    return {
        "emerald": {"0c6b2c": [(5, 6), (6, 5)], "35d06a": [(6, 6)], "b6ffcf": [(5, 5)]},
        "diamond": {"1e9c8c": mirrored([(2, 10)]), "3fe0cb": mirrored([(2, 9)]), "a8fff2": mirrored([(3, 8)])},
        "reinforced": {"34244f": mirrored([(5, 7)]), "7a55b5": mirrored([(4, 7)]), "b08cf0": mirrored([(4, 6)])},
        "knockback": {"3d3d3d": mirrored([(3, 6)]), "a5793b": mirrored([(4, 5)]), "9c9c9c": [(5, 5)]},
        "smite": {"8a6a1e": mirrored([(2, 8), (3, 9)]), "e8c75a": mirrored([(2, 9)])},
        "beheading": {"2f1a52": mirrored([(2, 8), (3, 7)]), "8a58d6": mirrored([(4, 8)]),
                      "c9a2ff": mirrored([(3, 8)])},
        "necrotic": {"161616": mirrored([(2, 8), (3, 9)]), "3c3c3c": mirrored([(3, 8), (2, 9)])},
        "mending_moss": {"1f5d17": [(4, 8), (3, 7)], "4caa2c": [(4, 7), (5, 7)], "c8ea5e": [(4, 6)]},
        "soulbound": {"6f93a0": mirrored([(6, 7)]), "bfe6d8": mirrored([(5, 6)]), "f2fff8": [(6, 6)]},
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
    sprites = longbow()
    for name, art in sprites.items():
        art.save(DEFAULT_TEXTURES / "derived/tools" / f"{name}.png")
    print(f"wrote {len(sprites)} sprites")


if __name__ == "__main__":
    main()
