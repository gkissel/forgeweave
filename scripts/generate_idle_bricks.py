#!/usr/bin/env python3
"""Draws the slow idle animation of the smeltery's blocks: `textures/block/idle/<texture>_<number>.png`.

Every texture in LISTS gets several strips, each with its own places, moments and loop length, and the client
gives each block one of them by its position (`client.tierspread.IdleBricks`). So a wall does not move in step,
and does not repeat for a long time.

What moves fades out towards the pixels where a joint crosses into the next block. Those keep the colour of the
still texture, so any strip fits beside any other, beside a still pattern and beside another tier. The mortar
is found by the masks of `generate_mortar_masks.py` and by its colour. Reads our own still textures: change one
and run this again, or its blocks stay still in the game.

The lit front of a core has one strip more, `<texture>_heating_1.png`: the client shows it while the smeltery
heats, and there the fire in the mouth moves too. The mouth is where the lit front differs from the dark one.

    python3 scripts/generate_idle_bricks.py    (needs Pillow and numpy)
"""
import heapq
import json
import math
import pathlib
import random

import numpy as np
from PIL import Image

TEXTURES = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/forgeweave/textures"
OUT = TEXTURES / "block/idle"
N = 16
TAU = 2 * math.pi
TIME = 4  # ticks a frame; the game blends from one to the next

# Loop lengths, in frames. Primes, so that no two strips fall into step.
FRAMES = [29, 31, 37, 41, 43, 47, 53, 59]
# The Standard tier's embers are rare: ticks of rest in a loop, which take no frames.
RESTS = [251, 283, 317, 353, 389, 431, 467, 503, 547, 587]

# How many strips a texture gets: more where many of its blocks stand side by side.
PARTS = {
    "seared_drain_front": 2, "seared_drain_back": 2, "seared_duct_front": 1, "seared_chute_side": 1, "seared_chute_top": 1,
    "seared_tank_side": 3, "seared_tank_top": 2, "seared_window_side": 3, "seared_window_top": 2, "seared_gauge_side": 2,
    "seared_glass": 3, "energized_tank_side": 1, "energized_tank_top": 1, "seared_caster_front": 1, "alloy_caster_front": 1,
    "caster_hub_front": 1, "faucet": 2, "channel_in": 2, "channel_out": 2, "seared_pillar": 3, "seared_pillar_top": 2,
}
PATTERNS = {f"seared_{name}": 3 for name in (
    "small_bricks", "cobblestone", "stone", "square_bricks", "fancy_bricks", "cracked_bricks", "tile", "long_bricks", "paver")}


def lists():
    """(tier, texture, mask, strips) of everything that moves."""
    yield "standard", "seared_bricks", "seared_bricks", 10
    for tier in ("nether", "end", "deep"):
        yield tier, f"seared_bricks_{tier}", "seared_bricks", 8
        for part in ("core_side", "core_front_active", "core_front_inactive"):
            # The mouth of the End's core is as purple as its mortar: only the mask tells them apart.
            yield tier, f"{tier}_{part}", f"{tier}_{part}" if tier == "end" else None, 1
        for name, strips in (PARTS | PATTERNS).items():
            yield tier, f"{name}_{tier}", name, strips
    yield "nether", "nether_core_v2_front_active", None, 1


# The fire in the mouth of each core: the dark front beside the lit one, the colours from cold to hot, and how
# many dark pixels over the fire the tips of the flames may reach.
FIRES = {
    "standard_core_front_active": ("standard", "standard_core_front_inactive", ("1a0f0c", "8a2412", "d3330f", "d95524", "dd8020", "e3a208", "f0c54a"), 1),
    "nether_core_front_active": ("nether", "nether_core_front_inactive", ("3a1206", "8f2c06", "c53f08", "ce540f", "cc8306", "f1cb5c", "f8dc82"), 0),
    "nether_core_v2_front_active": ("nether", "nether_core_front_inactive", ("04211f", "064d4a", "0b6a69", "0f8686", "199e9e", "12bebe", "7ce6e2"), 0),
    "end_core_front_active": ("end", "end_core_front_inactive", ("1c0f2a", "3f1b78", "6a2bc0", "a64ff5", "d698ff", "f8e6ff"), 1),
    "deep_core_front_active": ("deep", "deep_core_front_inactive", ("111b21", "052a32", "034150", "009295", "29dfeb", "9df6fb"), 0),
}


