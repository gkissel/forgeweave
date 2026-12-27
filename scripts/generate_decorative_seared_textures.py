"""Draws the thirteen decorative seared blocks of issue #1476, one texture per smeltery tier.

Original Forgeweave art: no pixel comes from upstream, so NOTICE.md has no row for these files. The
colours are the ones the designer used for the brick of each tier (`seared_bricks.png` and
`seared_bricks_<tier>.png`), and the mortar is read off those bricks. The four runes are the letters
M, A, G and E of the enchanting table's alphabet, drawn here and not copied from the game's font.

The maintainer approved these pixels, so this script has to go on producing them exactly. There are three
ways of shading because the blocks were drawn in three rounds:

- `relief`: a height per pixel plus a little noise, for the long bricks, frame, chiseled stone, weave,
  herringbone, brace and runes;
- `scales`: overlapping scales with the tier's colour running through the gaps;
- `plan`: one hand-picked tone per pixel and flat faces, for the pillar, rope trim, honeycomb, riveted
  plate and smooth courses.

Usage: python3 scripts/generate_decorative_seared_textures.py
Requires Pillow (`pip install pillow`).
"""
from collections import deque
from pathlib import Path
from zlib import crc32

from PIL import Image

TEXTURES = Path(__file__).resolve().parent.parent / "src/main/resources/assets/forgeweave/textures"
BRICKS = TEXTURES / "derived/block"
OUTPUT = TEXTURES / "block"

SIZE = 16
SPAN = range(SIZE)
PIXELS = [(x, y) for x in SPAN for y in SPAN]
TIERS = ["", "_nether", "_end", "_deep"]


def greys(*values: int) -> list:
    return [(v, v, v) for v in values]


# Stone from shadow to light, read off the designer's bricks.
RAMP = {
    "": greys(47, 54, 57, 59, 61, 66, 76, 82, 88),
    "_nether": [(38, 16, 20), (41, 21, 25), (48, 24, 28), (56, 24, 30), (62, 30, 36), (68, 36, 42)],
    "_end": [(214, 214, 149), (221, 228, 165), (232, 244, 178), (236, 251, 175), (238, 246, 201)],
    "_deep": [(56, 55, 55), (65, 65, 65), (75, 76, 79), (88, 88, 88), (110, 110, 110)],
}
# The brick's other body colours. Whatever is in neither list is its mortar.
OTHER_BODY = {"": greys(60, 65, 77, 98, 117)}
OTHER_BODY_ABOVE_STANDARD = [(38, 18, 23), (46, 23, 27), (50, 28, 36), (59, 27, 32)]
# A joint that stays dark. In the Nether only the mortar and the runes glow.
GROOVE = {"": (38, 38, 38), "_nether": (28, 26, 27), "_end": (198, 155, 182), "_deep": (17, 27, 33)}
# The Deep brick's few lit joints.
SPECK = (41, 223, 235)


def noise(seed: str, x: int, y: int) -> float:
    return (crc32(f"{seed}{x},{y}".encode()) % 1000) / 1000 - .5


def brick(tier: str) -> Image.Image:
    return Image.open(BRICKS / f"seared_bricks{tier}.png").convert("RGB")


def square(a: tuple, b: tuple) -> int:
    return (a[0] - b[0]) ** 2 + (a[1] - b[1]) ** 2


def box(x0: int, y0: int, x1: int, y1: int) -> list:
    return [(x, y) for y in range(y0, y1 + 1) for x in range(x0, x1 + 1)]


# ------------------------------------------------------------------------------------- relief

