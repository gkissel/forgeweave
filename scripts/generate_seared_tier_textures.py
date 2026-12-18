"""Builds the smeltery's wall and floor textures so every block matches the brick of its tier.

Each block a smeltery wall or floor accepts carries a `tier` blockstate (SearedTier), so it needs one
texture per tier. The designer drew one brick per tier (`seared_bricks.png` and `seared_bricks_<tier>.png`);
everything else is made here from that brick:

- openings (glass, tank side, gauge, window, drain): the brick itself with a hole cut in it, after the
  designer's own `seared_tank_side_nether.png`;
- fittings (duct, chute, and the furnace and reservoir fronts, which have one tier only): upstream's
  fitting lifted off upstream's brick and set on this one;
- tank tops: the designer's Nether tank top in the tier's colours;
- patterns (cobblestone, paver and the rest): upstream's pattern in the tier's colours. The standard
  tier keeps upstream's file;
- the Standard Core's idle front and the energized tank's plate.

Upstream's pixels are read from the Legacy pack, where the files replaced here moved, so the script can
be run any number of times. NOTICE.md has a row for every output that still carries upstream pixels:
the patterns and the fittings. The openings, tank tops and core front are original and have none.

Usage: python3 scripts/generate_seared_tier_textures.py
Requires Pillow (`pip install pillow`).
"""
from bisect import bisect_left, bisect_right
from pathlib import Path

from PIL import Image

RESOURCES = Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS = RESOURCES / "assets/forgeweave/textures/derived/block"
ENERGIZED_ASSETS = RESOURCES / "assets/forgeweave/textures/block"
# Upstream's own pixels for everything this script replaced at the default path.
UPSTREAM = RESOURCES / "resourcepacks/legacy/assets/forgeweave/textures/derived/block"

# Mortar and brick-body colours read off each designer brick, darkest first, plus the near-black the
# tier's own core fronts use for an opening. A colour appears here only if the brick uses it that way.
PALETTES = {
    "standard": (
        [(28, 28, 28), (38, 38, 38)],
        [(47, 47, 47), (54, 54, 54), (57, 57, 57), (61, 61, 61), (66, 66, 66), (76, 76, 76), (85, 85, 85), (94, 94, 94)],
        (17, 17, 17)),
    "nether": (
        [(197, 63, 8), (206, 84, 15), (213, 108, 26)],
        [(38, 16, 20), (38, 18, 23), (41, 21, 25), (46, 23, 27), (48, 24, 28),
         (56, 24, 30), (50, 28, 36), (59, 27, 32), (62, 30, 36), (68, 36, 42)],
        (14, 14, 14)),
    "end": (
        [(154, 53, 115), (170, 86, 126), (178, 119, 150), (198, 155, 182)],
        [(214, 214, 149), (221, 228, 165), (232, 244, 178), (236, 251, 175), (238, 246, 201)],
        (9, 43, 37)),
    "deep": (
        [(13, 18, 23), (17, 27, 33), (5, 42, 50)],
        [(56, 55, 55), (65, 65, 65), (75, 76, 79), (88, 88, 88), (110, 110, 110)],
        (13, 18, 23)),
}
MORTAR_MAX = 38

# The designer's own files, which this script reads but never writes.
HAND_DRAWN = {"seared_bricks_nether", "seared_bricks_end", "seared_bricks_deep",
              "seared_tank_side_nether", "seared_tank_top_nether"}