def load(path):
    return np.asarray(Image.open(path).convert("RGBA").crop((0, 0, N, N))).astype(float)


def sheet(name):
    return next(path for path in (TEXTURES / folder / f"{name}.png" for folder in ("derived/block", "block")) if path.exists())


def colours(*codes):
    return np.array([[int(code[i:i + 2], 16) for i in (0, 2, 4)] for code in codes], float)


def ramp(stops, value):
    """The colour at each level from 0 to 1 along a tier's mortar colours."""
    value = np.clip(value, 0, 1) * (len(stops) - 1)
    i = np.minimum(value.astype(int), len(stops) - 2)
    part = (value - i)[..., None]
    return stops[i] * (1 - part) + stops[i + 1] * part


def level(stops, image):
    """Where each pixel lies on that ramp."""
    steps = np.linspace(0, 1, 201)
    away = ((image[:, :, None, :3] - ramp(stops, steps)) ** 2).sum(-1)
    return steps[away.argmin(-1)]


def swell(ticks, up, down):
    """0 before, up to 1 in `up` ticks and back to 0 in `down`."""
    if ticks < 0 or ticks >= up + down:
        return 0.0
    if ticks < up:
        return 0.5 - 0.5 * math.cos(math.pi * ticks / up)
    return 0.5 + 0.5 * math.cos(math.pi * (ticks - up) / down)


class Mortar:
    """The mortar pixels of a texture, and how far they are from one another along the joints."""

    def __init__(self, cells):
        self.cells = cells
        self.at = [(x, y) for y in range(N) for x in range(N) if cells[y, x]]
        self.near = {(x, y): [(x + dx, y + dy) for dx in (-1, 0, 1) for dy in (-1, 0, 1) if (dx or dy) and self.has(x + dx, y + dy)]
                     for x, y in self.at}
        self.far = {cell: self.walk([cell]) for cell in self.at}
        over = [(x, y) for x, y in self.at if x in (0, N - 1) and cells[y, N - 1 - x] or y in (0, N - 1) and cells[N - 1 - y, x]]
        away = np.clip((self.walk(over) if over else np.full((N, N), 99.0)) / 3.5, 0, 1)
        # How freely each pixel moves: not at all where a joint crosses into the next block.
        self.free = np.where(cells, away * away * (3 - 2 * away), 0)

    def has(self, x, y):
        return 0 <= x < N and 0 <= y < N and self.cells[y, x]

    def walk(self, start):
        away = np.full((N, N), 99.0)
        queue = [(0.0, cell) for cell in start]
        while queue:
            so_far, (x, y) = heapq.heappop(queue)
            if so_far >= away[y, x]:
                continue
            away[y, x] = so_far
            for a, b in self.near[x, y]:
                heapq.heappush(queue, (so_far + (1.4 if a != x and b != y else 1), (a, b)))
        return away

    def path(self, start, end):
        away = self.far[end]
        way = [start]
        while way[-1] != end:
            way.append(min(self.near[way[-1]], key=lambda cell: away[cell[1], cell[0]]))
        return way

    def pick(self, rng, least=0.3):
        return rng.choice([(x, y) for x, y in self.at if self.free[y, x] > least] or self.at)

    def paint(self, image, colour):
        free = self.free[..., None]
        out = image.copy()
        out[..., :3][self.cells] = (colour * free + image[..., :3] * (1 - free))[self.cells]
        return out


