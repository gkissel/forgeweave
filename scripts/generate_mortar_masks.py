#!/usr/bin/env python3
"""Finds the mortar joints of every texture a smeltery's walls can wear.

A pattern has its joints on the same pixels in every tier, so one mask does for all four. The Nether and the
End versions tell joint and brick apart by colour: glowing orange on dark red, purple on beige. Pixels that
no tier changes are metal, lamps or holes, never mortar. Reads our own textures and writes
`textures/mortar/<name>.png`, white where there is mortar, and the fresh mortar itself.

Every colour comes from the tier's own `seared_bricks_<tier>.png`: change that brick and run this again. The
masks stay as they are, because a new look keeps its joints; `--masks` redraws them for a new pattern.

    python3 scripts/generate_mortar_masks.py
"""
import colorsys
import math
import pathlib
import sys

from PIL import Image

TEXTURES = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/forgeweave/textures"
OUT = TEXTURES / "mortar"
GOO = TEXTURES / "mortar_goo"
HEAT = TEXTURES / "mortar_heat"
N = 16


def glows(r, g, b, a):
    return a > 0 and r > 130 and g > 45 and r > b + 70


def not_stone(r, g, b, a):
    """The End's bricks are beige, more red than green than blue. Its mortar, purple or green, is not."""
    return a > 0 and (b > g + 14 or g > r + 14) and max(r, g, b) > 100


def frame(path):
    return Image.open(path).convert("RGBA").crop((0, 0, N, N)).load()


def mask(nether, end, standard):
    joints = set()
    for y in range(N):
        for x in range(N):
            n, e = nether[x, y], end[x, y]
            if n == e or n == standard[x, y]:
                continue
            if glows(*n) or not_stone(*e):
                joints.add((x, y))
    return joints


def bricks(nether, end, joints):
    """Everything else that takes the tier's look: not the metal, the lamps or the holes."""
    return {(x, y) for y in range(N) for x in range(N)
            if (x, y) not in joints and nether[x, y] != end[x, y] and nether[x, y][3] and sum(end[x, y][:3]) > 330}


# The goo that comes out of the joints, in the grey tones of generate_tier_goo.py so that its palettes colour it.
SHADOW, DEEP, BODY, LIGHT, SHINE, GLINT = ((16 + 32 * i,) * 3 + (255,) for i in range(1, 7))


def goo(name, joints, brick):
    """A thin skin over each brick, swelling a little to its middle: lit along the top and the left, dark below."""
    cells = {}
    for x, y in brick:
        def depth(dx, dy):
            for step in range(1, 4):
                if ((x + dx * step) % N, (y + dy * step) % N) not in brick:
                    return step
            return 4
        up, down, left, right = depth(0, -1), depth(0, 1), depth(-1, 0), depth(1, 0)
        if min(up, left) == 1 and min(down, right) > 1:
            tone = LIGHT
        elif min(down, right) == 1 and min(up, left) > 1:
            tone = SHADOW if down == 1 else DEEP
        elif up == 2 and left == 2:
            tone = GLINT if down > 1 and right > 2 else SHINE
        elif up == 2 and left == 3 or up == 3 and left == 2:
            tone = SHINE
        elif min(down, right) == 2:
            tone = DEEP
        else:
            tone = LIGHT if up == 2 and right > 2 else BODY
        cells[x, y] = tone
    image = Image.new("RGBA", (N, N))
    for at, color in cells.items():
        image.putpixel(at, color)
    image.save(GOO / f"{name}.png", optimize=True)


# How much of the brick shows through its first two heats: 255 is none.
THROUGH = (110, 205, 255, 255)
TONES = [(16 + 48 * i,) * 3 + (255,) for i in range(5)]


def heat(name, stone, brick):
    """The brick's own surface in five tones, so that it is still the same brick when it glows."""
    light = sorted((sum(stone[at][:3]), at) for at in brick)
    image = Image.new("RGBA", (N, N))
    for place, (_, (x, y)) in enumerate(light):
        share = place / max(1, len(light) - 1)
        tone = 1 if share < 0.25 else 2 if share < 0.75 else 3
        # Lit from above, like a casting lying in its mould.
        if (x, (y + 1) % N) not in brick:
            tone = 0
        elif (x, (y - 1) % N) not in brick:
            tone = 4
        image.putpixel((x, y), TONES[tone])
    image.save(HEAT / f"{name}.png", optimize=True)


