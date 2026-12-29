#!/usr/bin/env python3
"""Draws the finishes of worn armor: one pattern per kind of material, laid out on the armor sheet.

A tool shows its material's finish through sprites `generate_material_finishes.py` bakes, one per
material and layer. Worn armor has ten sheets for every one of some 250 materials, so nothing is
baked for it: the client puts a worn sheet, a pattern from here and the material's color together the
first time somebody wears them (`client/WornMaterials`). This script writes what it needs:

* `textures/entity/equipment/{humanoid,humanoid_leggings}/finishes/<finish>.png`: grey 128 leaves the
  sheet as it is, lighter and darker greys brighten and darken it by grey / 128
* `worn_finishes.json`: the finish of every material, and what a finish does besides its pattern

A tool's pattern brightens and darkens by two strengths, one for each. Worn armor never goes past
them, so it stays in its tools' colors, but it may use steps in between. A step of exactly 1 is left
out: grey 128 is for texels no box uses, which is how the test sees a plate that was forgotten. The shapes are drawn for the
body here. A tool's pattern covers 16 pixels; repeated over a whole suit it turns to noise, and its
slant crosses the chest. Grain stands upright here, chips, pores and bubbles are small and far apart,
and a glint runs once across a plate. Flint has the stone tools' colors and a shape of its own,
because on a whole suit the two looked alike. Everything is original Forgeweave art.

Run it after adding a material. `WornMaterialsTest` fails if one is missing.

Usage: python3 scripts/generate_worn_finishes.py
Requires Pillow (`pip install pillow`).
"""
from __future__ import annotations

import json
from collections.abc import Iterator
from typing import NamedTuple

from PIL import Image

from generate_heavy_armor_art import BOXES
from generate_material_finishes import selected_variant
from preview_material_families import CONSTITUENTS, family_of, finish
from preview_material_filters import DEFAULT, MATERIALS

OUTPUT = DEFAULT / "entity/equipment"
FOLDERS = {1: "humanoid/finishes", 2: "humanoid_leggings/finishes"}
INDEX = DEFAULT.parent / "worn_finishes.json"
SIZE = (64, 32)
NEUTRAL = 128

# "#" is the dark of the grain.
GRAIN = """
#..#..#...#..#..
#..#..#...#..#..
#..#.##..##..#.#
#..#.#...#...#.#
#.##.#...#..##.#
#.#..#.#.#..#..#
..#..#.#.#..#..#
..#.##.#.##.#...
#.#.#..#..#.#..#
#.#.#..#..#.##.#
#...#.##..#..#.#
#.#.#.#..##..#..
#.#...#..#..##..
#.#..##..#..#..#
#.##.#...#..#..#
#..#.#..##.##..#
"""
PORES = """
..#......#......
......#......#..
#...............
...##.....#.....
........#.....##
.#..............
.....#......#...
..........#.....
..##..........#.
#......#........
...........##...
....#...........
........#.....#.
.#....#.........
............#...
..#......##.....
"""
# "a" is the edge of a chip and "b" its middle, so a chip has no hard outline.
CHIPS = """
................
...ab...........
....b.....a.....
................
.............ab.
.a............b.
.bb.....a.......
........b.......
................
....a.......a...
....bb.....ab...
................
..............a.
.a.....ab.....b.
........b.......
................
"""
CHIP_SHADES = {".": 1.06, "a": 0.88, "b": 0.74}
# "a" is around a bubble, "b" its middle and "c" a small one.
BUBBLES = """
................
..c.......a.....
.........aba....
......c...a.....
................
.a...........c..
aba.....c.......
.a..............
.....a.......a..
....aba.....aba.
.....a.......a..
..c.............
.........c......
..............c.
...c...a........
......aba...c...
"""
BUBBLE_SHADES = {"a": 1.10, "b": 1.40, "c": 1.24}
# A flake of flint: the ridge it broke along, then darker toward the next one.
FLAKE = (1.13, 1.01, 0.94, 0.88, 0.84, 0.80, 0.76, 0.72, 0.72)
# How far a bolt of energy leans at each step down.
BOLT = (0, 1, 2, 3, 2, 1)
# Which of an alloy's two metals a texel is; the client reads it as below and above neutral.
FIRST_METAL, SECOND_METAL = 0.0, 255 / NEUTRAL

# Vanilla's armor boxes: texture offset, size, and whether the front has a middle to mirror on.
BODY = ((0, 0, 8, 8, 8, True), (16, 16, 8, 12, 4, True), (40, 16, 4, 12, 4, False), (0, 16, 4, 12, 4, False))


class Texel(NamedTuple):
    """A texel of an armor box."""
    x: int  # on the sheet
    y: int
    ring: int  # around the box, from the right side's back edge
    middle: int  # away from the middle of the front or back; from the front's left edge on a limb
    down: int  # from the box's upper edge, negative on its top and bottom faces
    row: int  # from its face's upper edge
    height: int  # of its face
    rim: bool  # whether it is on its face's edge


