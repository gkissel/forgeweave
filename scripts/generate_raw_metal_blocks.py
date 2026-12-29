#!/usr/bin/env python3
"""Draws the raw storage blocks of cobalt and ardite (issue #1709).

Each is a vanilla raw metal block with its colours swapped, darkest to lightest, for a fixed ramp.
The ramps are the colours of raw_cobalt.png and raw_ardite.png, with a step mixed in where the item
leaves too wide a gap, so nine items and their block look like the same metal. Cobalt starts from
raw_gold_block because its item starts from raw_gold. Ardite's item is a netherite scrap, which has no
raw block, so it takes raw_iron_block, the shape most of the Track B raw blocks use.

The sources are read from the Minecraft client jar and never committed, as in
generate_track_b_ore_textures.py. Neither block comes from a Tinkers' clone.

Usage: python3 scripts/generate_raw_metal_blocks.py
Requires Pillow and a Minecraft 1.21.1 client jar in Gradle's caches (run `./gradlew build` once).
"""
from PIL import Image

from generate_track_b_ore_textures import BLOCK_DIR, VanillaAssets, find_vanilla_jar

# Block name: (vanilla source, ramp from darkest to lightest).
BLOCKS = {
    "raw_cobalt_block": ("raw_gold_block", ["003f97", "004ab2", "005ee2", "1372f7", "4c96fb", "8ebdff"]),
    "raw_ardite_block": ("raw_iron_block",
                         ["5e3300", "7f4400", "91540e", "b67428", "c6945a", "f7c58b", "ffe4c5"]),
}


def luminance(color: tuple[int, ...]) -> float:
    return 0.3 * color[0] + 0.59 * color[1] + 0.11 * color[2]


def swap_ramp(source: Image.Image, ramp: list[str]) -> Image.Image:
    """Replaces the source's colours, sorted by brightness, with `ramp`, one for one."""
    colors = sorted({color for _, color in source.getcolors()}, key=luminance)
    if len(colors) != len(ramp):
        raise ValueError(f"the source has {len(colors)} colours and the ramp {len(ramp)}")
    swap = {old: (*bytes.fromhex(new), 255) for old, new in zip(colors, ramp)}
    out = Image.new("RGBA", source.size)
    for y in range(source.height):
        for x in range(source.width):
            out.putpixel((x, y), swap[source.getpixel((x, y))])
    return out


def main() -> None:
    assets = VanillaAssets(find_vanilla_jar())
    for name, (source, ramp) in BLOCKS.items():
        swap_ramp(assets.block(source), ramp).save(BLOCK_DIR / f"{name}.png")
        print(f"wrote {name} from {source}")


if __name__ == "__main__":
    main()
