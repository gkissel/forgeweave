#!/usr/bin/env python3
"""Generates the shield's art and held model (issue #1261).

Original art: no upstream generation of this project's references has a shield built from parts, so
nothing here is derived and there is no NOTICE.md row. Two grids below are the whole source. LAYERS
says which part draws a pixel and SHADES picks its grey off the 68/160/196/219/251 ramp every tool
sprite uses (`ForgeweaveItemColors` multiplies each layer by its part's material colour).

It writes:

* `textures/tools/shield_{handle,head,binding}.png`: the grip's strap, the plate, and the rim with
  its boss.
* `textures/tools/shield_head_broken.png`: the same plate with a piece knocked out and a crack.
* `models/item/shield_base.json`: a solid model cut from the same grids, every face mapped back onto
  the pixel it came from. Seen square on, which is how a slot draws it, it is exactly the sprite, so
  the icon and the held shield cannot drift apart, and the material finishes
  (`ModifierOverlayModels`) land on both.
* `models/item/shield_base_blocking.json`: the raised poses over that geometry.

A flat `item/handheld` layer stack was not an option: a shield is seen from the front and the back,
and a one-pixel slab has neither a boss nor a grip.

Usage: python3 scripts/generate_shield_art.py
Requires Pillow (`pip install pillow`).
"""
import json
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/forgeweave"
TOOLS = ASSETS / "textures/tools"
MODELS = ASSETS / "models/item"

RAMP = {"1": 68, "2": 160, "3": 196, "4": 219, "5": 251}

# G = grip (tool_handle), H = plate (large_plate), B = rim and boss (tool_binding).
LAYERS = [
    "................",
    ".BBBBBBBBBBBBBB.",
    ".BBBBBBBBBBBBBB.",
    ".BBHHHHGGHHHHBB.",
    ".BBHHHHGGHHHHBB.",
    ".BBHHHHBBHHHHBB.",
    ".BBHHHBBBBHHHBB.",
    ".BBHHBBBBBBHHBB.",
    ".BBHHBBBBBBHHBB.",
    ".BBHHHBBBBHHHBB.",
    "..BBHHHBBHHHBB..",
    "..BBHHHGGHHHBB..",
    "...BBHHGGHHBB...",
    "....BBHGGHBB....",
    ".....BBBBBB.....",
    ".......BB.......",
]

# Light from the top left: the rim's top and left run bright, its right and foot run dark, and the
# rim drops a row of shadow on the plate.
SHADES = [
    "................",
    ".11111111111111.",
    ".15555555555441.",
    ".15222222222231.",
    ".15244442443331.",
    ".15244411443331.",
    ".15244154143321.",
    ".15241554313321.",
    ".14241443213321.",
    ".14244132143221.",
    "..142441143221..",
    "..142444243221..",
    "...1424424221...",
    "....14432221....",
    ".....133221.....",
    ".......11.......",
]

# The broken plate: '.' is knocked out, a digit redraws the pixel, anything else keeps it.
BROKEN_PLATE = [
    "________________",
    "________________",
    "________________",
    "________1....___",
    "_________1...___",
    "_________1...___",
    "__________1..___",
    "___________1.___",
    "___11______1____",
    "___..1__________",
    "____..1_________",
    "____...1________",
    "_____..1________",
    "______1_________",
    "________________",
    "________________",
]

LAYER_OF = {"G": ("handle", 0), "H": ("head", 1), "B": ("binding", 2)}

# How far each part stands out, back to front, with the shield facing +z.
PLATE_Z = (7.5, 8.5)
RIM_Z = (7.0, 9.0)
STRAP_Z = (8.0, 9.0)
BOSS_EDGE_Z = (8.0, 9.5)
BOSS_Z = (8.0, 10.5)


def cells():
    return {(x, y): LAYERS[y][x] for y in range(16) for x in range(16) if LAYERS[y][x] != "."}


def is_boss(x, y):
    return LAYERS[y][x] == "B" and 5 <= x <= 10 and 5 <= y <= 10


def depth(x, y):
    """The (back, front) z of one pixel's column."""
    part = LAYERS[y][x]
    if part == "H":
        return PLATE_Z
    if part == "G":
        return STRAP_Z
    if is_boss(x, y):
        return BOSS_EDGE_Z if SHADES[y][x] == "1" else BOSS_Z
    return RIM_Z


def write_layers():
    for part, (name, _) in LAYER_OF.items():
        image = Image.new("RGBA", (16, 16))
        for (x, y), owner in cells().items():
            if owner == part:
                grey = RAMP[SHADES[y][x]]
                image.putpixel((x, y), (grey, grey, grey, 255))
        image.save(TOOLS / f"shield_{name}.png")
    broken = Image.open(TOOLS / "shield_head.png")
    for (x, y), owner in cells().items():
        mark = BROKEN_PLATE[y][x]
        if owner != "H" or mark == "_":
            continue
        grey = RAMP.get(mark)
        broken.putpixel((x, y), (grey, grey, grey, 255) if grey else (0, 0, 0, 0))
    broken.save(TOOLS / "shield_head_broken.png")


