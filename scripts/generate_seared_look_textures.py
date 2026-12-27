"""Draws the looks a player can craft onto seared blocks that no core paints (SearedLook), all of them for the End:

- `pale_end`: soft End stone with purple mortar;
- `dragonbone`: bone brick with dragon scale for mortar;
- `dragonscale`: black dragon scale with dragon's breath for mortar.

A look starts as a brick. The two scripts that make the tiers' textures then build the openings, tank top,
fittings and patterns from that brick, the same way they do from the brick of a tier. The dragon looks
replace some of those with drawings of their own: a dragon's eye for the chiseled stone, a spine for the
pillar, overlapping scales, four glyphs for the runes, and stone and cobblestone.

The bricks of `pale_end` and `dragonbone` are laid like the designer's End brick, whose joints this script
reads, and the patterns and fittings come from upstream's; NOTICE.md has a row for each of those files.
Everything else is original and has none.

To add a look: write its palette, its brick and whatever drawings of its own it has, and list it in LOOKS.

Usage: python3 scripts/generate_seared_look_textures.py
Requires Pillow (`pip install pillow`).
"""
import random
from collections import namedtuple

from PIL import Image

import generate_decorative_seared_textures as decorative
import generate_seared_tier_textures as tiers

SIZE = 16
PIXELS = [(x, y) for y in range(SIZE) for x in range(SIZE)]


def tones(text: str) -> list:
    return [tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) for c in text.split()]


# `body` and `mortar` from dark to light, the inside and the shadow of a hole, the lit lip of one, and the
# colour of a rune from top to bottom with the shadow it throws.
Look = namedtuple("Look", "body mortar inside shadow lip rune rune_shadow")

BONE = tones("ab9468 c2ab7b d2be8e dccb9b e5d6a8 eee2ba f8f0d2")
SCALE = tones("0b0710 1a1024 281937 3a234f 54306f 7b4499 a765c4")
BREATH = tones("12061a 3d0f4e 8a1fa0 dc45dc ffb4ff")

LOOKS = {
    "pale_end": Look(tones("a89f78 b5ad86 beb68e cac39c d5cfab ddd8b7 e9e5cb"),
                     tones("5a3b6e 6e4d83 836396 9c7fac b79fc3 cbb8d3"),
                     (44, 24, 64), (28, 15, 42), (233, 229, 203), tones("836396 6e4d83 5a3b6e 5a3b6e"), (168, 159, 120)),
    "dragonbone": Look(BONE, tones("2c1140 3b1754 4d1f6b 5e2882 733498 8a45b0"),
                       BREATH[1], BREATH[0], BONE[6], tones("733498 5e2882 4d1f6b 3b1754"), BONE[1]),
    "dragonscale": Look(tones("0c0911 14101c 1b1526 251b33 38264e 43325a 705c88"),
                        tones("5e1470 7d1c90 9c28ac b936c4 d352d8 ea7cea"),
                        BREATH[1], BREATH[0], BONE[6], tones("ea7cea d352d8 b936c4 9c28ac"), (12, 9, 17)),
}


def paint(colour) -> Image.Image:
    """A texture with ``colour(x, y)`` at every pixel."""
    result = Image.new("RGBA", (SIZE, SIZE))
    for x, y in PIXELS:
        result.putpixel((x, y), colour(x, y) + (255,))
    return result


def mirrored(rows: str, palette: dict) -> Image.Image:
    """Eight columns of letters and the same eight the other way round."""
    lines = rows.split()
    return paint(lambda x, y: palette[lines[y][min(x, 15 - x)]])


# ------------------------------------------------------------------------------------ bricks

def end_joints() -> dict:
    """The designer's End brick: for each pixel its place among the mortar's tones, or None on the brick."""
    source, body = tiers.brick("end"), tiers.PALETTES["end"][0]
    colours = {at: source.getpixel(at)[:3] for at in PIXELS}
    mortar = sorted({colour for colour in colours.values() if colour not in body}, key=sum)
    return {at: mortar.index(colour) if colour in mortar else None for at, colour in colours.items()}


def pale_end_brick() -> Image.Image:
    look, joints, chance = LOOKS["pale_end"], end_joints(), random.Random(7)

    def joint(x: int, y: int) -> bool:
        return joints[x % SIZE, y % SIZE] is not None

    def colour(x: int, y: int) -> tuple:
        if joint(x, y):
            return look.mortar[joints[x, y]]
        tone = 3
        if joint(x, y - 1):
            tone = 6 if joint(x - 1, y) else 5
        elif joint(x, y + 1):
            tone = 1
        elif joint(x + 1, y):
            tone = 2
        elif joint(x - 1, y):
            tone = 4
        elif chance.random() < .28:
            tone = chance.choice((2, 4))
        return look.body[tone]
    return paint(colour)