def lights(mortar, rng, loop, every, life, wide, reach):
    """Lights that wander along the joints: each is born, moves a few pixels and dies."""
    born = []
    count = max(2, round(loop / every))
    for i in range(count):
        start = mortar.pick(rng)
        ends = [(x, y) for x, y in mortar.at if reach[0] <= mortar.far[start][y, x] <= reach[1] and mortar.free[y, x] > 0.2]
        born.append(((i + rng.uniform(0, 0.9)) * loop / count, rng.uniform(*life),
                     mortar.path(start, rng.choice(ends)) if ends else [start], rng.uniform(0.7, 1)))

    def field(tick):
        out = np.zeros((N, N))
        for at, lives, way, strength in born:
            age = (tick - at) % loop
            if age >= lives:
                continue
            place = age / lives * (len(way) - 1)
            i = min(int(place), max(len(way) - 2, 0))
            part = place - i
            away = mortar.far[way[i]] * (1 - part) + mortar.far[way[min(i + 1, len(way) - 1)]] * part
            out = np.maximum(out, strength * math.sin(math.pi * age / lives) ** 2 * np.exp(-away * away / (2 * wide * wide)))
        return out * mortar.free

    return field


LAVA = colours("a83a0a", "ca4b0b", "d56c1a", "e19636", "e8b14a", "f1cb5c", "f8dc82")
PORTAL = colours("4d3060", "5a3b6e", "6e4d83", "836396", "9c7fac", "b79fc3", "cbb8d3")
PALE = colours("f3eaff")[0]
SCULK, SCULK_BEAT, SCULK_LIGHT = colours("24c8d5", "78f4f9", "0e6472")
COAL = colours("c4581c", "8a3a16", "5a2a18")


def mortar_of(tier, image, mask):
    red, green, blue = image[:, :, 0], image[:, :, 1], image[:, :, 2]
    on = (image[:, :, 3] > 200) & mask
    if tier == "nether":
        return on & (red > 150) & (red > blue + 60)
    if tier == "end":
        return on & (blue > green + 8)
    if tier == "deep":
        return on & (blue > 200) & (red < 120)  # only the bright specks
    return on & (image[..., :3] @ np.array([0.299, 0.587, 0.114]) < 45)


def nether(image, mortar, rng, frames):
    """Slow lava: hot and cooler spots wander through a calm glow."""
    loop = frames * TIME
    base = level(LAVA, image)
    hot = lights(mortar, rng, loop, 21, (52, 84), 2.0, (5, 12))
    cold = lights(mortar, rng, loop, 34, (60, 95), 2.6, (3, 9))
    # The still brick is bright at the same places in every block, so tone those down.
    calm = base * (1 - 0.45 * mortar.free) + 0.47 * 0.45 * mortar.free
    return [mortar.paint(image, ramp(LAVA, calm + 0.44 * hot(i * TIME) - 0.30 * cold(i * TIME))) for i in range(frames)], None


def end(image, mortar, rng, frames):
    """A shimmer like the portal's, and now and then a pale spark."""
    loop = frames * TIME
    base = level(PORTAL, image)
    y_, x_ = np.mgrid[0:N, 0:N]
    waves = [(rng.uniform(0.6, 2.6) * rng.choice((-1, 1)), rng.uniform(0.6, 2.6) * rng.choice((-1, 1)),
              rng.choice((-1, 1)) * max(1, round(loop / rng.uniform(60, 130))), rng.random()) for _ in range(6)]
    sparks = [(mortar.pick(rng, 0.5), rng.uniform(0, loop)) for _ in range(rng.choice((0, 1, 1, 2)))]
    out = []
    for i in range(frames):
        tick = i * TIME
        wave = sum(np.cos(TAU * ((a * x_ + b * y_) / N - turns * tick / loop + phase)) for a, b, turns, phase in waves) / 2.4
        colour = ramp(PORTAL, base * (1 - 0.45 * mortar.free) + mortar.free * (0.20 + 0.25 * wave))
        for cell, at in sparks:
            bright = (0.75 * swell((tick - at) % loop, 11, 18) * np.exp(-mortar.far[cell] ** 2 / 0.9))[..., None]
            colour = colour * (1 - bright) + PALE * bright
        out.append(mortar.paint(image, colour))
    return out, None