def colour(hue, saturation, value):
    return tuple(round(c * 255) for c in colorsys.hsv_to_rgb(hue % 360 / 360, max(0.0, min(1.0, saturation)), max(0.0, min(1.0, value))))


def accent(tier, joints):
    """The colour a tier's mortar stands for: the average of its joints, the vivid pixels counting most."""
    brick = frame(TEXTURES / "derived/block" / ("seared_bricks.png" if tier == "standard" else f"seared_bricks_{tier}.png"))
    x = y = weights = vivid = 0.0
    for at in joints:
        hue, saturation, value = colorsys.rgb_to_hsv(*(c / 255 for c in brick[at][:3]))
        weight = saturation ** 3 * value
        x += math.cos(hue * math.tau) * weight
        y += math.sin(hue * math.tau) * weight
        vivid += saturation * weight
        weights += weight
    if weights < 0.01 * len(joints):
        return None
    return math.degrees(math.atan2(y, x)) % 360, vivid / weights


def palette(tier, joints):
    """
    Six colours for a tier, dull to white: all that the mortar, the metal, the hot bricks and the sparks are made
    of. Metal glows redder the colder it is and yellower the hotter; a blue fire goes bluer instead, a green
    one pales to yellow, and violet keeps its hue.
    """
    found = accent(tier, joints)
    hue, saturation = found or (30.0, 0.8)  # grey mortar has no colour of its own: plain embers
    dim = 1.0 if found else 0.9
    if 70 <= hue < 175:
        steps = GREEN
    elif 175 <= hue < 215:
        steps = COLD
    else:
        steps = WARM if hue < 70 or hue > 330 else VIOLET
    return [colour(hue + turn, saturation * share, value * dim) for turn, share, value in steps]


# How far each of the six turns from the mortar's own hue, how much of its colour it keeps, and how light it is.
WARM = ((-22, 1.0, 0.49), (-20, 1.0, 0.6), (-13, 1.0, 0.8), (7, 0.95, 1.0), (15, 0.62, 1.0), (18, 0.08, 1.0))
COLD = ((22, 1.0, 0.49), (20, 1.0, 0.6), (13, 1.0, 0.8), (6, 0.95, 1.0), (2, 0.62, 1.0), (0, 0.08, 1.0))
VIOLET = ((0, 1.0, 0.49), (0, 1.0, 0.6), (0, 1.0, 0.8), (0, 0.95, 1.0), (0, 0.62, 1.0), (0, 0.08, 1.0))
# An eye of ender: deep pearl green that pales to yellow. Kept off blue, which is the Deep's.
GREEN = ((8, 1.0, 0.4), (8, 1.0, 0.5), (8, 1.0, 0.66), (-34, 0.55, 0.94), (-54, 0.42, 1.0), (-62, 0.1, 1.0))