DRAGONBONE_STAINS = {(2, 1), (3, 1), (4, 2), (10, 2), (11, 2), (12, 1), (6, 5), (7, 5), (13, 6), (14, 6), (1, 6), (3, 9), (4, 9),
                     (5, 10), (11, 9), (12, 10), (7, 13), (8, 13), (14, 14), (1, 13)}


def dragonbone_brick() -> Image.Image:
    look, joints = LOOKS["dragonbone"], end_joints()

    def joint(x: int, y: int) -> bool:
        return joints[x % SIZE, y % SIZE] is not None

    def colour(x: int, y: int) -> tuple:
        if joint(x, y):
            if joint(x, y - 1) and joint(x, y + 1):
                return look.mortar[4 if y % 2 else 2]
            tone = 3 if (x + y) % 2 == 0 else 1
            return look.mortar[tone if joint(x, y + 1) else max(0, tone - 1)]
        if joint(x, y - 1):
            return look.body[5 if joint(x - 1, y) else 6]
        if joint(x, y + 1):
            return look.body[1]
        if joint(x - 1, y):
            return look.body[5]
        if joint(x + 1, y):
            return look.body[3]
        return look.body[2 if (x, y) in DRAGONBONE_STAINS else 4]
    return paint(colour)


def dragonscale_brick() -> Image.Image:
    look = LOOKS["dragonscale"]
    small_scales = ((1, 2, 2, 1), (1, 3, 3, 1), (0, 4, 4, 0))
    cells = {}
    for i, (left, top, width) in enumerate(((0, 0, 10), (11, 0, 4), (5, 8, 10), (0, 8, 4))):
        for y in range(7):
            for x in range(width):
                row = (y - 1) // 3
                tone = small_scales[(y - 1) % 3][(x + (2 if row % 2 else 0) + i) % 4] if y else 5
                if tone == 4 and (x + i * 3 + row * 5) % 7 == 0:
                    tone = 5
                if y == 0:
                    tone = 5 if (x + i) % 5 else 4
                elif x == 0:
                    tone = 4 if y < 4 else 3
                elif x == width - 1:
                    tone = 1
                cells[left + x, top + y] = look.body[6 if x == 0 and y == 0 else tone]

    def colour(x: int, y: int) -> tuple:
        step = (x * 5 + y * 11) % 7
        return cells.get((x, y), look.mortar[2 if step < 3 else 1 if step < 5 else 3])
    return paint(colour)


# ------------------------------------------------------------- the dragon looks' own drawings

HIDE = {str(i): colour for i, colour in enumerate(SCALE)} | dict(zip("qrstuvw", BONE)) | dict(zip("KFGHI", BREATH))

EYE = """
65433233 54322122 43221011 32110000 321000FG 2100FGHF 100FGHIK 10FGGHIK
10FFGHHK 100FGGHK 2100FFGF 321000FF 32110000 43221011 54332122 43322233"""

SPINE = """
013rstuv 0140rsuw 0140rstv 1240qrsu 2vutuuvw 31tuvvww 420ttuvw 0140rtuv
013rstuv 0140rsuw 0140rstv 1240qrsu 2vutuuvw 31tuvvww 420ttuvw 0140rtuv"""

# A vertebra from above: the marrow, the bone round it and the hide outside.
SPINE_TOP = """
01233344 12rrrsst 2rtuuuuv 3ruvvvvv 3suvuutt 3suvusrr 4suvtr21 4tuvtr10
4tuvtr10 4suvtr21 3suvusrr 3suvuutt 3ruuuuuu 2rsttttt 12rrrrss 01233344"""


def eye(look: str) -> Image.Image:
    """A dragon's eye, on `dragonbone` in a frame of bone."""
    result = mirrored(EYE, HIDE)
    for x, y, colour in ((9, 6, BREATH[3]), (9, 7, BREATH[3]), (10, 6, BREATH[2])):  # it shines on one side only
        result.putpixel((x, y), colour + (255,))
    if look == "dragonbone":
        edge = [(x, y, tone) for i in range(SIZE) for x, y, tone in ((i, 0, 6), (0, i, 5), (i, 15, 1), (15, i, 2))]
        edge += [(1, 1, 5), (14, 1, 4), (1, 14, 2), (14, 14, 1), (0, 15, 3), (15, 0, 4)]
        for x, y, tone in edge:
            result.putpixel((x, y), BONE[tone] + (255,))
    return result


def overlapping_scales() -> Image.Image:
    foot = (0, 2, 3, 3, 3, 3, 2, 0)

    def colour(x: int, y: int) -> tuple:
        for row in range(-2, 5):
            across = (x + (4 if row % 2 else 0)) % 8
            up = row * 4 + foot[across] - y
            if up >= 0:
                break
        middle = min(across, 7 - across)
        if up == 0 and across == 3:
            return SCALE[6]
        return SCALE[(5 if middle >= 2 else 4, 4 if middle == 3 else 3, 3 if middle == 3 else 2, 2, 1, 0, 0, 0)[min(up, 7)]]
    return paint(colour)


