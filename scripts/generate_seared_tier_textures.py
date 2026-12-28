"""Builds the smeltery's wall and floor textures so every block matches the brick of its tier.

Each block a smeltery wall or floor accepts carries a `tier` blockstate (SearedTier), so it needs one
texture per tier. The designer drew one brick per tier (`seared_bricks.png` and `seared_bricks_<tier>.png`).
The End's colours are read off its brick, specks and all. To change that tier, edit `seared_bricks_end.png`
and run this script and `generate_decorative_seared_textures.py`; END_FIRE is the core's fire and the holes.
Everything else is made here from the brick:

- openings (glass, tank side, gauge, window, drain): the brick itself with a hole cut in it, after the
  designer's own `seared_tank_side_nether.png`;
- fittings (duct, chute, and the furnace and reservoir fronts, which have one tier only): upstream's
  fitting lifted off upstream's brick and set on this one;
- tank tops: the designer's Nether tank top in the tier's colours;
- patterns (cobblestone, paver and the rest, plus the faucet and the channel's arrows): upstream's
  pattern in the tier's colours. The standard tier keeps upstream's file;
- the Standard Core's idle front, the End Core, and the energized tank's battery on the brick;
- the press of the seared Caster and of the Alloy Caster, and the Caster Hub's mouth and spouts, drawn
  here on the tier's brick (original art, in `textures/block/`).

Mortar is never invented: every mortar pixel takes the colour of the nearest mortar pixel of the tier's
brick, so a glow fades at the same place on every block and joints meet at the edges.

Upstream's pixels are read from the Legacy pack, where the files replaced here moved, so the script can
be run any number of times. NOTICE.md has a row for the patterns, the fittings and everything on the
standard brick. The openings and tank tops of the upper tiers are original and have none.

Usage: python3 scripts/generate_seared_tier_textures.py
Requires Pillow (`pip install pillow`).
"""
from bisect import bisect_left, bisect_right
from pathlib import Path
from zlib import crc32

from PIL import Image

RESOURCES = Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS = RESOURCES / "assets/forgeweave/textures/derived/block"
ENERGIZED_ASSETS = RESOURCES / "assets/forgeweave/textures/block"
# Upstream's own pixels for everything this script replaced at the default path.
UPSTREAM = RESOURCES / "resourcepacks/legacy/assets/forgeweave/textures/derived/block"


def luma(colour: tuple) -> float:
    return .3 * colour[0] + .59 * colour[1] + .11 * colour[2]


def tones(text: str) -> list:
    return [tuple(int(colour[i:i + 2], 16) for i in (0, 2, 4)) for colour in text.split()]


