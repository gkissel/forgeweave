#!/usr/bin/env python3
"""Draws the goo that carries a smeltery's new tier from block to block.

Original Forgeweave art. Every shape is laid out by hand below, in pixels: where each tongue of goo sits,
how far it reaches at each stage, where the bubbles swell. The script only fills and shades them, so that a
tongue is lit from the upper left whichever side it comes in from, and so that every sheet joins its
neighbours. One grey key set is written; vanilla's `paletted_permutations` atlas source colours it from the
four palettes, one per tier.

    creep_<side>_<variant>_<stage>  goo coming in from that side of the face, stages 0 to 4
    full_<sheet>_<frame>            the face covered, a short loop of bubbles
    dry_<variant>_<stage>           it tears open, shrinks to blobs and runs off, stages 0 to 4
"""
import math
import pathlib

from PIL import Image

OUT = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/forgeweave/textures/tier_goo"
N = 16
# Key tones, dark to light. The palettes list each tier's colour for them in the same order.
OUTLINE, SHADOW, DEEP, BODY, LIGHT, SHINE, GLINT = range(7)
KEY = [(16 + 32 * i,) * 3 for i in range(7)]
PALETTES = {
    "nether": ["3a0c06", "74200c", "a23410", "cc4c14", "e8751f", "f8a344", "ffe0a6"],
    "end": ["2a0f38", "46195c", "682a84", "8a40a8", "aa62c6", "ce94e2", "f6e2fc"],
    "deep": ["021418", "05272e", "083d46", "0d5661", "15747e", "38a3a6", "b4f0e6"],
    "standard": ["141518", "24262a", "383b40", "4f5359", "6a6f76", "8f959c", "d2d7dc"],
}

# The goo's own surface: thick folds that sag, lit from the upper left. s shadow, d deep, . body, l light,
# h shine, g glint. The two sheets share their outermost cells, so any two tiles join, whichever they are.
FOLDS = {
    "a": """
..lll.....dd....
.lhgll...dsd....
.lhl.....dd..ll.
.ll.........lhll
d..........llll.
sd..dd......l..d
d..dssd........d
...ddsd..lll....
........lhhll...
..ll....lhll.dd.
.lghl....l..dssd
.llll......ddsd.
..l...dd....dd..
.....dssd......l
.....ddsd...ll..
......dd....l...
""".split(),
    "b": """
..lll.....dd....
..lgll.....d....
.........ll.....
.dd.....lhhll..l
ddsd....lhlll...
sdsd.....ll....d
dd...l........dd
....lhl..dd.....
...lghll.dsd....
....ll...dsd..l.
.d........d..lhd
.sd..........ll.
.ddd..lll.......
.....lhlll.dd..l
......ll..dsd...
......dd....l...
""".split(),
}

# Bubbles, drawn by size. The capital O is their dark rim.
STAMPS = {
    1: ["ld", "dO"],
    2: [".dd.", "dhlO", "dllO", ".OO."],
    3: [".ddd.", "dhllO", "dllbO", "dlbbO", ".OOO."],
    4: ["..ddd..", ".dhhld.", "dhglllO", "dhlllbO", "dlllbbO", ".Olbb0.", "..OOO.."],
    "burst": ["d.d.d..", "..sss.d", "dsOOOs.", ".sOOOsd", "dsOOOs.", "..sss.d", ".d.d.d."],
}
STAMP_TONES = {"O": SHADOW, "0": SHADOW, "s": DEEP, "d": DEEP, "b": BODY, "l": LIGHT, "h": SHINE, "g": GLINT}
# (middle x, middle y, its size in each frame)
FRAMES = 8
BUBBLES = {
    "a": [(5, 5, [0, 1, 2, 3, 4, 4, "burst", 0]), (11, 11, [3, 4, "burst", 0, 0, 0, 1, 2])],
    "b": [(10, 5, [4, "burst", 0, 0, 1, 2, 3, 3]), (5, 11, [0, 0, 1, 2, 2, 3, "burst", 0])],
}