class Relief:
    """A 16x16 plan: per pixel a kind ("." stone, "J" mortar, "G" groove, "A" rune, "S" its shadow) and a
    height from 0 (shadow) to 1 (light)."""

    def __init__(self) -> None:
        self.kind = {at: "." for at in PIXELS}
        self.height = {at: .5 for at in PIXELS}
        self.shaded = set()  # heights set by hand, which bevel() leaves alone

    def mark(self, kind: str, pixels: list) -> None:
        for x, y in pixels:
            self.kind[x % SIZE, y % SIZE] = kind

    def shade(self, height: float, x: int, y: int) -> None:
        self.kind[x, y] = "."
        self.height[x, y] = height
        self.shaded.add((x, y))

    def edge(self) -> "Relief":
        """Mortar along the bottom and the right, where the designer's brick has its own."""
        self.mark("J", [(i, 15) for i in SPAN] + [(15, i) for i in SPAN])
        return self

    def bevel(self) -> "Relief":
        """Light on the top of every stone and shadow on its foot, wrapping round the block."""
        def solid(x: int, y: int) -> bool:
            return self.kind[x % SIZE, y % SIZE] == "."

        for (x, y), kind in self.kind.items():
            if kind != "." or (x, y) in self.shaded:
                continue
            up = next((i for i in range(1, 9) if not solid(x, y - i)), 9)
            down = next((i for i in range(1, 9) if not solid(x, y + i)), 9)
            height = .5
            height += {1: .26, 2: .08}.get(up, 0)
            height -= {1: .28, 2: .10}.get(down, 0)
            height += 0 if solid(x - 1, y) else .08
            height -= 0 if solid(x + 1, y) else .10
            self.height[x, y] = height
        return self


def long_bricks() -> Relief:
    a = Relief()
    a.mark("J", [(x, y) for x in SPAN for y in (7, 15)])
    a.mark("G", [(x, y) for x in SPAN for y in (3, 11)])
    for y0, x in ((0, 5), (4, 12), (8, 1), (12, 9)):
        a.mark("J", [(x, y0 + i) for i in range(3)])
    return a.bevel()


def frame() -> Relief:
    a = Relief().edge()
    for x, y in box(0, 0, 14, 14):
        depth, lit = min(x, y, 14 - x, 14 - y), x + y < 14
        if x + y == 14 and depth < 3:
            a.shade(.5, x, y)
        elif depth == 3:
            a.mark("G", [(x, y)])
        else:
            light, dark = {0: (.95, .32), 1: (.70, .45), 2: (.55, .25), 4: (.12, .62)}.get(depth, (.45, .45))
            a.shade(light if lit else dark, x, y)
    for cx, sx in ((3, 1), (11, -1)):  # the corners of the groove are mortar
        for cy, sy in ((3, 1), (11, -1)):
            a.mark("J", [(cx + sx * i, cy) for i in range(3)] + [(cx, cy + sy * i) for i in range(3)])
    return a


def chiseled_stone() -> Relief:
    """A low four-sided pyramid inside a diamond of mortar."""
    a = Relief().edge()
    for x, y in box(0, 0, 14, 14):
        dx, dy = x - 7, y - 7
        d = abs(dx) + abs(dy)
        if d == 7:
            a.mark("J", [(x, y)])
        elif d == 0:
            a.shade(.95, x, y)
        elif d < 7:
            upright = abs(dy) >= abs(dx)
            a.shade((.92 if dy < 0 else .22) if upright else (.70 if dx < 0 else .40), x, y)
        elif x in (0, 14) or y in (0, 14):
            a.shade(.78 if y == 0 or x == 0 else .30, x, y)
        else:
            a.shade(.5, x, y)
    return a


def weave() -> Relief:
    a = Relief()
    for cx in (0, 8):
        for cy in (0, 8):
            flat = (cx + cy) % 16 == 0
            a.mark("J", [(cx + 7, cy + i) for i in range(8)] + [(cx + i, cy + 7) for i in range(8)])
            for i in range(7):
                for j in range(7):
                    along, across = (i, j) if flat else (j, i)
                    if across == 3:
                        a.mark("G", [(cx + i, cy + j)])
                        continue
                    height = ((.88, .62, .36) if flat else (.74, .58, .34))[across % 4]
                    if along in (0, 6):  # the strip dips under its neighbour
                        height -= .22
                    a.shade(height, cx + i, cy + j)
    return a