def deep(image, mortar, rng, frames):
    """The sculk's specks beat like a heart, one after another. Their light stays inside the block."""
    loop = frames * TIME
    specks = mortar.at[:]
    rng.shuffle(specks)
    beats = [(cell, (i + rng.uniform(-0.35, 0.35)) * loop / len(specks), rng.uniform(0.7, 1))
             for i, cell in enumerate(specks) if len(specks) < 4 or rng.random() > 0.15]
    out = []
    for i in range(frames):
        frame = image.copy()
        for x, y in specks:
            frame[y, x, :3] = SCULK
        for (x, y), at, strength in beats:
            tick = (i * TIME - at) % loop
            beat = min(1.0, strength * (swell(tick, 8, 11) + 0.5 * swell(tick - 15, 7, 21)))
            frame[y, x, :3] = SCULK * (1 - beat) + SCULK_BEAT * beat
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                a, b = x + dx, y + dy
                if 0 <= a < N and 0 <= b < N and image[b, a, 0] < 40 and image[b, a, 2] < 80:
                    frame[b, a, :3] = frame[b, a, :3] * (1 - 0.55 * beat) + SCULK_LIGHT * 0.55 * beat
        out.append(frame)
    return out, None


def standard(image, mortar, rng, rest):
    """One ember a loop, that glows and dies in a joint."""
    x, y = mortar.pick(rng, 0.9)
    strength = rng.uniform(0.55, 0.78)
    side = rng.choice((-1, 1))
    out = [image]
    for i in range(1, 12):
        frame = image.copy()
        for a, b in mortar.at:
            away = mortar.far[x, y][b, a] + (0.35 if (a - x) * side > 0 else 0)
            if away < 2.5:
                step = min(2, int(away + 0.5))
                glow = strength * (1, 0.66, 0.38)[step] * swell(i * TIME - away * 2, 18, 26)
                frame[b, a, :3] = frame[b, a, :3] * (1 - glow) + COAL[step] * glow
        out.append(frame)
    first = rng.randrange(20, rest - 20)
    return out, [{"index": 0, "time": first}] + list(range(1, 12)) + [{"index": 0, "time": rest - first}]


def mouth_of(name):
    """The pixels that are lit in the mouth of a core."""
    return (load(sheet(name)) != load(sheet(FIRES[name][1]))).any(-1)