# The left half of each glyph, eleven rows from the fourth: a dragon from above, its claw, its wings, its horned head.
GLYPHS = {
    "a": """
.......H
.......I
....H..H
...HG.HH
...G...H
...HG..H
.....HGH
.......I
...H...H
....HGHH
....GH.H""",
    "e": """
........
...H...H
...H...I
...HG..H
....H..H
....HG.H
.....HHH
......HI
.....GHH
.....H.H
.....G.G""",
    "g": """
.......H
...HH..I
..HGHH.H
..H..HHH
..HG..HI
..H.G..H
..G..G.H
..G...GH
.......I
.......H
.......G""",
    "m": """
...H....
...HG...
...GH...
....HHHH
....HIIH
....HGHH
....HHIH
.....HHH
.....GHH
......HI
......GH""",
}


def glyph(look: str, letter: str) -> Image.Image:
    """A glyph in a sunk panel: scale on bone, or breath on black."""
    rows = GLYPHS[letter].split()
    pale = look == "dragonbone"
    frame = {0: BONE[6], 1: BONE[4], 2: BONE[2]} if pale else {0: SCALE[4], 1: SCALE[2], 2: SCALE[1]}
    ground = BONE[4] if pale else SCALE[0]
    ink = dict(zip("GHI", (SCALE[3], SCALE[4], SCALE[5]) if pale else BREATH[2:]))

    def colour(x: int, y: int) -> tuple:
        cell = rows[y - 3][min(x, 15 - x)] if 3 <= y < 14 else "."
        if cell in ink:
            return ink[cell]
        depth = min(x, y, 15 - x, 15 - y)
        if depth == 0 and pale:
            return BONE[6 if y == 0 or x == 0 else 2]
        return frame.get(depth, ground) if depth < 3 else ground
    return paint(colour)