def herringbone() -> Relief:
    a = Relief()
    for i in range(4):
        for j in range(4):
            k, x, y = (i - j) % 4, 4 * i, 4 * j
            foot, side = [(x + n, y + 3) for n in range(4)], [(x + 3, y + n) for n in range(4)]
            if k < 2:
                a.mark("G", foot)
                a.mark("J", side if k == 1 else [])
            else:
                a.mark("J", side + (foot if k == 2 else []))
    return a.bevel()


def brace() -> Relief:
    a = Relief().edge()
    for x, y in box(0, 0, 14, 14):
        dx, dy = x - 7, y - 7
        ring, off = max(abs(dx), abs(dy)), abs(abs(dx) - abs(dy))
        if ring == 2:
            a.mark("G", [(x, y)])
        elif ring < 2:
            a.shade(.95 if dx + dy < 0 else .6 if dx + dy == 0 else .35, x, y)
        elif off == 0:
            a.shade(.85, x, y)
        elif off == 1:
            a.shade(.60 if (abs(dy) > abs(dx)) == (dy > 0) else .72, x, y)
        elif off == 2:
            a.mark("J" if abs(dx) > abs(dy) else "G", [(x, y)])
        else:
            a.shade(.36 if dy < 0 else .46, x, y)
    return a


RUNES = {
    "a": ["....XXXX.", "...XX..XX", "...XX..XX", "...XX....", "...XX....", "...XX....", "XX.XX....", "XX.XX....", ".XXX....."],
    "e": ["XX.......", "XX.......", "XX.......", "XX.....XX", "XX.....XX", "XX.......", "XX.......", "XXXXXXX..", "XXXXXXX.."],
    "g": [".......XX", ".......XX", ".......XX", "XXXXXXXXX", "XXXXXXXXX", ".......XX", ".......XX", ".......XX", ".......XX"],
    "m": [".......XX", ".......XX", ".......XX", "XX.....XX", "XX.....XX", ".......XX", ".......XX", "..XXXXXXX", "..XXXXXXX"],
}
# A rune from top to bottom, and the shadow it throws down and to the right.
RUNE = {
    "": greys(117, 98, 88, 82),
    "_nether": [(241, 203, 92), (232, 177, 74), (219, 129, 40), (206, 84, 15)],
    "_end": [(178, 119, 150), (170, 86, 126), (154, 53, 115), (154, 53, 115)],
    "_deep": [(10, 147, 160), (10, 147, 160), (7, 96, 111), (7, 96, 111)],
}
# The standard runes were drawn and approved with the mortar of the brick before #1393 in this one stretch.
RUNE_JOINT = dict(zip(range(9, 15), greys(85, 85, 46, 46, 46, 28)))
RUNE_SHADOW = {"": (26, 26, 26), "_nether": (28, 26, 27), "_end": (214, 214, 149), "_deep": (13, 18, 23)}


def rune(letter: str) -> Relief:
    a = Relief().edge()
    for x, y in box(0, 0, 14, 14):
        depth, lit = min(x, y, 14 - x, 14 - y), x + y < 14
        light, dark = {0: (.92, .28), 1: (.10, .62)}.get(depth, (.42, .42))
        a.shade(light if lit else dark, x, y)
    cells = [(3 + x, 3 + y) for y, row in enumerate(RUNES[letter]) for x, cell in enumerate(row) if cell == "X"]
    a.mark("S", [(x + 1, y + 1) for x, y in cells if (x + 1, y + 1) not in cells])
    a.mark("A", cells)
    for x, y in cells:
        a.height[x, y] = (y - 3) / 8
    return a


def paint_rune(letter: str, tier: str) -> Image.Image:
    result = paint_relief(rune(letter), f"rune_{letter}", tier)
    for y, colour in RUNE_JOINT.items() if not tier else ():
        result.putpixel((15, y), colour + (255,))
    return result