def rectangles(keys):
    """Greedy cover of a {pixel: key} map by same-key rectangles, so a run of pixels is one cuboid."""
    left = dict(keys)
    while left:
        x0, y0 = min(left, key=lambda cell: (cell[1], cell[0]))
        key = left[(x0, y0)]
        x1 = x0
        while left.get((x1 + 1, y0)) == key:
            x1 += 1
        y1 = y0
        while all(left.get((x, y1 + 1)) == key for x in range(x0, x1 + 1)):
            y1 += 1
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                del left[(x, y)]
        yield x0, y0, x1 + 1, y1 + 1, key


def face(uv, tint):
    return {"uv": uv, "texture": f"#layer{tint}", "tintindex": tint}


def cuboid(x0, y0, x1, y1, back, front, tint, hidden=()):
    """One extruded rectangle of sprite pixels. Model y runs up where sprite rows run down."""
    faces = {
        "south": face([x0, y0, x1, y1], tint),
        "north": face([x1, y0, x0, y1], tint),
        "up": face([x0, y0, x1, y0 + 1], tint),
        "down": face([x0, y1 - 1, x1, y1], tint),
        "west": face([x0, y0, x0 + 1, y1], tint),
        "east": face([x1 - 1, y0, x1, y1], tint),
    }
    return {
        "from": [x0, 16 - y1, back],
        "to": [x1, 16 - y0, front],
        "faces": {side: value for side, value in faces.items() if side not in hidden},
    }


def elements():
    result = []
    keyed = {cell: (owner, depth(*cell)) for cell, owner in cells().items()}
    for x0, y0, x1, y1, (owner, (back, front)) in rectangles(keyed):
        hidden = ["north"] if owner == "G" or is_boss(x0, y0) else []
        result.append(cuboid(x0, y0, x1, y1, back, front, LAYER_OF[owner][1], hidden))
    # The plate runs on behind the strap and the boss. Each row borrows the plate pixel beside it.
    for x0, y0, x1, y1, _ in rectangles({cell: cell[1] for cell, owner in cells().items()
                                         if owner == "G" or is_boss(*cell)}):
        result.append({
            "from": [x0, 16 - y1, PLATE_Z[0]],
            "to": [x1, 16 - y0, STRAP_Z[0]],
            "faces": {"north": face([x0 - 1, y0, x0, y1], LAYER_OF["H"][1])},
        })
    # The grip: an upright bar on two posts. The strap's lower run is where its colour comes from.
    for low, high, back, front in ((5, 11, 4, 5), (5, 6, 5, 7.5), (10, 11, 5, 7.5)):
        uv = [7, 11, 9, 13]
        result.append({
            "from": [7, low, back],
            "to": [9, high, front],
            "faces": {side: face(uv, LAYER_OF["G"][1]) for side in ("north", "south", "east", "west", "up", "down")},
        })
    return result


def pose(rotation=(0, 0, 0), translation=(0, 0, 0), scale=1.0):
    return {"rotation": list(rotation), "translation": list(translation), "scale": [scale] * 3}


# Vanilla's shield poses carried over to this model's centre and size, except that at rest it hangs
# with the point down, where vanilla carries its rectangle on its side. Left hands are left out on
# purpose: vanilla then mirrors the right hand's entry, and the shield is symmetric.
IDLE = {
    "thirdperson_righthand": pose((0, 90, 90), (3.5, -1.5, 2), 1.2),
    "firstperson_righthand": pose((0, 180, 5), (1.5, -5.8, -2), 1.3),
    "ground": pose((0, 0, 0), (0, 2, 0), 0.5),
    "head": pose((0, 180, 0), (0, 13, 7)),
    "fixed": pose((0, 180, 0)),
}
BLOCKING = {
    "thirdperson_righthand": pose((45, 155, 0), scale=1.2),
    "firstperson_righthand": pose((0, 180, -5), (-5.2, -1.1, -3), 1.2),
}


def write_models():
    base = {
        "gui_light": "front",
        "textures": {"particle": "#layer1"},
        "elements": elements(),
        "display": IDLE,
    }
    blocking = {"parent": "forgeweave:item/shield_base", "display": BLOCKING}
    for name, model in (("shield_base", base), ("shield_base_blocking", blocking)):
        (MODELS / f"{name}.json").write_text(json.dumps(model, indent=2) + "\n")


def main():
    TOOLS.mkdir(parents=True, exist_ok=True)
    MODELS.mkdir(parents=True, exist_ok=True)
    write_layers()
    write_models()
    print(f"shield: 3 layers, 1 broken layer, {len(elements())} model elements")


if __name__ == "__main__":
    main()