# The End's brick, sorted into stone and mortar. Mortar is any clearly green pixel.
END_PIXELS = [p[:3] for p in Image.open(ASSETS / "seared_bricks_end.png").convert("RGBA").get_flattened_data()]
END_STONE = sorted((p for p in END_PIXELS if p[1] <= p[0] + 20), key=lambda p: (luma(p), p))
END_GREENS = sorted({p for p in END_PIXELS if p[1] > p[0] + 20}, key=lambda p: (luma(p), p))
# Six steps of the mortar from dark to light, for the blocks that draw their own joints.
END_MORTAR = [END_GREENS[i * (len(END_GREENS) - 1) // 5] for i in range(6)]
# The stone in seven steps from dark to light, each with every colour the designer gave it, and one colour
# per step to draw with. `end_grain` then puts the other colours back.
END_STEPS = [[] for _ in range(7)]
for stone_ in END_STONE:
    place = (luma(stone_) - luma(END_STONE[0])) / (luma(END_STONE[-1]) - luma(END_STONE[0]))
    END_STEPS[min(6, int(place * 7))].append(stone_)
# A step no stone fell in borrows the nearest one's colours, so an edited brick never breaks the script.
END_STEPS = [step or min(filter(None, END_STEPS), key=lambda s: abs(END_STEPS.index(s) - i)) for i, step in enumerate(END_STEPS)]
END_BODY = [step[len(step) // 2] for step in END_STEPS]


def end_grain(image: Image.Image, seed: str) -> Image.Image:
    """Swaps each stone pixel for one of the brick's own colours just as light, pink and green specks included."""
    for x, y in ((x, y) for y in range(16) for x in range(16)):
        colour = image.getpixel((x, y))[:3]
        if colour in END_BODY:
            step = END_STEPS[END_BODY.index(colour)]
            image.putpixel((x, y), step[crc32(f"{seed}{x},{y}".encode()) % len(step)] + (255,))
    return image


# The core's fire from dark to light. The first two are the shadow and the inside of every hole in the tier.
END_FIRE = tones("0b231c 14382c 17a06c 3cf0a4 a6ff8e f6ffcc")

# Brick-body colours read off each brick, darkest first (every other colour in a brick is its mortar),
# then the inside of a hole and the shadow its top and left edges cast.
PALETTES = {
    "standard": (
        [(47, 47, 47), (54, 54, 54), (57, 57, 57), (59, 59, 59), (60, 60, 60), (61, 61, 61), (65, 65, 65), (66, 66, 66),
         (76, 76, 76), (77, 77, 77), (82, 82, 82), (88, 88, 88), (98, 98, 98), (117, 117, 117)],
        (26, 26, 26), (10, 10, 10)),
    "nether": (
        [(38, 16, 20), (38, 18, 23), (41, 21, 25), (46, 23, 27), (48, 24, 28),
         (56, 24, 30), (50, 28, 36), (59, 27, 32), (62, 30, 36), (68, 36, 42)],
        (28, 26, 27), (10, 9, 9)),
    "end": (
        list(dict.fromkeys(END_STONE)), END_FIRE[1], END_FIRE[0]),
    "deep": (
        [(56, 55, 55), (65, 65, 65), (75, 76, 79), (88, 88, 88), (110, 110, 110)],
        (17, 27, 33), (8, 12, 16)),
}
# The lit lip of an opening is the brick's lightest body colour. The standard brick's lightest pixels are
# only the glint on its corner, too bright for a whole lip, so that tier names its own.
STANDARD_LIP = (94, 94, 94)
MORTAR_MAX = 38  # upstream's greys up to here are joints

# The Deep brick's few lit joints. They go on the nearest joint of the block instead of spreading.
SPECK = (41, 223, 235)
SPECK_REACH = 3

# The designer's own files, which this script reads but never writes.
HAND_DRAWN = {"seared_bricks_nether", "seared_bricks_end", "seared_bricks_deep",
              "seared_tank_side_nether", "seared_tank_top_nether"}

# The End Core's mouth and vents on that brick, cold and burning: `u` to `z` are END_FIRE.
END_CORE_COLD = """
................
....uuuuuu......
...uuvvvvvv.....
...uvvvvvvvv....
..uvvvvvvvvvv...
...vvvvvvvvv....
................
................
................
....uu......u...
................
..uuuuu....uuu..
................
..uuu.......uu..
................
................"""
END_CORE_BURNING = """
................
....uuwuuv......
...uwvxwuxv.....
...wxwyxwyxw....
..wxyxzyxzyxw...
...yzyzzyzzy....
................
................
................
....xy......y...
................
..wyzyw....wyw..
................
..wxw.......wx..
................
................"""

# Whole-surface patterns: upstream's greys recoloured per tier. Standard keeps upstream's file.
PATTERNS = [
    "seared_stone", "seared_cobblestone", "seared_paver", "seared_cracked_bricks",
    "seared_fancy_bricks", "seared_square_bricks", "seared_triangle_bricks", "seared_small_bricks",
    "seared_road", "seared_tile", "seared_creeper",
    "faucet", "channel_in", "channel_out",
]

# A fitting on a brick wall: upstream drew these over its own brick, so whatever differs from that
# brick is the fitting. It is lifted off and set on the tier's brick.
FITTINGS = ["seared_duct_front", "seared_chute_side", "seared_chute_top"]
# Upstream left the wall showing through the duct's ring; one dark hole reads better on loud brick.
DUCT_HOLE = (6, 6, 10, 10)
# The same, for blocks that only exist at the standard tier.
STANDARD_FITTINGS = [
    "seared_furnace_controller_front_active", "seared_furnace_controller_front_inactive",
    "seared_reservoir_controller_front_active", "seared_reservoir_controller_front_inactive",
]

# The energized tank (`textures/block/`, original art): a battery let into the tier's brick. `A` to `F`
# are its iron frame from lit to shadow, `W` to `Y` the charge from bright to dark, `k` the gap between
# two cells and `.` the brick. The charge is red, or blue while overdrive is on.
IRON = [(211, 214, 217), (185, 189, 193), (151, 156, 161), (123, 128, 134), (98, 103, 109), (67, 71, 76)]
RED = [(255, 196, 176), (244, 74, 58), (178, 26, 30)]
BLUE = [(222, 248, 255), (96, 200, 255), (34, 112, 232)]
BATTERY_SIDE = """
................
................
....AABAABAC....
....ACCCCCDE....
....ACWXXXDE....
....BCXYYYDE....
....ACkkkkDE....
....ACWXXXDE....
....BCXYYYDE....
....ACkkkkDE....
....ACWXXXDE....
....BCXYYYDE....
....CDDDDDEE....
....EFFEFFFF....
................
................"""
BATTERY_TOP = """
................
................
................
................
....AABAABAC....
....ACCCCCDE....
....ACWXXXDE....
....BCXXXYDE....
....ACXXYYDE....
....ACXYYYDE....
....CDDDDDEE....
....EFFEFFFF....
................
................
................
................"""
ENERGIZED = {
    "energized_tank_side": (BATTERY_SIDE, RED),
    "energized_tank_side_overdrive": (BATTERY_SIDE, BLUE),
    "energized_tank_top": (BATTERY_TOP, RED),
    "energized_tank_top_overdrive": (BATTERY_TOP, BLUE),
}

# The Caster's press: iron and gold from light to dark, and the melt in the cast from dull to white-hot.
PRESS_IRON = [(211, 214, 217), (185, 189, 193), (151, 156, 161), (123, 128, 134), (98, 103, 109), (67, 71, 76)]
PRESS_GOLD = [(253, 245, 95), (250, 214, 74), (233, 177, 21), (220, 150, 19), (178, 100, 17)]
PRESS_MELT = {
    "standard": [(223, 45, 16), (217, 125, 36), (227, 162, 8)],
    "nether": [(204, 68, 9), (238, 154, 42), (243, 207, 96)],
    "end": [END_FIRE[2], END_FIRE[3], END_FIRE[5]],
    "deep": [(7, 96, 111), (43, 224, 238), (165, 247, 251)],
}
PRESS_STROKE = [0, 2, 3]  # how far the head is down in each frame of the working Caster

# The Alloy Caster is the same press with a tank window on each side and one on top. The game draws the
# real fluids behind the windows and the mould (AlloyCasterBlockEntityRenderer), so they are holes.
ALLOY_STROKE = [0, 1, 3]
ALLOY_WINDOWS = [(1, 5, 2, 10), (13, 5, 14, 10), (4, 1, 10, 2)]  # x0, y0, x1, y1
ALLOY_MELT = (6, 10, 9, 10)

# The Caster Hub: one mouth over three spouts. The fourth colour of its glow, between the first two of
# PRESS_MELT, and which spouts run in each frame while a Caster works.
HUB_GLOW = {"standard": (217, 85, 36), "nether": (224, 112, 26), "deep": (10, 147, 160),
            "end": tuple(sum(pair) // 2 for pair in zip(END_FIRE[2], END_FIRE[3]))}
HUB_SPOUTS = [2, 6, 10]
HUB_FLOW = [(True, False, True), (True, True, True)]

# Openings cut in the tier's brick, the way the designer's `seared_tank_side_nether.png` is: `.` is
# see-through, `o` a dark hole and `+` a lit lip. Two pixels of brick are left all round, so
# the frame carries the wall's mortar line.
PORTHOLE = """
################
################
####........####
###..........###
##............##
##............##
##............##
##............##
##............##
##............##
##............##
##............##
###..........###
####........####
################
################"""
SLOT = """
################
################
#######..#######
######....######
######....######
######....######
######....######
######....######
######....######
######....######
######....######
######....######
######....######
#######..#######
################
################"""
GAUGE = """
################
################
###..........###
###..........###
###..........###
#####......#####
###..........###
###..........###
#####......#####
###..........###
#####......#####
###..........###
###..........###
###..........###
################
################"""
WINDOW = """
################
################
######....######
#####......#####
####........####
####........####
####........####
####........####
####........####
####........####
####........####
####........####
#####......#####
######....######
################
################"""
DRAIN_FRONT = """
################
################
################
################
################
######oooo######
#####oooooo+####
#####oooooo+####
#####oooooo+####
#####oooooo+####
######oooo#+####
######+++++#####
################
################
################
################"""
DRAIN_BACK = """
################
################
################
###ooooooooo####
###ooooooooo+###
###ooooooooo+###
###ooooooooo+###
###ooooooooo+###
###ooooooooo+###
###ooooooooo+###
###ooooooooo+###
###ooooooooo+###
####+++++++++###
################
################
################"""
OPENINGS = {
    "seared_glass": PORTHOLE, "seared_window_top": PORTHOLE, "seared_tank_side": SLOT,
    "seared_gauge_side": GAUGE, "seared_window_side": WINDOW,
    "seared_drain_front": DRAIN_FRONT, "seared_drain_back": DRAIN_BACK,
}

SIZE = 16
GLOW = 128  # red channel: above it, the Nether tank top is glowing mortar
PIXELS = [(x, y) for y in range(SIZE) for x in range(SIZE)]


def load(path: Path) -> Image.Image:
    return Image.open(path).convert("RGBA")


def save(image: Image.Image, name: str) -> None:
    image.save(ASSETS / f"{name}.png")
    print(f"wrote {name}.png")


def brick(tier: str) -> Image.Image:
    return load(ASSETS / f"seared_bricks{suffix(tier)}.png")


def suffix(tier: str) -> str:
    return "" if tier == "standard" else f"_{tier}"


def is_grey(pixel: tuple) -> bool:
    """Grey enough to be stone or shadow; upstream's palest gold and copper stay well clear of this."""
    return max(pixel[:3]) - min(pixel[:3]) <= 12


def distance(a: tuple, b: tuple) -> int:
    return (a[0] - b[0]) ** 2 + (a[1] - b[1]) ** 2


def lay_mortar(result: Image.Image, joints: list, tier: str) -> None:
    """Fills ``joints`` with the tier's own mortar, each from the nearest mortar pixel of its brick."""
    source, body = brick(tier), PALETTES[tier][0]
    mortar = {at: source.getpixel(at) for at in PIXELS if source.getpixel(at)[:3] not in body}
    specks = [at for at, colour in mortar.items() if colour[:3] == SPECK]
    plain = [at for at in mortar if at not in specks]
    for at in joints:
        result.putpixel(at, mortar[min(plain, key=lambda m: distance(m, at))])
    for speck in specks:
        nearest = min(joints, key=lambda at: distance(at, speck), default=None)
        if nearest and distance(nearest, speck) <= SPECK_REACH ** 2:
            result.putpixel(nearest, SPECK + (255,))


def carve(result: Image.Image, hole: list, tier: str) -> None:
    """Fills ``hole`` with the tier's dark, its top and left edges one step darker so it reads as depth."""
    _, inside, shadow = PALETTES[tier]
    for x, y in hole:
        lit = (x - 1, y) in hole and (x, y - 1) in hole
        result.putpixel((x, y), (inside if lit else shadow) + (255,))


def body_spread(tier: str) -> list:
    """Every body pixel of the tier's brick, darkest first."""
    body = PALETTES[tier][0]
    return sorted((p[:3] for p in brick(tier).get_flattened_data() if p[:3] in body), key=body.index)


def pattern(base: str, tier: str) -> Image.Image:
    """Upstream's pattern in the tier's colours: the joints take the brick's mortar, and each
    body pixel the colour as far up the designer brick's own spread of body colours as its grey is up
    the pattern's. Ranking rather than scaling keeps the block as light as the brick beside it; a
    fixed scale put nearly every Deep pixel on the two darkest steps."""
    source, spread = load(ASSETS / f"{base}.png"), body_spread(tier)
    shades = {at: source.getpixel(at)[0] for at in PIXELS if source.getpixel(at)[3]}
    greys = sorted(grey for grey in shades.values() if grey > MORTAR_MAX)
    rank = {g: (bisect_left(greys, g) + bisect_right(greys, g)) / 2 / len(greys) for g in set(greys)}
    result = Image.new("RGBA", source.size)
    if tier == "end":  # a rank of its own for each pixel, so that one grey still gets the brick's specks
        stones = sorted((at for at, grey in shades.items() if grey > MORTAR_MAX),
                        key=lambda at: (shades[at], crc32(f"{base}{at}".encode())))
        for index, at in enumerate(stones):
            result.putpixel(at, spread[index * len(spread) // len(stones)] + (255,))
    else:
        for at, grey in shades.items():
            if grey > MORTAR_MAX:
                result.putpixel(at, spread[int(rank[grey] * len(spread))] + (255,))
    lay_mortar(result, [at for at, grey in shades.items() if grey <= MORTAR_MAX], tier)
    return result


def fitting(base: str, tier: str) -> Image.Image:
    """Upstream's fitting set on the tier's brick. Its own colours (gold, copper, fire) are kept. Its
    greys are kept at the standard tier; above it the dark ones become the tier's opening colour and
    the light ones, a shadow meant for grey stone, are dropped."""
    hole = []
    source, wall, result = load(UPSTREAM / f"{base}.png"), load(UPSTREAM / "seared_bricks.png"), brick(tier)
    for at in PIXELS:
        pixel = source.getpixel(at)
        if pixel == wall.getpixel(at):
            continue
        if tier != "standard" and is_grey(pixel):
            if pixel[0] > MORTAR_MAX:
                continue
            hole.append(at)
        result.putpixel(at, pixel)
    if base == "seared_duct_front":
        x0, y0, x1, y1 = DUCT_HOLE
        hole = [(x, y) for x, y in PIXELS if x0 <= x < x1 and y0 <= y < y1]
    carve(result, hole, tier)
    return result


def opening(base: str, tier: str) -> Image.Image:
    lip = STANDARD_LIP if tier == "standard" else PALETTES[tier][0][-1]
    fill = {".": (0, 0, 0, 0), "+": lip + (255,)}
    cells = {(x, y): cell for y, row in enumerate(OPENINGS[base].split()) for x, cell in enumerate(row)}
    result = brick(tier)
    for at, cell in cells.items():
        if cell in fill:
            result.putpixel(at, fill[cell])
    carve(result, [at for at, cell in cells.items() if cell == "o"], tier)
    return result


def energized(base: str, tier: str) -> Image.Image:
    art, charge = ENERGIZED[base]
    colours = dict(zip("ABCDEF", IRON)) | dict(zip("WXY", charge)) | {"k": PALETTES[tier][2]}
    result = brick(tier)
    for y, row in enumerate(art.split()):
        for x, cell in enumerate(row):
            if cell in colours:
                result.putpixel((x, y), colours[cell] + (255,))
    return result


def box(x0: int, y0: int, x1: int, y1: int) -> list:
    return [(x, y) for y in range(y0, y1 + 1) for x in range(x0, x1 + 1)]


def caster_press(tier: str, drop: int, lit: bool) -> Image.Image:
    """An iron frame with a press head over a gold cast; `drop` lowers the head, `lit` fills the cast."""
    result, iron, gold, melt = brick(tier), PRESS_IRON, PRESS_GOLD, PRESS_MELT[tier]
    for i, j in [(i, j) for i, j in PIXELS if i < 10 and j < 10 and (i in (0, 9) or j in (0, 9))]:
        shade = 2  # the two corners between light and shadow
        if (i == 0 or j == 0) and 9 not in (i, j):
            shade = 1 if (i + j) % 3 == 2 else 0
        elif 9 in (i, j) and 0 not in (i, j):
            shade = 4 if (i * 2 + j) % 3 == 1 else 5
        result.putpixel((3 + i, 3 + j), iron[shade] + (255,))
    carve(result, [(x, y) for x, y in PIXELS if 4 <= x <= 11 and 4 <= y <= 11], tier)
    head = 5 + drop
    pixels = {(x, y): iron[shade] for y in range(4, head) for x, shade in ((7, 1), (8, 3))}
    for x in range(5, 11):
        pixels[x, head] = iron[0 if x == 5 else 2 if x == 10 else 1]
        pixels[x, head + 1] = iron[2 if x == 5 else 5 if x == 10 else 4]
    for x, rim, base in zip(range(4, 12), (0, 0, None, None, None, None, 1, 1), (3, 2, 2, 2, 2, 2, 3, 4)):
        if rim is None:
            pixels[x, 10] = melt[2 if x in (7, 8) else 1] if lit else PALETTES[tier][2]
            if lit and drop < 3:
                pixels[x, 9] = melt[0]
        else:
            pixels[x, 10] = gold[rim]
        pixels[x, 11] = gold[base]
    for at, colour in pixels.items():
        result.putpixel(at, colour + (255,))
    return result


def caster_fronts(tier: str) -> None:
    caster_press(tier, 0, False).save(ENERGIZED_ASSETS / f"seared_caster_front{suffix(tier)}.png")
    strip = Image.new("RGBA", (SIZE, SIZE * len(PRESS_STROKE)))
    for frame, drop in enumerate(PRESS_STROKE):
        strip.paste(caster_press(tier, drop, True), (0, SIZE * frame))
    strip.save(ENERGIZED_ASSETS / f"seared_caster_front_active{suffix(tier)}.png")
    print(f"wrote seared_caster_front{suffix(tier)}.png and its working strip")


def alloy_press(tier: str, drop: int) -> Image.Image:
    """The Alloy Caster with nothing in its tanks and its mould."""
    result, iron = caster_press(tier, drop, False), PRESS_IRON
    _, inside, shadow = PALETTES[tier]
    for x0, y0, x1, y1 in ALLOY_WINDOWS:
        for x, y in box(x0, y0, x1, y1):
            # The left window is all in the shadow of its edge, the right one half.
            dark = y == y0 or x < 3 or x == x0 and y0 > 1
            result.putpixel((x, y), (shadow if dark else inside) + (255,))
    for x in (1, 2, 13, 14):
        result.putpixel((x, 4), iron[1] + (255,))
        result.putpixel((x, 11), iron[4] + (255,))
    for y in (1, 2):
        result.putpixel((3, y), iron[1] + (255,))
        result.putpixel((11, y), iron[4] + (255,))
    return result


def without(image: Image.Image, *boxes: tuple) -> Image.Image:
    """``image`` with holes where ``boxes`` are."""
    result = image.copy()
    for area in boxes:
        for at in box(*area):
            result.putpixel(at, (0, 0, 0, 0))
    return result


def alloy_fronts(tier: str) -> None:
    """The whole front, which lies behind the fluids, and the idle and working fronts with the holes."""
    name = f"alloy_caster_front%s{suffix(tier)}.png"
    alloy_press(tier, 0).save(ENERGIZED_ASSETS / (name % ""))
    without(alloy_press(tier, 0), *ALLOY_WINDOWS).save(ENERGIZED_ASSETS / (name % "_open"))
    strip = Image.new("RGBA", (SIZE, SIZE * len(ALLOY_STROKE)))
    for frame, drop in enumerate(ALLOY_STROKE):
        x0, y0, x1, y1 = ALLOY_MELT
        # The melt lights the row above it, until the press head covers that row.
        melt = (x0, y0 if drop == max(ALLOY_STROKE) else y0 - 1, x1, y1)
        strip.paste(without(alloy_press(tier, drop), *ALLOY_WINDOWS, melt), (0, SIZE * frame))
    strip.save(ENERGIZED_ASSETS / (name % "_active"))
    print(f"wrote {name % ''} and its open and working fronts")


def iron_frame(image: Image.Image, x0: int, y0: int, x1: int, y1: int) -> None:
    """A ring of iron one pixel thick, lit from the top left."""
    for x, y in box(x0, y0, x1, y1):
        if x in (x0, x1) or y in (y0, y1):
            dark = (x == x1 or y == y1) and x != x0 and y != y0
            shade = (4 if x == x1 else 5) if dark else (1 if (x + y) % 3 == 2 else 0)
            image.putpixel((x, y), PRESS_IRON[shade] + (255,))


def hub_front(tier: str, flow: tuple) -> Image.Image:
    """The Caster Hub with fluid running out of the spouts `flow` says. With none running the mouth is dark."""
    result, _, inside, shadow = brick(tier), *PALETTES[tier]
    first, last, bright = PRESS_MELT[tier]
    glow = [first, HUB_GLOW[tier], last, bright]
    iron_frame(result, 2, 2, 12, 6)
    for x, y in box(3, 3, 11, 5):
        colour = shadow if y == 3 else inside
        if any(flow) and y > 3:
            colour = glow[(x % 3 > 0) + (y == 5) * (1 + (4 < x < 10))]
        result.putpixel((x, y), colour + (255,))
    for x, running in zip(HUB_SPOUTS, flow):
        result.putpixel((x + 1, 7), PRESS_IRON[2] + (255,))
        result.putpixel((x + 1, 8), PRESS_IRON[3] + (255,))
        iron_frame(result, x, 9, x + 2, 12)
        result.putpixel((x + 1, 10), (glow[1] if running else shadow) + (255,))
        result.putpixel((x + 1, 11), (glow[2] if running else shadow) + (255,))
    return result


def hub_fronts(tier: str) -> None:
    hub_front(tier, (False,) * 3).save(ENERGIZED_ASSETS / f"caster_hub_front{suffix(tier)}.png")
    strip = Image.new("RGBA", (SIZE, SIZE * len(HUB_FLOW)))
    for frame, flow in enumerate(HUB_FLOW):
        strip.paste(hub_front(tier, flow), (0, SIZE * frame))
    strip.save(ENERGIZED_ASSETS / f"caster_hub_front_active{suffix(tier)}.png")
    print(f"wrote caster_hub_front{suffix(tier)}.png and its working strip")


def tank_top(tier: str) -> Image.Image:
    """The designer's Nether tank top redrawn in another tier's colours: glow becomes that tier's
    mortar, plate its brick body by brightness rank."""
    source = load(ASSETS / "seared_tank_top_nether.png")
    glow = [at for at in PIXELS if source.getpixel(at)[0] > GLOW]
    plate = sorted((at for at in PIXELS if at not in glow), key=lambda at: sum(source.getpixel(at)))
    colours = body_spread(tier)
    result = Image.new("RGBA", source.size)
    for index, at in enumerate(plate):
        result.putpixel(at, colours[index * len(colours) // len(plate)] + (255,))
    lay_mortar(result, glow, tier)
    return result


def end_core_front(openings: str) -> Image.Image:
    result, fire = brick("end"), dict(zip("uvwxyz", END_FIRE))
    for y, row in enumerate(openings.split()):
        for x, cell in enumerate(row):
            if cell in fire:
                result.putpixel((x, y), fire[cell] + (255,))
    return result


def unlit_core_front() -> Image.Image:
    """The Standard Core's idle front: the designer's lit one with the fire out."""
    result = load(ASSETS / "standard_core_front_active.png")
    for at in PIXELS:
        if not is_grey(result.getpixel(at)):
            result.putpixel(at, (17, 17, 17, 255))
    return result


def main() -> None:
    save(brick("end"), "end_core_side")
    save(end_core_front(END_CORE_COLD), "end_core_front_inactive")
    save(end_core_front(END_CORE_BURNING), "end_core_front_active")
    for tier in PALETTES:
        for base in OPENINGS:
            if f"{base}{suffix(tier)}" not in HAND_DRAWN:
                save(opening(base, tier), base + suffix(tier))
        if f"seared_tank_top{suffix(tier)}" not in HAND_DRAWN:
            save(tank_top(tier), "seared_tank_top" + suffix(tier))
        for base in FITTINGS + (STANDARD_FITTINGS if tier == "standard" else []):
            save(fitting(base, tier), base + suffix(tier))
        if tier != "standard":
            for base in PATTERNS:
                save(pattern(base, tier), f"{base}_{tier}")
        for base in ENERGIZED:
            energized(base, tier).save(ENERGIZED_ASSETS / f"{base}{suffix(tier)}.png")
            print(f"wrote {base}{suffix(tier)}.png")
        caster_fronts(tier)
        alloy_fronts(tier)
        hub_fronts(tier)
    save(unlit_core_front(), "standard_core_front_inactive")


if __name__ == "__main__":
    main()