def paint_relief(a: Relief, seed: str, tier: str) -> Image.Image:
    source, ramp = brick(tier), RAMP[tier]
    body = set(ramp) | set(OTHER_BODY.get(tier, OTHER_BODY_ABOVE_STANDARD))
    mortar = {at: source.getpixel(at) for at in PIXELS if source.getpixel(at) not in body}
    plain = {at: colour for at, colour in mortar.items() if colour != SPECK}
    result = Image.new("RGBA", (SIZE, SIZE))
    for at, kind in a.kind.items():
        if kind == "J":
            colour = plain[min(plain, key=lambda m: (square(m, at), m))]
        elif kind == "G":
            colour = GROOVE[tier]
        elif kind == "S":
            colour = RUNE_SHADOW[tier]
        elif kind == "A":
            colour = RUNE[tier][min(3, int(a.height[at] * 4))]
        else:
            height = a.height[at] + noise(seed, *at) * .26
            colour = ramp[max(0, min(len(ramp) - 1, int(height * len(ramp))))]
        result.putpixel(at, colour + (255,))
    if tier == "_deep":
        joints = [at for at, kind in a.kind.items() if kind == "J"]
        for speck in (at for at, colour in mortar.items() if colour == SPECK):
            nearest = min(joints, key=lambda at: square(at, speck))
            if square(nearest, speck) <= 9:
                result.putpixel(nearest, SPECK + (255,))
    return result


# ------------------------------------------------------------------------------------- scales

# What shows in the gap under a scale: brightest at its tip, then fading along its edges.
SEEP = {
    "": greys(26, 26, 26, 38, 38),
    "_nether": [(241, 203, 92), (225, 150, 54), (213, 108, 26), (202, 75, 11)],
    "_end": [(154, 53, 115), (154, 53, 115), (170, 86, 126), (178, 119, 150)],
    "_deep": [(41, 223, 235), (10, 147, 160), (7, 96, 111), (5, 42, 50)],
}


def scales(tier: str) -> Image.Image:
    """Two rows of scales seven pixels wide, each row lying over the one below it."""
    def inside(dx: int, up: int) -> bool:
        return up >= 0 and abs(dx) <= min(up, 3)

    height, gap = {}, {}
    for row in (3, 2, 1, 0, -1):  # from the bottom up, since the upper row covers the lower
        tip = 8 * row + 6
        for cx in (3, 11, 19, -5) if row % 2 == 0 else (7, 15, -1):
            for up in range(-1, 13):
                for dx in range(-4, 5):
                    at = cx + dx, tip - up
                    if not (0 <= at[0] < SIZE and 0 <= at[1] < SIZE):
                        continue
                    if inside(dx, up):
                        gap.pop(at, None)
                        value = {-3: .52, -2: .50, -1: .46, 0: .74, 1: .34, 2: .30, 3: .24}[dx]
                        if not inside(dx, up - 1):  # the rim
                            value = .99 if dx <= 0 else .70
                        elif abs(dx) == 3:
                            value += .12
                        height[at] = value
                    elif inside(dx, up + 1) or inside(dx - 1, up) or inside(dx + 1, up):
                        height.pop(at, None)
                        gap[at] = abs(dx) if up < 3 else 99  # 99: the straight gap between two scales
    result = Image.new("RGBA", (SIZE, SIZE))
    ramp = RAMP[tier] + (greys(98) if not tier else [])
    for (x, y), value in height.items():
        for up, drop in ((1, .34), (2, .16)):  # the shadow of the scale above
            if gap.get((x, (y - up) % SIZE), 99) < 4:
                value -= drop
                break
        value += noise("escama", x, y) * .08
        result.putpixel((x, y), ramp[max(0, min(len(ramp) - 1, int(value * len(ramp))))] + (255,))
    for (x, y), distance in gap.items():
        if distance == 99:
            distance = next((i for i in range(1, 9) if gap.get((x, (y - i) % SIZE)) == 0), 9)
        result.putpixel((x, y), (SEEP[tier][distance] if distance < 4 else GROOVE[tier]) + (255,))
    return result


# --------------------------------------------------------------------------------------- plan

