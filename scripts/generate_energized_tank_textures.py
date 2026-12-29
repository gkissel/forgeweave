#!/usr/bin/env python3
"""Draws the Energized Tank for every tier from the designer's drawing of the standard one.

`scripts/templates/energized_tank_side.png` is that drawing: a red coil in a slot, fully charged. Swap the
file and run this again to redraw the block. It comes out in two layers, because the stone has the bricks'
idle animation and the coil has its own:

- `block/energized_tank_{side,top}*.png`: the stone and the empty slot, one per tier;
- `block/energized_coil/<tier>_{side,top}_{off,lit,heating,overdrive}.png`: the whole coil in each state. The
  models show the turns that are charged from one of the last three and the rest from the first.

The coil's five turns are a bright and a dark row each. The slot and the coil keep his pixels on every tier; the
stone takes the shades of that tier's brick, and each tier has a coil of its own: hot metal in the Nether, violet
in the End, bone in the Deep Dark, whose overdrive burns blue like soul fire. The drawing has a bolted plate in
each corner. The block does not: there the brick of the wall runs through, mortar and all.

The joints are drawn by hand in SIDE and TOP, and `generate_mortar_masks.py` reads them from here: it goes by
colour, and would take the coil for mortar.

After this script run `generate_mortar_masks.py --masks` and `generate_idle_bricks.py`.

Usage: python3 scripts/generate_energized_tank_textures.py
Requires Pillow (`pip install pillow`).
"""
import json
from pathlib import Path

from PIL import Image

from generate_seared_tier_textures import ENERGIZED_ASSETS, PALETTES, PIXELS, SIZE, SPECK, body_spread, brick, suffix, tones

DRAWING = Image.open(Path(__file__).resolve().parent / "templates/energized_tank_side.png").convert("RGB")
COILS = ENERGIZED_ASSETS / "energized_coil"
TIERS = ["standard", "nether", "end", "deep"]

# `s` stone, `j` mortar, `b` the tier's own brick, `d` the dark of the slot, `c` the coil.
SIDE = """
bbbbssssssssbbbb
bbbbssssssssbbbb
bbbbssssssdsbbbb
bbbbssccccdsbbbb
ssssssccccdssssj
ssssssccccdssssj
ssssssccccdssssj
ssssssccccdssssj
jjjssdccccdsjjjj
sssssdccccdssssj
sssssdccccdssssj
sssssdccccdssssj
bbbbsdccccdsbbbb
bbbbsddddddsbbbb
bbbbssssssssbbbb
bbbbjjjjjjjjbbbb"""
TOP = """
bbbbssssssssbbbb
bbbbssssssssbbbb
bbbbssssssssbbbb
bbbbssssssssbbbb
sssssssssssssssj
sssssddddddssssj
sssssdccccdssssj
sssssdcddcdssssj
jjjssdcddcdsjjjj
sssssdccccdssssj
sssssddddddssssj
sssssssssssssssj
bbbbssssssssbbbb
bbbbssssssssbbbb
bbbbssssssssbbbb
bbbbjjjjjjjjbbbb"""
PLANS = {"side": SIDE.split(), "top": TOP.split()}
# On the End's and the Deep's brick the middle joint is one row higher than on the other two and in the drawing.
JOINT_ROW = 8
HIGH_JOINT = {"end", "deep"}

# The slot with its deepest shade. The coil's bright row, its dark row and the ends of that:
# charged, empty, and in overdrive; then what the light that climbs it while it heats adds, and the sparks.
ART = {
    "standard": {"slot": "262626 181818", "lit": "ef432d ca3725 aa3221", "off": "5e3530 4a2c29 3a2422",
                 "overdrive": "ffffff ffd98a ff9a3c", "glow": "ff9a78 f4694a", "spark": "ffe45a"},
    "nether": {"slot": "1a1012 0c0708", "lit": "ffc02e ee8412 bd560a", "off": "6a4a24 4c321a 382414",
               "overdrive": "ffffff ffdf6a ff8c1e", "glow": "fff0a0 ffdc6a", "spark": "ffe45a"},
    "end": {"slot": "2c1840 1c0f2a", "lit": "c661f2 9a3cd6 6c26a4", "off": "6b5480 523e66 3e2d50",
            "overdrive": "ffffff f2c6ff cf7cff", "glow": "f3c4ff dc92ff", "spark": "f0beff"},
    "deep": {"slot": "0c1418 060a0d", "lit": "e9efc4 b3bb90 7c8566", "off": "4c5448 383f38 2a302c",
             "overdrive": "f4fcff 86d8ff 3a8ef0", "glow": "eefaff a4dcf6", "spark": "5cc4ff"},
}
ART = {tier: {name: tones(colours) for name, colours in art.items()} for tier, art in ART.items()}