# Whole-surface patterns: upstream's greys recoloured per tier. Standard keeps upstream's file.
PATTERNS = [
    "seared_stone", "seared_cobblestone", "seared_paver", "seared_cracked_bricks",
    "seared_fancy_bricks", "seared_square_bricks", "seared_triangle_bricks", "seared_small_bricks",
    "seared_road", "seared_tile", "seared_creeper",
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

# The energized tank (`textures/block/`, original art, one look at every tier): its gauge, lamp and
# grille are kept and the plate around them becomes the standard brick. Boxes are x0, y0, x1, y1.
ENERGIZED = {
    "energized_tank_side": [(3, 4, 10, 12), (11, 2, 13, 4)],
    "energized_tank_side_overdrive": [(3, 4, 10, 12), (11, 2, 13, 4)],
    "energized_tank_top": [(4, 4, 11, 11)],
}

# Openings cut in the tier's brick, the way the designer's `seared_tank_side_nether.png` is: `.` is
# see-through, `o` the tier's near-black and `+` a lit lip. Two pixels of brick are left all round, so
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


def mortar_colour(grey: int, mortar: list) -> tuple:
    """The darkest greys map to the darkest mortar colour."""
    return mortar[min(len(mortar) - 1, max(0, round((grey - 28) / (MORTAR_MAX - 28) * (len(mortar) - 1))))]


def pattern(base: str, tier: str) -> Image.Image:
    """Upstream's pattern in the tier's colours: the mortar line takes the mortar colours, and each
    body pixel the colour as far up the designer brick's own spread of body colours as its grey is up
    the pattern's. Ranking rather than scaling keeps the block as light as the brick beside it; a
    fixed scale put nearly every Deep pixel on the two darkest steps."""
    mortar, body, _ = PALETTES[tier]
    source = load(ASSETS / f"{base}.png")
    spread = sorted((p[:3] for p in brick(tier).get_flattened_data() if p[:3] in body), key=body.index)
    greys = sorted(p[0] for p in source.get_flattened_data() if p[0] > MORTAR_MAX)
    rank = {g: (bisect_left(greys, g) + bisect_right(greys, g)) / 2 / len(greys) for g in set(greys)}
    result = Image.new("RGBA", source.size)
    for at in PIXELS:
        grey = source.getpixel(at)[0]
        colour = mortar_colour(grey, mortar) if grey <= MORTAR_MAX else spread[int(rank[grey] * len(spread))]
        result.putpixel(at, colour + (255,))
    return result


def fitting(base: str, tier: str) -> Image.Image:
    """Upstream's fitting set on the tier's brick. Its own colours (gold, copper, fire) are kept. Its
    greys are kept at the standard tier; above it the dark ones become the tier's opening colour and
    the light ones, a shadow meant for grey stone, are dropped."""
    shadow = PALETTES[tier][2] + (255,)
    source, wall, result = load(UPSTREAM / f"{base}.png"), load(UPSTREAM / "seared_bricks.png"), brick(tier)
    for at in PIXELS:
        pixel = source.getpixel(at)
        if pixel == wall.getpixel(at):
            continue
        if tier != "standard" and is_grey(pixel):
            if pixel[0] > MORTAR_MAX:
                continue
            pixel = shadow
        result.putpixel(at, pixel)
    if base == "seared_duct_front":
        result.paste(shadow, DUCT_HOLE)
    return result


def opening(base: str, tier: str) -> Image.Image:
    _, body, shadow = PALETTES[tier]
    fill = {".": (0, 0, 0, 0), "o": shadow + (255,), "+": body[-1] + (255,)}
    result = brick(tier)
    for y, row in enumerate(OPENINGS[base].split()):
        for x, cell in enumerate(row):
            if cell in fill:
                result.putpixel((x, y), fill[cell])
    return result


def energized(base: str) -> Image.Image:
    source, result = load(ENERGIZED_ASSETS / f"{base}.png"), brick("standard")
    for x0, y0, x1, y1 in ENERGIZED[base]:
        result.paste(source.crop((x0, y0, x1 + 1, y1 + 1)), (x0, y0))
    return result


def tank_top(tier: str) -> Image.Image:
    """The designer's Nether tank top redrawn in another tier's colours: glow becomes that tier's
    mortar, plate its brick body, each by brightness rank."""
    source = load(ASSETS / "seared_tank_top_nether.png")
    mortar, body, _ = PALETTES[tier]
    plate = sorted((p[:3] for p in brick(tier).get_flattened_data() if p[:3] in body), key=body.index)
    result = Image.new("RGBA", source.size)
    for is_glow, colours in ((True, mortar[:2]), (False, plate)):
        places = sorted((at for at in PIXELS if (source.getpixel(at)[0] > GLOW) == is_glow),
                        key=lambda at: sum(source.getpixel(at)))
        for index, at in enumerate(places):
            result.putpixel(at, colours[index * len(colours) // len(places)] + (255,))
    return result


def unlit_core_front() -> Image.Image:
    """The Standard Core's idle front: the designer's lit one with the fire out."""
    result = load(ASSETS / "standard_core_front_active.png")
    for at in PIXELS:
        if not is_grey(result.getpixel(at)):
            result.putpixel(at, (17, 17, 17, 255))
    return result


def main() -> None:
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
    save(unlit_core_front(), "standard_core_front_inactive")
    for base in ENERGIZED:
        energized(base).save(ENERGIZED_ASSETS / f"{base}.png")
        print(f"wrote {base}.png")


if __name__ == "__main__":
    main()