# Tones by letter: Corner, Top, Left, Alight, Middle, Below, Right and Shadow; "s" is a cast shadow.
TONES = {
    "": dict(zip("CTLAMBRS", greys(88, 76, 66, 66, 61, 57, 54, 47))),
    "_nether": dict(zip("CTLAMBRS", [(68, 36, 42), (68, 36, 42), (62, 30, 36), (56, 24, 30), (48, 24, 28), (46, 23, 27),
                                     (41, 21, 25), (38, 16, 20)])),
    "_end": dict(zip("CTLAMBRS", [(238, 246, 201), (238, 246, 201), (236, 251, 175), (236, 251, 175), (232, 244, 178),
                                  (221, 228, 165), (221, 228, 165), (214, 214, 149)])),
    "_deep": dict(zip("CTLAMBRS", [(110, 110, 110), (110, 110, 110), (88, 88, 88), (88, 88, 88), (75, 76, 79),
                                   (65, 65, 65), (65, 65, 65), (56, 55, 55)])),
}
for tier_, tones in TONES.items():
    tones["s"] = GROOVE["_end"] if tier_ == "_end" else tones["S"]  # the End's own shadow is lost on pale stone
# Mortar ("#") from the crossing of two joints outwards; "=" is a groove.
MORTAR = {
    "": greys(38),
    "_nether": [(241, 203, 92), (232, 177, 74), (225, 150, 54), (219, 129, 40), (213, 108, 26), (206, 84, 15), (202, 75, 11)],
    "_end": [(154, 53, 115), (170, 86, 126), (178, 119, 150), (198, 155, 182), (223, 203, 217)],
    "_deep": [(17, 27, 33), (17, 27, 33), (5, 42, 50), (17, 27, 33), (13, 18, 23)],
}


def plan(cell, edge: bool = True) -> dict:
    result = {(x, y): cell(x, y) for x, y in PIXELS}
    if edge:
        result.update({at: "#" for i in SPAN for at in ((i, 15), (15, i))})
    return result


def pillar() -> dict:
    return plan(lambda x, y: "LTAR=LTAMR=LTAR#"[x], False)