def ramps(joints):
    def mix(one, other, share):
        return tuple(round(a + (b - a) * share) for a, b in zip(one, other))

    def row(name, colors, alpha=255):
        image = Image.new("RGBA", (len(colors), 1))
        for i, color in enumerate(colors):
            image.putpixel((i, 0), tuple(color[:3]) + (alpha,))
        image.save(HEAT / "palette" / f"{name}.png", optimize=True)

    def ripples(name, one, other):
        write(name, {(x, y): (other if (x + 2 * y) % 5 > 2 else one) + (255,) for x in range(N) for y in range(N)})

    row("key", TONES)
    hues = {}
    for tier in ("standard", "nether", "end", "deep"):
        colors = palette(tier, joints)
        row(tier, colors)
        heats = colors[:4]
        for i, color in enumerate(heats):
            colder = heats[i - 1] if i else mix(color, (0, 0, 0), 0.3)
            hotter = colors[i + 1]
            row(f"{tier}_{i + 1}", [mix(color, colder, 0.4), mix(color, colder, 0.15), color, mix(color, hotter, 0.12), mix(color, hotter, 0.3)], THROUGH[i])
        dull, _, red, orange, bright, white = colors
        # The metal in the joints: white-hot in front, then hot, then only glowing before it sets.
        ripples(f"white_{tier}", white, mix(white, bright, 0.45))
        ripples(f"hot_{tier}", mix(orange, bright, 0.65), mix(orange, bright, 0.2))
        ripples(f"glowing_{tier}", mix(red, orange, 0.45), mix(red, dull, 0.1))
        # Plain mortar is not that hot, and grey mortar is only wet.
        found = accent(tier, joints)
        if found:
            hues[tier] = found[0]
            ripples(f"front_{tier}", mix(bright, white, 0.5), mix(bright, white, 0.1))
            ripples(f"wet_{tier}", mix(orange, bright, 0.35), mix(orange, red, 0.1))
        else:
            ripples(f"front_{tier}", (228, 232, 236), (196, 202, 209))
            ripples(f"wet_{tier}", (163, 170, 178), (138, 145, 153))
    print("accents:", {tier: round(hue) for tier, hue in hues.items()})
    for one in hues:
        for other in hues:
            if one < other and abs((hues[one] - hues[other] + 180) % 360 - 180) < 30:
                print(f"WARNING: {one} and {other} glow in nearly the same colour")


def write(name, cells):
    image = Image.new("RGBA", (N, N))
    for at, color in cells.items():
        image.putpixel(at, color)
    image.save(OUT / f"{name}.png", optimize=True)


def cores():
    """A core is framed by its tier's brick: its joints are the ones it shares with it."""
    art = TEXTURES / "derived/block"
    joints = Image.open(OUT / "seared_bricks.png").load()
    for tier in ("standard", "nether", "end", "deep"):
        brick = frame(art / ("seared_bricks.png" if tier == "standard" else f"seared_bricks_{tier}.png"))
        for path in sorted(art.glob(f"{tier}_core*.png")):
            core = frame(path)
            write(path.stem, {(x, y): (255, 255, 255, 255) for x in range(N) for y in range(N)
                              if joints[x, y][3] and sum(abs(a - b) for a, b in zip(core[x, y], brick[x, y])) < 40})


def rims():
    """The lower edge of the goo while it moves."""
    for tier in ("standard", "nether", "end", "deep"):
        tones = Image.open(TEXTURES / f"tier_goo/palette/{tier}.png").convert("RGBA")
        write(f"rim_{tier}", {(x, y): tones.getpixel((1, 0)) for x in range(N) for y in range(N)})


def masks():
    for folder in (OUT, GOO, HEAT):
        folder.mkdir(exist_ok=True)
    few = []
    for path in sorted(TEXTURES.rglob("*_nether.png")):
        base = path.with_name(path.name.replace("_nether", ""))
        end = path.with_name(path.name.replace("_nether", "_end"))
        if path.is_relative_to(OUT) or "tier_goo" in str(path) or not base.exists() or not end.exists():
            continue
        name = base.stem
        for state in ("_active", "_overdrive"):  # the lamp is not mortar, though it takes the tier's colour
            if name.endswith(state):
                still = path.with_name(name.removesuffix(state) + "_nether.png")
                path, end, base = still, still.with_name(name.removesuffix(state) + "_end.png"), still.with_name(name.removesuffix(state) + ".png")
        joints = mask(frame(path), frame(end), frame(base))
        write(name, {at: (255, 255, 255, 255) for at in joints})
        goo(name, joints, bricks(frame(path), frame(end), joints))
        heat(name, frame(base), bricks(frame(path), frame(end), joints))
        inner = sum(1 for x, y in joints if x < N - 1 and y < N - 1)
        if inner < 12:
            few.append(f"{name} ({inner})")
    print("hardly any joints inside the face:", ", ".join(few))


def main():
    if "--masks" in sys.argv[1:]:
        masks()
    (HEAT / "palette").mkdir(parents=True, exist_ok=True)
    plain = Image.open(OUT / "seared_bricks.png").convert("RGBA").load()
    cores()
    rims()
    ramps({(x, y) for x in range(N) for y in range(N) if plain[x, y][3]})


if __name__ == "__main__":
    main()
