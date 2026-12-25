#!/usr/bin/env python3
"""Draws the molten texture of Super Cool Calculator's metals (issue #1331): a slow melt with stars
that twinkle in it. Original art, no source file. Greyscale, because each fluid tints it, and in the
same brightness range as the shared molten metal texture, so a tint comes out the same on both.

Usage: python3 scripts/generate_star_metal_texture.py
"""
import json
import math
import random
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/forgeweave/textures/block"
SIZE = 16
TONES = (112, 126, 140, 156, 174, 194)
STAR, GLOW = 255, 214


def lattice(rng: random.Random, cells: int) -> list[list[float]]:
    """Phases spread evenly over the loop, so the melt as a whole never gets brighter or darker."""
    phases = [index / cells ** 2 for index in range(cells ** 2)]
    rng.shuffle(phases)
    return [phases[row * cells:(row + 1) * cells] for row in range(cells)]


def noise(phases: list[list[float]], x: float, y: float, time: float) -> float:
    """Smooth noise that repeats every 16 pixels and over one loop. Each corner breathes on its own phase."""
    cells = len(phases)
    fx, fy = x * cells / SIZE, y * cells / SIZE
    left, top = math.floor(fx), math.floor(fy)
    sx, sy = (t * t * (3 - 2 * t) for t in (fx - left, fy - top))

    def corner(dx: int, dy: int) -> float:
        return math.sin(2 * math.pi * (phases[(top + dy) % cells][(left + dx) % cells] + time))

    upper = corner(0, 0) * (1 - sx) + corner(1, 0) * sx
    lower = corner(0, 1) * (1 - sx) + corner(1, 1) * sx
    return upper * (1 - sy) + lower * sy


def frame(seed: int, time: float, scroll: int, stars: list[tuple[int, int, float]]) -> Image.Image:
    rng = random.Random(seed)
    coarse, fine = lattice(rng, 4), lattice(rng, 8)
    image = Image.new("L", (SIZE, SIZE))
    for y in range(SIZE):
        for x in range(SIZE):
            row = (y - scroll) % SIZE
            value = 0.65 * noise(coarse, x, row, time) + 0.35 * noise(fine, x, row, -time)
            level = int((value * 0.75 + 0.5) * len(TONES))
            image.putpixel((x, y), TONES[max(0, min(len(TONES) - 1, level))])
    for star_x, star_y, phase in stars:
        shine = math.cos(2 * math.pi * (time - phase))
        if shine < 0.2:
            continue
        y = (star_y + scroll) % SIZE
        image.putpixel((star_x, y), STAR)
        if shine > 0.75:
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                image.putpixel(((star_x + dx) % SIZE, (y + dy) % SIZE), GLOW)
    return image


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    stars = [(3, 4, 0.0), (11, 2, 0.4), (7, 10, 0.7), (14, 13, 0.2), (1, 12, 0.55)]

    still = Image.new("RGB", (SIZE, SIZE * 32))
    for index in range(32):
        still.paste(frame(1331, index / 32, 0, stars).convert("RGB"), (0, SIZE * index))
    still.save(OUT / "molten_star_metal.png")
    (OUT / "molten_star_metal.png.mcmeta").write_text(json.dumps({"animation": {"frametime": 3}}, indent=2) + "\n")

    # Two by two copies a frame, the size the game cuts flowing sides from. It runs down one tile a loop.
    flow = Image.new("RGB", (SIZE * 2, SIZE * 2 * 16))
    for index in range(16):
        tile = frame(1331, index / 16, index, stars).convert("RGB")
        for corner in range(4):
            flow.paste(tile, (SIZE * (corner % 2), SIZE * 2 * index + SIZE * (corner // 2)))
    flow.save(OUT / "molten_star_metal_flow.png")
    (OUT / "molten_star_metal_flow.png.mcmeta").write_text(json.dumps({"animation": {"frametime": 3}}, indent=2) + "\n")


if __name__ == "__main__":
    main()