# Tongues: (where along the side, reach at each stage, neck half width, head radius). Reach is in pixels.
TONGUES = {
    "a": [(3.5, (3.5, 7, 11, 15, 18), 1.6, 2.6), (8.5, (1.5, 3, 5.5, 9, 14), 1.4, 2.0), (13.0, (2.5, 5.5, 8.5, 13, 17), 1.5, 2.4)],
    "b": [(5.5, (2, 5, 8, 12, 16), 1.5, 2.3), (11.0, (4, 8, 12.5, 16, 18), 1.8, 2.8), (1.5, (1.5, 3, 6, 10, 15), 1.2, 1.9)],
}
SHEET = (0.8, 2.2, 4.4, 8.0, 12.5)  # how far the whole edge has come in behind the tongues, give or take:
WAVE = (0, 0, 1, 1, 2, 2, 1, 0, -1, -1, 0, 1, 1, 0, -1, -1)
# Loose drops ahead of the goo, by stage: (along, in, radius)
DROPS = {"a": {1: [(9.0, 6.5, 0.8)], 2: [(6.0, 13.0, 0.8)]}, "b": {1: [(5.0, 9.0, 0.8)], 2: [(6.5, 13.0, 0.9)]}}

# What is left while it dries: blobs (x, y, radius at each stage) and how far each slides down by the end.
REST = {
    "a": [(3.0, 3.0, (4.6, 3.4, 2.5, 1.7, 0.9), 3), (11.0, 5.0, (5.2, 4.0, 3.0, 2.1, 1.3), 4), (6.0, 11.5, (4.8, 3.7, 2.8, 2.0, 1.2), 2),
          (14.0, 13.5, (4.2, 3.0, 2.0, 1.2, 0), 1)],
    "b": [(7.0, 2.5, (4.8, 3.6, 2.6, 1.8, 1.1), 4), (1.5, 8.5, (4.4, 3.2, 2.2, 1.4, 0), 2), (12.0, 9.5, (5.2, 4.0, 3.0, 2.2, 1.3), 3),
          (5.5, 14.0, (4.4, 3.2, 2.2, 1.3, 0.8), 1)],
}
HOLES = {"a": [(7.5, 7.0, 1.6), (12.5, 0.5, 1.4), (1.0, 14.0, 1.4)], "b": [(3.5, 5.0, 1.5), (9.0, 13.0, 1.7), (14.5, 3.5, 1.3)]}


def wrap(d):
    """The short way round the tile."""
    return (d + N / 2) % N - N / 2


def tile(x, y, sheet="a"):
    return {"s": SHADOW, "d": DEEP, ".": BODY, "l": LIGHT, "h": SHINE, "g": GLINT}[FOLDS[sheet][y % N][x % N]]


def shade(covered):
    """Colours a shape. covered(x, y) may be asked about cells outside the face, where the goo goes on."""
    cells = {}
    for y in range(N):
        for x in range(N):
            if not covered(x, y):
                continue
            up, down, left, right = covered(x, y - 1), covered(x, y + 1), covered(x - 1, y), covered(x + 1, y)
            tone = tile(x, y)
            if not down or not right:
                tone = OUTLINE if not down else SHADOW
            elif not up or not left:
                tone = LIGHT
            elif not covered(x, y + 2) or not covered(x + 2, y):
                tone = SHADOW if not covered(x, y + 2) else DEEP
            elif not covered(x - 1, y - 1) or not covered(x, y - 2) and not covered(x - 2, y):
                tone = SHINE
            cells[x, y] = tone
    return cells


def glints(cells, spots):
    for x, y in spots:
        x, y = int(x), int(y)
        if cells.get((x, y), OUTLINE) >= BODY and cells.get((x + 1, y + 1), OUTLINE) >= BODY:
            cells[x, y] = GLINT


