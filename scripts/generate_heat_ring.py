"""Draws the eight frames of forgeweave:heat_ring, the wave of Fifth Heat and Flashpoint (issue #1735).

Original Forgeweave art, no source image. A ring opens from the middle to the edge of a 96x96 tile, which is
16 pixels a block at the 3-block radius of Fifth Heat. It starts white hot, cools to red and breaks into
embers. Run from the repository root: python3 scripts/generate_heat_ring.py
"""
import json
import math
import random
from pathlib import Path

from PIL import Image

ASSETS = Path("src/main/resources/assets/forgeweave")
SIZE, FRAMES = 96, 8
# Outer rim to inner trail.
RAMP = ["5a1022", "a3202c", "e0482c", "ff8a34", "ffc65a", "fff2c4"]


def frame(index: int) -> Image.Image:
    progress = (index + 1) / FRAMES
    radius = 46.0 * (1 - (1 - progress) ** 1.8)
    width = 13.0 * (1 - progress * 0.45)
    heat = 1.0 - progress * 0.62
    noise = random.Random(1735)
    ragged = [noise.uniform(-1.6, 1.6) for _ in range(48)]
    image = Image.new("RGBA", (SIZE, SIZE))
    for y in range(SIZE):
        for x in range(SIZE):
            keep = noise.random()
            dx, dy = x - SIZE / 2 + 0.5, y - SIZE / 2 + 0.5
            spoke = (math.atan2(dy, dx) / math.tau + 0.5) * len(ragged)
            here, after = ragged[int(spoke) % len(ragged)], ragged[(int(spoke) + 1) % len(ragged)]
            edge = radius + (here + (after - here) * (spoke % 1)) * progress
            depth = (edge - math.hypot(dx, dy)) / width  # 0 on the rim, 1 at the end of the trail
            if not 0 <= depth < 1 or keep < (progress - 0.6) * 1.5 + depth * 0.35:
                continue
            shade = (1 - abs(depth - 0.3) / 0.7) * heat * len(RAMP)
            color = RAMP[max(0, min(len(RAMP) - 1, int(shade)))]
            image.putpixel((x, y), (*bytes.fromhex(color), 255 if depth < 0.6 else 170))
    return image


def main() -> None:
    textures = ASSETS / "textures/particle"
    for index in range(FRAMES):
        frame(index).save(textures / f"heat_ring_{index}.png")
    definition = {"textures": [f"forgeweave:heat_ring_{index}" for index in range(FRAMES)]}
    (ASSETS / "particles/heat_ring.json").write_text(json.dumps(definition, indent=2) + "\n")


if __name__ == "__main__":
    main()