def texels(sheet: int) -> Iterator[Texel]:
    boxes = [*BODY, *((*box[1:6], True) for box in BOXES.values() if box[0] == sheet)]
    for u, v, w, h, d, mirrored in boxes:
        # right, front, left, back, top, bottom; `start` is where the face begins, counted from the front
        for left, top, width, height, start in ((u, v + d, d, h, -d), (u + d, v + d, w, h, 0),
                                                (u + d + w, v + d, d, h, w), (u + 2 * d + w, v + d, w, h, w + d),
                                                (u + d, v, w, d, 0), (u + d + w, v, w, d, 0)):
            for row in range(height):
                for column in range(width):
                    middle = start + column
                    if mirrored:
                        middle -= w // 2 if start < w + d else w // 2 + w + d
                        middle = max(middle, -1 - middle)
                    rim = column in (0, width - 1) or row in (0, height - 1)
                    yield Texel(left + column, top + row, left - u + column, middle,
                                row if top > v else row - d, row, height, rim)


def drawn(grid: str, x: int, y: int) -> str:
    return grid.split()[y % 16][x % 16]


def tool_strengths(family: str) -> tuple[float, float]:
    """The darkest and the lightest a tool of this family gets."""
    values = [finish(family, selected_variant(family), x, y, 0.5) for y in range(16) for x in range(16)]
    return min(values), max(values)


def wood(at: Texel, dark: float, light: float) -> float:
    return dark if drawn(GRAIN, at.x, at.down) == "#" else light


def organic(at: Texel, dark: float, light: float) -> float:
    return dark if drawn(PORES, at.x, at.y) == "#" else light


def stone(at: Texel, dark: float, light: float) -> float:
    return CHIP_SHADES[drawn(CHIPS, at.x, at.y)]


def slime(at: Texel, dark: float, light: float) -> float:
    """Bubbles in a gel that is a little lighter at the rim of a plate, where light comes through."""
    return BUBBLE_SHADES.get(drawn(BUBBLES, at.x, at.y), 1.04 if at.rim else 0.90)


def slant(at: Texel) -> int:
    """The row a slanted pattern goes by: a small plate gets its slant from its own upper edge."""
    return at.y if at.height > 5 else at.row


def flint(at: Texel, dark: float, light: float) -> float:
    """Flakes five texels wide, each a step lower than the one before."""
    return FLAKE[(at.ring % 5 + 2 * slant(at) + at.ring // 5 * 4) % 9]


def crystal(at: Texel, dark: float, light: float) -> float:
    """Slanted facets, a lighter and a darker one by turns, with a glint on one of their edges."""
    facet = (2 * at.ring + slant(at) + 10) % 16
    return light if facet < 2 else 1.01 if facet < 10 else 0.86


def energy(at: Texel, dark: float, light: float) -> float:
    return light if (at.middle + BOLT[at.down % 6]) % 6 < 2 else dark


def alloy(at: Texel, dark: float, light: float) -> float:
    return SECOND_METAL if (at.middle + 2 * at.down) % 8 < 3 else FIRST_METAL


# The function that draws a finish, and the tool family it takes its colors from.
PATTERNS = {wood: "madeira", stone: "pedra", flint: "pedra", organic: "organico", slime: "slime",
            crystal: "cristal", energy: "energia", alloy: "ligas_duplas"}
# What `render` does to a family besides the pattern.
SATURATION = {"pedra": 0.8, "slime": 1.16}


def pattern(draw, family: str, sheet: int) -> Image.Image:
    dark, light = (FIRST_METAL, SECOND_METAL) if draw is alloy else tool_strengths(family)
    image = Image.new("L", SIZE, NEUTRAL)
    for at in texels(sheet):
        strength = draw(at, dark, light)
        if not dark <= strength <= light:
            raise ValueError(f"{draw.__name__} has {strength}, and its tools stay in {dark} to {light}")
        grey = round(NEUTRAL * strength)
        if grey == NEUTRAL:
            raise ValueError(f"{draw.__name__} leaves a texel neutral, which means that no box uses it")
        image.putpixel((at.x, at.y), grey)
    return image


def finish_of(material: str) -> str:
    if material == "flint":
        return "flint"
    family = family_of(material)
    return next((draw.__name__ for draw, source in PATTERNS.items() if source == family), "metal")


def index() -> dict:
    finishes = {draw.__name__: {"saturation": SATURATION[family]} if family in SATURATION else {}
                for draw, family in PATTERNS.items()}
    finishes["metal"] = {"shine": 0.3}  # no pattern: `preview_zip_filters.render` brightens the light greys
    return {"families": finishes,
            "materials": {path.stem: finish_of(path.stem) for path in sorted(MATERIALS.glob("*.json"))},
            "alloys": {material: list(metals) for material, metals in CONSTITUENTS.items()}}


def main() -> None:
    for sheet, folder in FOLDERS.items():
        (OUTPUT / folder).mkdir(parents=True, exist_ok=True)
        for draw, family in PATTERNS.items():
            pattern(draw, family, sheet).save(OUTPUT / folder / f"{draw.__name__}.png")
    INDEX.write_text(json.dumps(index(), indent=2) + "\n")
    print(f"{len(PATTERNS)} patterns, {len(index()['materials'])} materials")


if __name__ == "__main__":
    main()
