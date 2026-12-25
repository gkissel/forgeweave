"""Draws the seared Caster's screen, `gui/seared_caster.png`: the main panel, the side panel, the fuel
gauge's frame, the arrow, the flame and the three button faces, at the places SearedCasterScreen reads
them from. Also draws the Alloy Caster's panel, `gui/alloy_caster.png`, with only the arrow buttons
beside it since that screen takes everything else from the seared Caster's sheet, `gui/caster_casts.png`,
the row with the selected cast and the window with every cast that both of those screens use, the Caster
Hub's, `gui/caster_hub.png`, and `gui/side_settings.png`, the pieces of the panel that SideSettingsPanel
puts next to any screen. All five are original art, so NOTICE.md has no row for them.

The block's own faces come from generate_seared_tier_textures.py.

Usage: python3 scripts/generate_seared_caster_textures.py
Requires Pillow (`pip install pillow`).
"""
from pathlib import Path

from PIL import Image, ImageDraw

TEXTURES = Path(__file__).resolve().parent.parent / "src/main/resources/assets/forgeweave/textures"

OUTLINE, FACE, LIGHT, DARK = (0, 0, 0), (198, 198, 198), (255, 255, 255), (85, 85, 85)
SLOT, SLOT_SHADE, SCREEN = (139, 139, 139), (55, 55, 55), (24, 24, 24)

# Row by row, one letter per colour: the flame and what is left of it when it's out.
FLAME = [
    "......r.......",
    "..r...rr...r..",
    "..rr..ro..rr..",
    "..ror.oor.ro..",
    ".roor.oyo.roo.",
    ".royorooyrooy.",
    ".oyyo.oyyo.oyo",
    ".oywoooywooywo",
    ".oywyooywyoywo",
    ".oywyyoywyoyyo",
    ".oyyyyoyyyoyyo",
    "..oyyo.oyyooo.",
    "..ooo..ooo.oo.",
    "...o....o...o.",
]
FLAME_LIT = {"r": (190, 58, 16), "o": (236, 124, 22), "y": (252, 206, 64), "w": (255, 246, 190)}
FLAME_OUT = {"r": (150, 150, 150), "o": (139, 139, 139), "y": (128, 128, 128), "w": (128, 128, 128)}


def panel(draw, x, y, w, h):
    draw.rectangle((x + 1, y, x + w - 2, y + h - 1), fill=OUTLINE)
    draw.rectangle((x, y + 1, x + w - 1, y + h - 2), fill=OUTLINE)
    draw.rectangle((x + 1, y + 1, x + w - 2, y + h - 2), fill=FACE)
    draw.rectangle((x + 1, y + 1, x + w - 4, y + 2), fill=LIGHT)
    draw.rectangle((x + 1, y + 1, x + 2, y + h - 4), fill=LIGHT)
    draw.rectangle((x + 3, y + h - 3, x + w - 2, y + h - 2), fill=DARK)
    draw.rectangle((x + w - 3, y + 3, x + w - 2, y + h - 2), fill=DARK)


def well(draw, x, y, w, h, fill=SLOT):
    draw.rectangle((x, y, x + w - 1, y + h - 1), fill=LIGHT)
    draw.rectangle((x, y, x + w - 2, y + h - 2), fill=SLOT_SHADE)
    draw.rectangle((x + 1, y + 1, x + w - 2, y + h - 2), fill=fill)