def full(sheet, frame):
    cells = {(x, y): tile(x, y, sheet) for x in range(N) for y in range(N)}
    for cx, cy, sizes in BUBBLES[sheet]:
        stamp = STAMPS.get(sizes[frame], [])
        for row, line in enumerate(stamp):
            for column, mark in enumerate(line):
                if mark != ".":
                    cells[cx - len(line) // 2 + column, cy - len(stamp) // 2 + row] = STAMP_TONES[mark]
    return cells


def creep(side, variant, stage):
    def to_side(x, y):
        """(along the side, in from it) of a cell's middle."""
        return {"left": (y, x), "right": (y, N - 1 - x), "top": (x, y), "bottom": (x, N - 1 - y)}[side]

    sag = 0.0 if side in ("top", "bottom") else 0.16
    slim = 0.8 if side == "top" else 1.15 if side == "bottom" else 1.0

    def covered(x, y):
        along, into = to_side(x, y)
        if into < 0:
            return True
        if into + 0.5 <= SHEET[stage] + WAVE[int(along + (5 if variant == "b" else 0)) % N] * min(1.0, 0.3 + stage * 0.3):
            return True
        for at, reach, neck, head in TONGUES[variant]:
            tip = reach[stage]
            middle = tip - head
            bend = at + sag * into
            off = abs(wrap(along - bend))
            if into <= middle and off <= neck * slim + 1.6 * max(0.0, 1 - (into - SHEET[stage]) / 2.5) * 0.6:
                return True
            if math.hypot(wrap(along - (at + sag * max(middle, 0))), into - middle) <= head:
                return True
        return any(math.hypot(wrap(along - a), into - i) <= r for a, i, r in DROPS[variant].get(stage, ()))

    cells = shade(covered)
    spots = []
    for at, reach, neck, head in TONGUES[variant]:
        middle = reach[stage] - head
        along = at + sag * max(middle, 0)
        x, y = {"left": (middle, along), "right": (N - 1 - middle, along), "top": (along, middle), "bottom": (along, N - 1 - middle)}[side]
        spots.append((x - head * 0.35, y - head * 0.35))
    glints(cells, spots)
    return cells


def dry(variant, stage):
    def covered(x, y):
        if stage == 0:
            return not any(math.hypot(wrap(x - hx) * 0.8, wrap(y - hy)) <= r for hx, hy, r in HOLES[variant])
        pull = 0.0
        for bx, by, sizes, slide in REST[variant]:
            r = sizes[stage]
            if not r:
                continue
            dx, dy = wrap(x - bx), wrap(y - by - slide * (stage / 4) ** 2)
            # Heavy at the bottom and drawn out at the top; near ones run together in strands.
            dy = dy * (1.15 if dy > 0 else 0.62)
            pull += r * r / max(0.05, dx * dx + dy * dy)
        return pull >= (0, 2.2, 1.35, 1.05, 0.85)[stage]

    cells = shade(covered)
    if stage >= 3:  # nearly dry: no shine left
        cells = {at: min(tone, BODY if stage == 4 else LIGHT) for at, tone in cells.items()}
    else:
        glints(cells, [(bx - sizes[stage] * 0.4, by - sizes[stage] * 0.4) for bx, by, sizes, _ in REST[variant]])
    return cells


def save(name, cells):
    image = Image.new("RGBA", (N, N))
    for (x, y), tone in cells.items():
        image.putpixel((x, y), KEY[tone] + (255,))
    image.save(OUT / f"{name}.png", optimize=True)


def main():
    (OUT / "palette").mkdir(parents=True, exist_ok=True)
    for name, tones in [("key", None), *PALETTES.items()]:
        image = Image.new("RGBA", (len(KEY), 1))
        for i, grey in enumerate(KEY):
            image.putpixel((i, 0), (tuple(bytes.fromhex(tones[i])) if tones else grey) + (255,))
        image.save(OUT / "palette" / f"{name}.png", optimize=True)
    for variant in "ab":
        for frame in range(FRAMES):
            save(f"full_{variant}_{frame}", full(variant, frame))
        for stage in range(5):
            save(f"dry_{variant}_{stage}", dry(variant, stage))
            for side in ("left", "right", "top", "bottom"):
                save(f"creep_{side}_{variant}_{stage}", creep(side, variant, stage))


if __name__ == "__main__":
    main()