def fire(name, image, frames, rng):
    """Draws the fire over the frames of a lit front: slow tongues that rise, or in the Deep a pulse that does."""
    tier, dark, stops, reach = FIRES[name]
    lit = mouth_of(name)
    dark = load(sheet(dark))
    stops = colours(*stops)
    # A few pixels only differ in the stone around the mouth: those are none of the fire's colours, and stay.
    lit &= np.abs(ramp(stops, level(stops, image)) - image[..., :3]).max(-1) < 24
    burns = lit.copy()
    for _ in range(reach):
        over = np.roll(burns, -1, 0) & ~burns & (dark[..., :3].max(-1) < 50)
        over[-1] = False
        burns |= over
    base = np.where(lit, level(stops, image), 0)
    # 0 at the foot of a flame and 1 at its tip, so that the embers below stay and the tips lick.
    high = np.zeros((N, N))
    for x in range(N):
        rows = [y for y in range(N) if burns[y, x]]
        for run in np.split(rows, np.where(np.diff(rows) > 1)[0] + 1) if rows else []:
            for y in run:
                high[y, x] = (run[-1] - y) / max(1, len(run) - 1) if len(run) > 1 else 0.4
    loop = len(frames) * TIME
    y_, x_ = np.mgrid[0:N, 0:N]
    waves = [(rng.uniform(0.09, 0.24) * rng.choice((-1, 1)), rng.uniform(0.09, 0.19), max(1, round(loop / rng.uniform(26, 48))), rng.random())
             for _ in range(5)]
    beats = max(1, round(loop / 44))
    out = []
    for i, frame in enumerate(frames):
        tick = i * TIME
        if tier == "deep":
            # The mortar's double beat, from the foot of the crack to its top in half a second.
            late = (N - 1 - y_) * 0.9
            pulse = np.vectorize(lambda t: swell(t, 9, 13) + 0.45 * swell(t - 15, 8, 19))((tick - late) % (loop / beats))
            value = base * (0.66 + 0.46 * pulse) + 0.04 * pulse
        else:
            # A crest is at a height y where b * y - turns * t stands still, so it climbs.
            wave = sum(np.cos(TAU * (a * x_ - b * y_ - turns * tick / loop + phase)) for a, b, turns, phase in waves) / 2.2
            value = base + (0.07 + 0.25 * high) * wave - np.where(lit, 0, 0.12)
        frame = frame.copy()
        frame[..., :3][burns] = ramp(stops, value)[burns]
        # Over the fire the dark opening shows until a tongue gets there.
        gone = (burns & ~lit)[..., None] * np.clip(1 - value / 0.12, 0, 1)[..., None]
        frame[..., :3] = frame[..., :3] * (1 - gone) + image[..., :3] * gone
        out.append(frame)
    return out


DRAW = {"standard": standard, "nether": nether, "end": end, "deep": deep}


def write(path, still, frames, order):
    frames = np.stack([np.clip(np.rint(frame), 0, 255) for frame in frames])
    # What never moves is exactly the still texture: by that the client knows that the two belong together.
    rests = (frames == frames[0]).all(axis=(0, 3))
    frames[:, rests] = still[rests]
    whole = frames.reshape(-1, N, 4).astype(np.uint8)
    Image.fromarray(whole, "RGBA").save(path, optimize=True)
    meta = {"animation": {"frametime": TIME, "interpolate": True}}
    if order:
        meta["animation"]["frames"] = order
    pathlib.Path(f"{path}.mcmeta").write_text(json.dumps(meta) + "\n")


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    count = 0
    for tier, name, mask, strips in lists():
        image = load(sheet(name))
        mask = load(TEXTURES / f"mortar/{mask}.png")[:, :, 3] > 127 if mask else np.ones((N, N), bool)
        if name in FIRES:
            mask &= ~mouth_of(name)  # the fire is as bright as the mortar, but it only moves while the smeltery heats
        mortar = Mortar(mortar_of(tier, image, mask))
        lengths = RESTS if tier == "standard" else FRAMES
        shift = sum(map(ord, name)) if strips < 8 else 0
        for i in range(strips):
            frames, order = DRAW[tier](image, mortar, random.Random(f"{tier}/{name}/a/{i}"), lengths[(i + shift) % len(lengths)])
            write(OUT / f"{name}_{i + 1}.png", image, frames, order)
            count += 1
    for name, (tier, *_) in FIRES.items():
        image = load(sheet(name))
        rng = random.Random(f"{name}/fire")
        length = FRAMES[(sum(map(ord, name)) + 3) % len(FRAMES)]  # not the loop of the idle strip
        frames = [image] * length
        if tier != "standard":
            mask = load(TEXTURES / f"mortar/{name}.png")[:, :, 3] > 127 if tier == "end" else np.ones((N, N), bool)
            frames, _ = DRAW[tier](image, Mortar(mortar_of(tier, image, mask & ~mouth_of(name))), rng, length)
        write(OUT / f"{name}_heating_1.png", image, fire(name, image, frames, rng), None)
        count += 1
    print(f"{count} strips")


if __name__ == "__main__":
    main()
