"""Draws the slime channel's textures for both art sets (issue #1497).

Forged is original art, drawn here from nothing: a grey 16x16 tile the game tints with each slime
colour. It has the dark dimples of the coloured slime blocks and the soft shading of congealed slime,
with streaks of gloss along the flow. Gloss runs one pixel a frame, as fast as upstream's, and dimples
half that, so 32 frames loop without a jump and neighbouring channels line up. The still pair, for a channel with a redstone
signal, is the first frame of each.

Legacy is upstream 1.12's art (NOTICE.md). Its straight frames are 32 pixels wide, but the 1.12 models
only draw the top left 16x16 of each, so that is what is kept. The diagonal pair is copied as it is.

Usage: python3 scripts/generate_slime_channel_textures.py [<1.12 clone>]
"""
import math
import shutil
import sys
from pathlib import Path

from PIL import Image

RES = Path(__file__).resolve().parent.parent / "src/main/resources"
OUT = "assets/forgeweave/textures/derived/block"
META = '{\n  "animation": {\n    "frametime": 2\n  }\n}\n'
# The same animation, spelled out: a pack file may not be byte for byte the default one it covers.
LEGACY_META = META.replace('2\n', '2,\n    "width": 16,\n    "height": 16\n')
SIZE = 16
FRAMES = 32

BASE, SHADE, DIMPLE, DIMPLE_EDGE, GLOSS, GLINT = 226, 212, 176, 200, 244, 255
ALPHA, ALPHA_DIMPLE, ALPHA_GLOSS = 226, 236, 240

# Top left corner of each 2x2 dimple.
DIMPLES = [(2, 1), (9, 3), (5, 7), (13, 8), (1, 12), (10, 13)]
# Column, first row and length of each streak of gloss; the middle of it glints.
STREAKS = [(0, 2, 7), (4, 10, 6), (7, 0, 5), (12, 1, 6), (15, 11, 5), (8, 9, 4)]


def frame(step: int, diagonal: bool) -> Image.Image:
    """One frame, flowing down the tile, or down and to the right when diagonal."""
    img = Image.new("RGBA", (SIZE, SIZE))
    px = img.load()
    slow = step // 2
    for y in range(SIZE):
        for x in range(SIZE):
            across = (x - y) % SIZE if diagonal else x
            wave = math.sin(math.tau * (across / 8 + math.sin(math.tau * (y - slow) / SIZE) / 6))
            grey = SHADE if wave < -0.35 else BASE
            px[x, y] = (grey, grey, grey, ALPHA)
    for x, y in DIMPLES:
        for dy in range(3):
            for dx in range(3):
                at = ((x + dx + (slow if diagonal else 0)) % SIZE, (y + dy + slow) % SIZE)
                if dx < 2 and dy < 2:
                    px[at] = (DIMPLE, DIMPLE, DIMPLE, ALPHA_DIMPLE)
                elif dx + dy < 4:
                    px[at] = (DIMPLE_EDGE, DIMPLE_EDGE, DIMPLE_EDGE, ALPHA)
    for x, y, length in STREAKS:
        for i in range(length):
            row = (y + i + step) % SIZE
            at = ((x + row) % SIZE if diagonal else x, row)
            grey = GLINT if 0 < i < length - 1 and length > 4 else GLOSS
            px[at] = (grey, grey, grey, ALPHA_GLOSS)
    return img


def strip(frames: list) -> Image.Image:
    sheet = Image.new("RGBA", (SIZE, SIZE * len(frames)))
    for i, tile in enumerate(frames):
        sheet.paste(tile, (0, SIZE * i))
    return sheet


def save(folder: Path, name: str, frames: list, meta: str = META) -> None:
    folder.mkdir(parents=True, exist_ok=True)
    strip(frames).save(folder / f"slime_channel_{name}.png", optimize=True)
    if len(frames) > 1:
        (folder / f"slime_channel_{name}.png.mcmeta").write_text(meta)


def main() -> None:
    forged = RES / OUT
    for diagonal, moving, still in ((False, "flow", "still"), (True, "diagonal", "still_diagonal")):
        save(forged, moving, [frame(step, diagonal) for step in range(FRAMES)])
        save(forged, still, [frame(0, diagonal)])

    clone = Path(sys.argv[1] if len(sys.argv) > 1
                 else Path.home() / "development/minecraft/references/tinkers-1.12")
    fluids = clone / "resources/assets/tconstruct/textures/blocks/fluids"
    legacy = RES / "resourcepacks/legacy" / OUT
    for source, name in (("liquid_flow", "flow"), ("slime_channel_still", "still")):
        sheet = Image.open(fluids / f"{source}.png").convert("RGBA")
        save(legacy, name, [sheet.crop((0, y, SIZE, y + SIZE)) for y in range(0, sheet.height, 32)], LEGACY_META)
    for source, name in (("slime_channel_diagonal", "diagonal"), ("slime_channel_still_diagonal", "still_diagonal")):
        shutil.copyfile(fluids / f"{source}.png", legacy / f"slime_channel_{name}.png")
    (legacy / "slime_channel_diagonal.png.mcmeta").write_text(LEGACY_META)


if __name__ == "__main__":
    main()