TURNS = 5
# The slot of the side, whose coil starts at COIL, and of the top, whose coil is a ring.
COIL = (6, 3)
RING = 5
# Frames and ticks a frame. While it heats, a light climbs the five turns and rests for one frame.
HEATING = (6, 10)
OVERDRIVE = (4, 12)
# Sparks in the slot, frame by frame, and only beside a dark row, or they look like a part of the coil.
SIDE_SPARKS = [[(10, 4), (5, 10)], [(10, 8), (7, 13)], [(10, 12), (5, 8)], [(10, 2), (8, 13)]]
TOP_SPARKS = [[(5, 5), (10, 8)], [(10, 5), (7, 10)], [(10, 10), (5, 7)], [(5, 9), (8, 5)]]


def mix(one: tuple, other: tuple, share: float) -> tuple:
    return tuple(round(a + (b - a) * share) for a, b in zip(one, other))


def cells(plan: list, kinds: str) -> list:
    return [(x, y) for x, y in PIXELS if plan[y][x] in kinds]


# ------------------------------------------------------------------------------------------- the stone

def grey(face: str, at: tuple) -> int:
    """How light the drawing is here. The top is not in it: its middle is made of the stone beside the slot."""
    x, y = at
    if face == "side" or not (4 <= x <= 11 and 1 <= y <= 14):
        return DRAWING.getpixel(at)[0]
    if RING <= x <= 10 and RING <= y <= 10:
        return 24 if 10 in at else 38
    if x == 4 and 4 < y < 11 or y == 4 and 4 < x < 11:
        return 74  # the lit edge the slot has on the side
    return DRAWING.getpixel(((x * 3 + y) % 4, 4 + (y + x // 4) % 4))[0]


def mortar(tier: str, at: tuple) -> tuple:
    """The brick's own mortar, from the joint nearest to here."""
    source, body = brick(tier), PALETTES[tier][0]
    joints = [cell for cell in PIXELS if source.getpixel(cell)[:3] not in body and source.getpixel(cell)[:3] != SPECK]
    return source.getpixel(min(joints, key=lambda cell: (cell[0] - at[0]) ** 2 + (cell[1] - at[1]) ** 2))


def stone(face: str, tier: str) -> Image.Image:
    plan, art = PLANS[face], ART[tier]
    result = Image.new("RGBA", (SIZE, SIZE))
    if tier == "standard":
        for at in PIXELS:
            result.putpixel(at, (grey(face, at),) * 3 + (255,))
    else:
        # Every pixel keeps its place among the greys of the drawing, and equal greys stay one flat tone.
        spread, body = body_spread(tier), cells(plan, "s")
        greys = sorted(grey(face, at) for at in body)
        for at in body:
            first = greys.index(grey(face, at))
            middle = (2 * first + greys.count(grey(face, at)) - 1) // 2
            result.putpixel(at, spread[middle * len(spread) // len(greys)] + (255,))
        for at in cells(plan, "d"):
            result.putpixel(at, art["slot"][grey(face, at) <= 28] + (255,))
        for at in cells(plan, "j"):
            result.putpixel(at, mortar(tier, at))
    if tier in HIGH_JOINT:
        for x in [x for x in range(SIZE - 1) if x < 4 or x > 10]:
            low, high = result.getpixel((x, JOINT_ROW)), result.getpixel((x, JOINT_ROW - 1))
            result.putpixel((x, JOINT_ROW), high)
            result.putpixel((x, JOINT_ROW - 1), mortar(tier, (x, JOINT_ROW - 1)) if plan[JOINT_ROW][x] == "j" else low)
    for at in cells(plan, "c"):
        result.putpixel(at, art["slot"][0] + (255,))
    for at in cells(plan, "b"):
        result.putpixel(at, brick(tier).getpixel(at))
    return result


# -------------------------------------------------------------------------------------------- the coil

def turn(tier: str, state: str, frame: int, number: int) -> list:
    """The bright row, the dark row and its ends of one turn, counted from the bottom."""
    art = ART[tier]
    if state in ("off", "lit"):
        return art[state]
    bright, dark, ends = art["lit"]
    if state == "heating":
        light = {0: 1, 1: .45, -1: .3}.get(frame - number, 0)
        return [mix(bright, art["glow"][0], light), mix(dark, art["glow"][1], light), mix(ends, bright, light * .8)]
    white, pale, deep = art["overdrive"]
    if (number + frame) % 2:
        return [white, pale, deep]
    return [mix(white, pale, .35), mix(pale, deep, .4), mix(deep, dark, .35)]


def rows(tier: str, colours: list) -> tuple:
    """The four pixels of a turn's bright row and of its dark one. None is the slot behind the coil."""
    bright, dark, ends = colours
    return {
        "standard": ([bright] * 4, [ends, dark, dark, ends]),
        "nether": ([dark, bright, bright, dark], [ends, dark, dark, ends]),
        "end": ([mix(bright, (255, 255, 255), .35), bright, bright, bright], [dark, dark, ends, ends]),
        "deep": ([bright] * 4, [None, dark, dark, None]),  # vertebrae
    }[tier]


def coil(face: str, tier: str, state: str, frame: int) -> Image.Image:
    result = Image.new("RGBA", (SIZE, SIZE))
    if face == "side":
        for number in range(TURNS):
            for row, pixels in enumerate(rows(tier, turn(tier, state, frame, number))):
                for x, colour in enumerate(pixels):
                    if colour:
                        result.putpixel((COIL[0] + x, COIL[1] + 2 * (TURNS - 1 - number) + row), colour + (255,))
    else:
        bright, dark, ends = turn(tier, state, frame, TURNS // 2)
        for x, y in cells(PLANS[face], "c"):
            lit = y == RING + 1 or x == RING + 1 and y < RING + 4
            result.putpixel((x, y), (bright if lit else ends if x == y else dark) + (255,))
    if state == "overdrive":
        colour = ART[tier]["spark"][0] if face == "side" else ART[tier]["overdrive"][0]
        for at in (SIDE_SPARKS if face == "side" else TOP_SPARKS)[frame]:
            result.putpixel(at, colour + (255,))
    return result


# ------------------------------------------------------------------------- for generate_mortar_masks.py

def joints() -> dict:
    """By texture name: the pixels that are mortar on any tier, and the stone that glows when the tier changes."""
    result = {}
    for face, plan in PLANS.items():
        mortars = set(cells(plan, "j"))
        mortars |= {(x, y - 1) for x, y in mortars if y == JOINT_ROW}
        for tier in ("nether", "end"):  # the two whose mortar no stone of theirs looks like
            mortars |= {at for at in cells(plan, "b") if brick(tier).getpixel(at)[:3] not in PALETTES[tier][0]}
        result[f"energized_tank_{face}"] = mortars, set(cells(plan, "sb")) - mortars
    return result


def main() -> None:
    COILS.mkdir(exist_ok=True)
    for tier in TIERS:
        for face in PLANS:
            stone(face, tier).save(ENERGIZED_ASSETS / f"energized_tank_{face}{suffix(tier)}.png", optimize=True)
            for state, (frames, time) in {"off": (1, 0), "lit": (1, 0), "heating": HEATING, "overdrive": OVERDRIVE}.items():
                strip = Image.new("RGBA", (SIZE, SIZE * frames))
                for frame in range(frames):
                    strip.paste(coil(face, tier, state, frame), (0, SIZE * frame))
                path = COILS / f"{tier}_{face}_{state}.png"
                strip.save(path, optimize=True)
                if frames > 1:
                    animation = {"frametime": time} | ({"interpolate": True} if state == "heating" else {})
                    Path(f"{path}.mcmeta").write_text(json.dumps({"animation": animation}, indent=2) + "\n")
        print(f"drew the energized tank of the {tier} tier")


if __name__ == "__main__":
    main()