def wrapped(a: int, b: int) -> int:
    """The way from b to a across the edge of the texture if that is shorter."""
    return (a - b + SIZE // 2) % SIZE - SIZE // 2


# The middle of each stone in the cobblestone and how far it reaches across and down.
COBBLES = [(3, 1, 4.4, 3.2), (11, 1, 3.8, 3.0), (15, 5, 2.8, 3.0), (7, 6, 3.8, 3.0), (1, 9, 3.6, 3.2), (12, 10, 3.8, 3.4),
           (6, 12, 3.4, 3.0)]


def cobblestone(look: str) -> Image.Image:
    """Rounded lumps, lit from the top left, with the look's mortar in the gaps."""
    palette, chance = LOOKS[look], random.Random(3)

    def reach(x: int, y: int) -> list:
        return sorted((((wrapped(x, cx) / rx) ** 2 + (wrapped(y, cy) / ry) ** 2) ** .5, i)
                      for i, (cx, cy, rx, ry) in enumerate(COBBLES))

    owner = {(x, y): reach(x, y)[0] for x, y in PIXELS}

    def gap(x: int, y: int) -> bool:
        """A pixel is gap if it is outside every stone or its right or lower neighbour is another stone's."""
        far, stone = owner[x % SIZE, y % SIZE]
        return far > 1.12 or any(owner[(x + dx) % SIZE, (y + dy) % SIZE][1] < stone for dx, dy in ((1, 0), (0, 1), (-1, 0), (0, -1)))

    def colour(x: int, y: int) -> tuple:
        if gap(x, y):
            between = sum(gap(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            return palette.mortar[(1, 1, 2, 3, 4)[between] - (look == "dragonbone")]
        cx, cy, rx, ry = COBBLES[owner[x, y][1]]
        slope = -(wrapped(x, cx) / rx * .55 + wrapped(y, cy) / ry * .85)
        tone = 2.6 + slope * 2.6
        if gap(x, y - 1) and not gap(x, y + 1):
            tone = max(tone, 4.6)
        if gap(x, y + 1) and not gap(x, y - 1):
            tone = min(tone, .9)
        tone += chance.choice((0, 0, 0, -.7, .5))
        return palette.body[max(1, min(6, 1 + int(tone)))]
    return paint(colour)


# Dragonbone's stone: `o` a pore with its lit lower edge `v`, `-` a growth line and `=` its shadow.
BONE_GRAIN = """
................
..----..........
......---....o..
.o.......--..v..
.v.........---..
.............===
....o...........
....v....----...
---....--....---
===..--.........
.....=...o......
.........v......
..o........--...
..v......--..---
.....----.......
.....===......o."""

# Dragonscale's stone: worn hide, each scale's lit edge `-` over its dark foot `=`; `*` catches the light.
HIDE_GRAIN = """
.--....=..--....
-*.=..=..-.-=...
-..=....-*..=...
.==...--.===....
....--*.=....--.
...-...==...-*.=
.=..-==....-...=
..==...--...===.
-....--*.=......
.=..-....=..--..
..==.====..-*.=.
..........-...=.
..--.......===..
.-*.=..--......-
.-..=.-*.=....-.
..==...==...=..."""


def stone(look: str) -> Image.Image:
    palette, chance = LOOKS[look], random.Random(11)
    if look == "dragonbone":
        rows, tone = BONE_GRAIN.split(), {".": 4, "-": 5, "=": 2, "o": 1, "v": 6}
        grain = lambda: chance.choice((0, 0, 0, 0, 0, 0, 0, -1))
    else:
        rows, tone = HIDE_GRAIN.split(), {".": 2, "-": 4, "=": 0, "*": 5}
        grain = lambda: chance.choice((0, 0, 0, 0, 1, -1))
    return paint(lambda x, y: palette.body[tone[rows[y][x]] + (grain() if rows[y][x] == "." else 0)])


def own_drawings(name: str) -> dict:
    """What a look draws for itself instead of taking the tiers' pattern in its colours."""
    if name == "pale_end":
        return {}
    return {
        "seared_stone": stone(name),
        "seared_cobblestone": cobblestone(name),
        "seared_chiseled_stone": eye(name),
        "seared_pillar": mirrored(SPINE, HIDE),
        "seared_pillar_top": mirrored(SPINE_TOP, HIDE),
        "seared_scales": overlapping_scales(),
    } | {f"seared_runes_{letter}": glyph(name, letter) for letter in GLYPHS}


# --------------------------------------------------------------------------- the whole family

BRICKS = {"pale_end": pale_end_brick, "dragonbone": dragonbone_brick, "dragonscale": dragonscale_brick}


def teach(name: str, look: Look) -> None:
    """Gives the two scripts of the tiers this look's colours under its name."""
    tiers.PALETTES[name] = (look.body, look.inside, look.shadow)
    key = f"_{name}"
    darkest, *_, lightest = look.body
    decorative.RAMP[key] = look.body[1:]
    decorative.OTHER_BODY[key] = [darkest]
    decorative.GROOVE[key] = look.mortar[1]
    decorative.RUNE[key], decorative.RUNE_SHADOW[key] = look.rune, look.rune_shadow
    decorative.SEEP[key] = [look.mortar[i] for i in (4, 3, 2, 1)]
    decorative.TONES[key] = dict(zip("CTLAMBRSs", [look.body[i] for i in (6, 5, 4, 4, 3, 2, 2, 1, 0)]))
    decorative.MORTAR[key] = [look.mortar[i] for i in (4, 3, 2, 1)]


def opening(base: str, name: str) -> Image.Image:
    result = tiers.opening(base, name)
    for y, row in enumerate(tiers.OPENINGS[base].split()):
        for x, cell in enumerate(row):
            if cell == "+":
                result.putpixel((x, y), LOOKS[name].lip + (255,))
    return result


def draw(name: str, look: Look) -> dict:
    """Every texture of the look by file name, in the folder its tier versions are in."""
    teach(name, look)
    BRICKS[name]().save(tiers.ASSETS / f"seared_bricks_{name}.png")
    own, key = own_drawings(name), f"_{name}"
    wall = {base: opening(base, name) for base in tiers.OPENINGS}
    wall["seared_tank_top"] = tiers.tank_top(name)
    wall |= {base: tiers.fitting(base, name) for base in tiers.FITTINGS}
    wall |= {base: own.get(base) or tiers.pattern(base, name) for base in tiers.PATTERNS if base.startswith("seared_")}
    more = {base: decorative.paint_relief(plan(), seed, key) for base, (plan, seed) in decorative.RELIEFS.items()}
    more |= {base: decorative.paint_plan(plan(), seed, key) for base, (plan, seed) in decorative.PLANS.items()}
    more |= {f"seared_runes_{letter}": decorative.paint_rune(letter, key) for letter in decorative.RUNES}
    more["seared_scales"] = decorative.scales(key)
    more |= {base: image for base, image in own.items() if base not in wall}
    return {tiers.ASSETS / f"{base}_{name}.png": image for base, image in wall.items()} \
        | {tiers.ENERGIZED_ASSETS / f"{base}_{name}.png": image for base, image in more.items()}


def main() -> None:
    for name, look in LOOKS.items():
        textures = draw(name, look)
        for path, image in textures.items():
            image.save(path)
        print(f"wrote {len(textures) + 1} textures for {name}")


if __name__ == "__main__":
    main()