def grid(draw, x, y, columns, rows):
    for index in range(columns * rows):
        well(draw, x + index % columns * 18, y + index // columns * 18, 18, 18)


def button(draw, x, y, border, face, w=85, h=14):
    lit = tuple(min(255, value + 50) for value in face)
    draw.rectangle((x, y, x + w - 1, y + h - 1), fill=border)
    draw.rectangle((x + 1, y + 1, x + w - 2, y + h - 2), fill=face)
    draw.line((x + 1, y + 1, x + w - 2, y + 1), fill=lit)
    draw.line((x + 1, y + 1, x + 1, y + h - 2), fill=lit)
    draw.line((x + 1, y + h - 2, x + w - 2, y + h - 2), fill=tuple(value // 2 for value in face))


def arrow(draw, x, y, color):
    draw.rectangle((x, y + 6, x + 14, y + 10), fill=color)
    for step in range(8):
        draw.line((x + 15 + step, y + 1 + step, x + 15 + step, y + 15 - step), fill=color)


def small_arrow(draw, x, y, up, color):
    for step, half in enumerate((0, 1, 2)):
        row = y + step if up else y + 5 - step
        draw.line((x + 2 - half, row, x + 2 + half, row), fill=color)
    draw.line((x + 2, y + (3 if up else 0), x + 2, y + (5 if up else 2)), fill=color)


def gear(draw, x, y, color=(90, 90, 90), hole=FACE):
    draw.rectangle((x + 2, y + 2, x + 8, y + 8), fill=color)
    draw.rectangle((x + 4, y, x + 6, y + 10), fill=color)
    draw.rectangle((x, y + 4, x + 10, y + 6), fill=color)
    draw.point([(x + 1, y + 1), (x + 9, y + 1), (x + 1, y + 9), (x + 9, y + 9)], fill=color)
    draw.rectangle((x + 4, y + 4, x + 6, y + 6), fill=hole)


def side(draw, x, y, face, lit, pit=None):
    """One face of the unfolded cube. The game draws its ring, and the block's front, on top."""
    draw.rectangle((x, y, x + 15, y + 15), fill=(40, 40, 40))
    draw.rectangle((x + 1, y + 1, x + 14, y + 14), fill=face)
    draw.line((x + 1, y + 1, x + 14, y + 1), fill=lit)
    draw.line((x + 1, y + 1, x + 1, y + 14), fill=lit)
    draw.line((x + 2, y + 14, x + 14, y + 14), fill=(100, 100, 100))
    if pit:
        draw.rectangle((x + 3, y + 3, x + 12, y + 12), fill=pit)


def flame(image, x, y, colors):
    for row, line in enumerate(FLAME):
        for column, letter in enumerate(line):
            if letter in colors:
                image.putpixel((x + column, y + row), colors[letter] + (255,))


def main_panel(draw):
    """What both Casters' screens have."""
    panel(draw, 0, 0, 176, 200)
    well(draw, 84, 17, 18, 18)           # what is melting, or the alloy
    well(draw, 149, 17, 18, 18)          # the cast in use
    well(draw, 7, 99, 162, 13, SCREEN)   # the status line
    grid(draw, 7, 116, 9, 3)
    grid(draw, 7, 174, 9, 1)


def casts():
    sheet = Image.new("RGBA", (256, 256))
    draw = ImageDraw.Draw(sheet)
    panel(draw, 0, 0, 176, 105)
    for index in range(45):              # a pixel tighter than slots, to fit five rows
        well(draw, 7 + index % 9 * 18, 14 + index // 9 * 17, 18, 18)
    well(draw, 0, 105, 18, 18)           # the row: the cast, its name and the arrow
    well(draw, 20, 105, 124, 18, SCREEN)
    for x, border, face in ((144, OUTLINE, (111, 111, 111)), (162, LIGHT, (82, 110, 148))):   # closed and open
        button(draw, x, 105, border, face, 18, 18)
        draw.polygon([(x + 5, 112), (x + 13, 112), (x + 9, 116)], fill=LIGHT)
    return sheet


def alloy_screen():
    sheet = Image.new("RGBA", (256, 256))
    draw = ImageDraw.Draw(sheet)
    main_panel(draw)
    for tank in range(3):
        well(draw, 7 + tank * 18, 17, 18, 54)
    well(draw, 98, 39, 57, 14, SCREEN)   # the alloy's name
    button(draw, 176, 0, OUTLINE, (111, 111, 111), 14, 14)
    button(draw, 176, 14, LIGHT, (82, 110, 148), 14, 14)
    return sheet


def screen():
    sheet = Image.new("RGBA", (256, 256))
    draw = ImageDraw.Draw(sheet)
    main_panel(draw)
    well(draw, 7, 17, 54, 54)            # fluids
    panel(draw, 176, 0, 68, 80)
    grid(draw, 183, 17, 3, 3)
    well(draw, 176, 80, 14, 54)          # fuel
    arrow(draw, 192, 80, SLOT)
    arrow(draw, 192, 97, LIGHT)
    flame(sheet, 216, 80, FLAME_OUT)
    flame(sheet, 216, 94, FLAME_LIT)
    button(draw, 0, 200, OUTLINE, (111, 111, 111))
    button(draw, 0, 214, LIGHT, (82, 110, 148))
    button(draw, 0, 228, OUTLINE, (70, 70, 70))
    return sheet


def hub_screen():
    sheet = Image.new("RGBA", (256, 256))
    draw = ImageDraw.Draw(sheet)
    panel(draw, 0, 0, 176, 208)
    well(draw, 163, 17, 6, 137, SCREEN)  # the scroll bar
    well(draw, 7, 185, 162, 13, SCREEN)  # the status line
    well(draw, 0, 208, 154, 22, (170, 170, 170))   # a row of the list
    well(draw, 0, 230, 154, 22, (190, 190, 200))   # the row under the mouse
    for y, w in ((0, 46), (28, 54)):     # "Evenly" and "Fill first"
        button(draw, 176, y, OUTLINE, (111, 111, 111), w)
        button(draw, 176, y + 14, LIGHT, (82, 110, 148), w)
    return sheet


def side_settings():
    sheet = Image.new("RGBA", (128, 128))
    draw = ImageDraw.Draw(sheet)
    panel(draw, 0, 0, 94, 82)
    gear(draw, 6, 5)
    well(draw, 6, 18, 82, 58, (66, 68, 74))
    panel(draw, 94, 0, 24, 24)
    gear(draw, 100, 6)
    side(draw, 0, 82, (160, 160, 160), (205, 205, 205), SCREEN)
    side(draw, 16, 82, (125, 125, 125), (125, 125, 125))   # the face inside the multiblock
    side(draw, 32, 82, (160, 160, 160), (205, 205, 205))   # under the block's front
    for index, (up, color) in enumerate(((False, (70, 150, 255)), (True, (255, 150, 40)))):
        x = 48 + index * 32
        button(draw, x, 82, OUTLINE, (111, 111, 111), 16, 16)
        small_arrow(draw, x + 5, 86, up, (175, 175, 175))
        button(draw, x + 16, 82, LIGHT, (82, 110, 148), 16, 16)
        small_arrow(draw, x + 21, 86, up, color)
    return sheet


def main():
    (TEXTURES / "gui").mkdir(exist_ok=True)
    screen().save(TEXTURES / "gui/seared_caster.png")
    alloy_screen().save(TEXTURES / "gui/alloy_caster.png")
    casts().save(TEXTURES / "gui/caster_casts.png")
    hub_screen().save(TEXTURES / "gui/caster_hub.png")
    side_settings().save(TEXTURES / "gui/side_settings.png")

if __name__ == "__main__":
    main()