def pillar_top() -> dict:
    def cell(x: int, y: int) -> str:
        dx, dy = abs(x - 7), abs(y - 7)
        octagon = max(dx, dy, (dx + dy) * 2 // 3)
        if octagon == 5:
            return "T" if x + y < 14 else "S"
        return "=" if octagon == 6 else "B" if octagon > 6 else "."
    return plan(cell)


def rope_trim() -> dict:
    def cell(x: int, y: int) -> str:
        if y in (3, 11):
            return "="
        if y < 3 or y > 11:
            return "TMS"[y % 12] if y < 15 else "#"
        twist = (x + y - (y == 4) + (y == 10)) % 8
        return "=" if twist == 7 else ("RMAAMBR" if y in (4, 10) else "BATTAMR")[twist]
    return plan(cell, False)


def honeycomb() -> dict:
    result = {at: "." for at in PIXELS}
    for ox in (0, 8):
        for vx, y0 in ((7, 0), (3, 8)):
            for y in range(3, 8):
                result[(ox + vx) % SIZE, y0 + y] = "#"
            for i in range(3):
                result[(ox + vx - 1 - i) % SIZE, y0 + 2 - i] = "#"
                result[(ox + vx + 1 + i) % SIZE, y0 + 2 - i] = "#"
    return result


def riveted_plate() -> dict:
    def cell(x: int, y: int) -> str:
        for cx in (2, 11):
            for cy in (2, 11):
                a, b = x - cx, y - cy
                if a in (0, 1) and b in (0, 1):
                    return "CTM"[a + b]
                if a in (0, 1, 2) and b in (0, 1, 2):
                    return "s"
        if (x, y) == (0, 0):
            return "C"
        if min(x, y, 14 - x, 14 - y) == 0:
            if x + y == 14:
                return "M"
            return ("T" if y == 0 else "L") if x + y < 14 else ("S" if y == 14 else "R")
        return "."
    return plan(cell)


def smooth_courses() -> dict:
    return plan(lambda x, y: "=" if y == 7 else "#" if y == 15 else ".", False)


def crossing_distance(joints: set) -> dict:
    """How far each mortar pixel is from the nearest corner or crossing, wrapping round the block."""
    def at(x: int, y: int) -> bool:
        return (x % SIZE, y % SIZE) in joints

    starts = [(x, y) for x, y in joints if (at(x - 1, y) or at(x + 1, y)) and (at(x, y - 1) or at(x, y + 1))]
    distance, todo = {start: 0 for start in starts}, deque(starts)
    while todo:
        x, y = todo.popleft()
        for dx, dy in box(-1, -1, 1, 1):
            step = (x + dx) % SIZE, (y + dy) % SIZE
            if step in joints and step not in distance:
                distance[step] = distance[x, y] + 1
                todo.append(step)
    return {joint: distance.get(joint, 3) for joint in joints}


def paint_plan(cells: dict, seed: str, tier: str) -> Image.Image:
    tones, mortar = TONES[tier], MORTAR[tier]
    steps = crossing_distance({at for at, cell in cells.items() if cell == "#"})
    # The honeycomb is all mortar, so where mortar glows it takes only the dim end.
    dim = 3 if seed == "honeycomb" and tier in ("_nether", "_end") else 0

    def solid(x: int, y: int) -> bool:
        return cells[x % SIZE, y % SIZE] not in "#="

    def stone(x: int, y: int) -> str:
        up, left, down, right = solid(x, y - 1), solid(x - 1, y), solid(x, y + 1), solid(x + 1, y)
        if not up and not left:
            return "C"
        if not down:
            return "S" if up else "T"
        if not up:
            return "T" if right else "A"
        if not right:
            return "R"
        if not left:
            return "L"
        stain = crc32(f"{seed}{(x + (y * 5) % 16) // 3 % 6},{y}".encode()) % 100
        return "A" if stain < 14 else "B" if stain > 91 else "M"

    result = Image.new("RGBA", (SIZE, SIZE))
    for (x, y), cell in cells.items():
        if cell == "#":
            colour = mortar[min(len(mortar) - 1, steps[x, y] + dim)]
        elif cell == "=":
            colour = GROOVE[tier]
        else:
            colour = tones[stone(x, y) if cell == "." else cell]
        result.putpixel((x, y), colour + (255,))
    if tier == "_deep":
        joints, source = [at for at, cell in cells.items() if cell in "#="], brick(tier)
        for speck in ((x, y) for y in SPAN for x in SPAN if source.getpixel((x, y)) == SPECK):
            nearest = min(joints, key=lambda at: square(at, speck))
            if square(nearest, speck) <= 4:
                result.putpixel(nearest, SPECK + (255,))
    return result


# --------------------------------------------------------------------------------------------

# File name: the drawing and the seed of its noise. The seeds are the names the drawings were approved under.
RELIEFS = {
    "seared_long_bricks": (long_bricks, "long_bricks"),
    "seared_frame": (frame, "framed"),
    "seared_chiseled_stone": (chiseled_stone, "chiseled"),
    "seared_weave": (weave, "weave"),
    "seared_herringbone": (herringbone, "herringbone"),
    "seared_brace": (brace, "braced"),
}
PLANS = {
    "seared_pillar": (pillar, "pillar"),
    "seared_pillar_top": (pillar_top, "pillar_top"),
    "seared_rope_trim": (rope_trim, "trim"),
    "seared_honeycomb": (honeycomb, "honeycomb"),
    "seared_riveted_plate": (riveted_plate, "riveted"),
    "seared_smooth_courses": (smooth_courses, "courses"),
}


def main() -> None:
    for tier in TIERS:
        images = {name: paint_relief(draw(), seed, tier) for name, (draw, seed) in RELIEFS.items()}
        images |= {name: paint_plan(draw(), seed, tier) for name, (draw, seed) in PLANS.items()}
        images |= {f"seared_runes_{letter}": paint_rune(letter, tier) for letter in RUNES}
        images["seared_scales"] = scales(tier)
        for name, image in images.items():
            image.save(OUTPUT / f"{name}{tier}.png")
            print(f"wrote {name}{tier}.png")


if __name__ == "__main__":
    main()
