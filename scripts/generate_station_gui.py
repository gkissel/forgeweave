"""Draws the energized tank's screen: its panel and the GUI sprites laid over it.

Original Forgeweave art, drawn here from flat colours and small character maps, so there is no
NOTICE.md row. The `station` sprites are shared by any machine screen of the same family; they are
nine-sliced, so one file covers every size. `EnergizedTankScreen` says where each piece goes.

Usage: python3 scripts/generate_station_gui.py
Requires Pillow (`pip install pillow`).
"""
import json
from pathlib import Path

from PIL import Image

GUI = Path(__file__).resolve().parent.parent / "src/main/resources/assets/forgeweave/textures/gui"
SPRITES = GUI / "sprites"
SHEET = 256

BLACK, WHITE = (0, 0, 0), (255, 255, 255)
PANEL, PANEL_SHADOW = (198, 198, 198), (85, 85, 85)
RECESS_EDGE, RECESS = (55, 55, 55), (139, 139, 139)
STATUS_BACK = (24, 24, 24)
MARK = (140, 20, 20)

# The energy column. Each cell is lit from the top left: highlight, body, shaded bottom row.
CELL_BACK, CELL_EMPTY = (40, 36, 32), (70, 62, 54)
AMBER = [(255, 210, 74), (237, 162, 28), (168, 98, 14)]
HOT = [(255, 194, 122), (255, 122, 42), (194, 58, 16)]

# The overdrive switch.
TRACK_OFF, TRACK_ON = (60, 56, 52), (150, 62, 18)
KNOB, KNOB_LIGHT, KNOB_SHADE = (111, 111, 111), (161, 161, 161), (55, 55, 55)
KNOB_DEAD, KNOB_DEAD_LIGHT, KNOB_DEAD_SHADE = (70, 70, 70), (96, 96, 96), (42, 42, 42)
BOLT = """
...WX
..WX.
.WX..
WXXXY
..XY.
.XY..
.Y..."""
BOLT_ON = [(255, 251, 232), (255, 194, 122), (255, 122, 42)]
BOLT_OFF = [(150, 150, 150)] * 3

# Panel layout, the same numbers EnergizedTankMenu and EnergizedTankScreen use.
PANEL_SIZE = (176, 177)
GAUGE = (7, 17, 54, 54)
INVENTORY = (7, 92)
HOTBAR_Y = 150
SLOT = 18


def blank(width: int, height: int) -> Image.Image:
    return Image.new("RGBA", (width, height))


def fill(image: Image.Image, x: int, y: int, width: int, height: int, colour: tuple) -> None:
    image.paste(colour + (255,), (x, y, x + width, y + height))


def recess(image: Image.Image, x: int, y: int, width: int, height: int, inside: tuple) -> None:
    """A box let into the panel: dark along the top and left, light along the bottom and right."""
    fill(image, x, y, width, height, WHITE)
    fill(image, x, y, width - 1, height - 1, RECESS_EDGE)
    fill(image, x + 1, y + 1, width - 2, height - 2, inside)


def panel() -> Image.Image:
    image, (width, height) = blank(SHEET, SHEET), PANEL_SIZE
    fill(image, 1, 0, width - 2, height, BLACK)
    fill(image, 0, 1, width, height - 2, BLACK)
    fill(image, 1, 1, width - 2, height - 2, PANEL)
    fill(image, 1, 1, width - 4, 2, WHITE)
    fill(image, 1, 1, 2, height - 4, WHITE)
    fill(image, 3, height - 3, width - 4, 2, PANEL_SHADOW)
    fill(image, width - 3, 3, 2, height - 4, PANEL_SHADOW)
    recess(image, *GAUGE, RECESS)
    x, y = INVENTORY
    for row_y in (y, y + SLOT, y + 2 * SLOT, HOTBAR_Y):
        for column in range(9):
            recess(image, x + column * SLOT, row_y, SLOT, SLOT, RECESS)
    return image


def boxed(width: int, height: int, inside: tuple) -> Image.Image:
    image = blank(width, height)
    recess(image, 0, 0, width, height, inside)
    return image


def cell(highlight: tuple, body: tuple, shade: tuple) -> Image.Image:
    image = blank(14, 5)
    fill(image, 0, 0, 14, 5, body)
    fill(image, 0, 0, 14, 1, highlight)
    fill(image, 0, 0, 1, 4, highlight)
    fill(image, 0, 4, 14, 1, shade)
    return image


def knob(outline: tuple, body: tuple, light: tuple, shade: tuple) -> Image.Image:
    image = blank(15, 15)
    fill(image, 0, 0, 15, 15, outline)
    fill(image, 1, 1, 13, 13, body)
    fill(image, 1, 1, 13, 1, light)
    fill(image, 1, 1, 1, 13, light)
    fill(image, 1, 13, 13, 1, shade)
    return image


def bolt(colours: list) -> Image.Image:
    rows = BOLT.split()
    image = blank(len(rows[0]), len(rows))
    for y, row in enumerate(rows):
        for x, pixel in enumerate(row):
            if pixel != ".":
                image.putpixel((x, y), colours["WXY".index(pixel)] + (255,))
    return image


def gauge_marks() -> Image.Image:
    """Quarter marks down the left of a 52px gauge, the middle one longer."""
    image = blank(52, 52)
    for y, width in ((13, 6), (26, 9), (39, 6)):
        fill(image, 0, y, width, 1, MARK)
    return image


def save(image: Image.Image, name: str, sliced: bool = False) -> None:
    path = SPRITES / f"{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)
    if sliced:
        scaling = {"type": "nine_slice", "width": image.width, "height": image.height, "border": 1}
        (path.parent / f"{path.name}.mcmeta").write_text(
            json.dumps({"gui": {"scaling": scaling}}, indent=2) + "\n")
    print(f"wrote {name}.png")


def main() -> None:
    GUI.mkdir(parents=True, exist_ok=True)
    panel().save(GUI / "energized_tank.png")
    save(boxed(SLOT, 13, STATUS_BACK), "station/status_line", sliced=True)
    save(boxed(SLOT, 54, CELL_BACK), "station/energy_cells", sliced=True)
    save(cell(CELL_EMPTY, CELL_EMPTY, CELL_EMPTY), "station/energy_cell_empty", sliced=True)
    save(cell(*AMBER), "station/energy_cell", sliced=True)
    save(cell(*HOT), "station/energy_cell_overdrive", sliced=True)
    save(gauge_marks(), "station/gauge_marks")
    save(boxed(30, 17, TRACK_OFF), "energized_tank/switch_off")
    save(boxed(30, 17, TRACK_ON), "energized_tank/switch_on")
    save(knob(BLACK, KNOB, KNOB_LIGHT, KNOB_SHADE), "energized_tank/knob")
    save(knob(WHITE, KNOB, KNOB_LIGHT, KNOB_SHADE), "energized_tank/knob_highlighted")
    save(knob(BLACK, KNOB_DEAD, KNOB_DEAD_LIGHT, KNOB_DEAD_SHADE), "energized_tank/knob_disabled")
    save(bolt(BOLT_OFF), "energized_tank/bolt_off")
    save(bolt(BOLT_ON), "energized_tank/bolt_on")


if __name__ == "__main__":
    main()
