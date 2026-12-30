"""Draws the Feral Heart and the Sovereign Heart, the two items that raise Vital past its first level
(issue #1500).

Original art, drawn pixel by pixel below: nothing is read from vanilla or from an upstream clone, so
there is no NOTICE.md row. Each item has three candidates. PICK names the one that ships, and
--candidates writes all six to a folder of your choice, so another one can be looked at or swapped in.

Usage: python3 scripts/generate_vital_hearts.py [--candidates DIR]
Requires Pillow (`pip install pillow`).
"""
import sys
from pathlib import Path

from PIL import Image

ITEM_DIR = Path(__file__).resolve().parent.parent / "src/main/resources/assets/forgeweave/textures/item"

PICK = {"feral_heart": "a", "sovereign_heart": "a"}

FLESH = {"o": "2a0610", "d": "6e1020", "m": "a01c28", "l": "cc3434", "h": "f07a62", "v": "560a1c"}
ROYAL = {"o": "1c0a34", "d": "4a1a7c", "m": "7230b4", "l": "9c54dc", "h": "dca8ff"}

CANDIDATES = {
    # A beast's real heart, vessels and all.
    ("feral_heart", "a"): ({**FLESH, "a": "e04a3c", "A": "a42428", "b": "7c5a9c", "B": "4e3670"}, """
        .......oo..oo...
        ......obBooaAo..
        ......obBoaaAo..
        ...oooobBoaAooo.
        ..olllobBaaAmmdo
        .olhhllbmaAmmmdo
        .olhlllmmmvmmmdo
        .olhllmmmvmmmddo
        .ollllmvmvmmvdo.
        .ollmmmmvmmvmdo.
        ..ollmmvmmmvddo.
        ..odmmvmmmmddo..
        ...odmmmmmddo...
        ....oddmmddo....
        .....oodddo.....
        .......ooo......"""),
    # Held in the ribs it was torn out with.
    ("feral_heart", "b"): ({**FLESH, "w": "efe6cc", "u": "b7a583", "U": "7d6a50"}, """
        ................
        ................
        ...ooo.oo.ooo...
        ..olllowuollmo..
        .ouwwlmwummwwuo.
        .oUuwwwwuwwwuUo.
        .olUUuuwuuuUUdo.
        .ouwwllwummwwuo.
        .oUuwwwwuwwwuUo.
        ..oUUuuwuuuUUo..
        ...ouwwwuwwuo...
        ....oUuwuuUo....
        .....omwudo.....
        ......owuo......
        .......oo.......
        ................"""),
    # Still hot under three claw marks.
    ("feral_heart", "c"): ({**FLESH, "s": "ffe07a", "t": "ff8a2c", "T": "c24a18"}, """
        ................
        ................
        ...ooo....ooo...
        ..olllo..olmto..
        .olhltToommtsTo.
        .olhtsTmmmtsTdo.
        .oltsTmmmtsTmdo.
        .otsTmmmtsTmtTo.
        .olTmmmtsTmtsTo.
        ..ommmtsTmtsTo..
        ...omtsTmtsTo...
        ....osTmtsTo....
        .....omtsTo.....
        ......odTo......
        .......oo.......
        ................"""),
    # Crowned.
    ("sovereign_heart", "a"): ({**ROYAL, "g": "8a5210", "G": "c98a1e", "y": "ffd84a", "Y": "fff3a8", "r": "e8364a"}, """
        ....g..gg..g....
        ....ygGYyGgy....
        ....yyyrryyG....
        ....gGGGGGGg....
        ..oooggggggooo..
        .olhlmmoommmddo.
        .olhhlmmmmmmddo.
        .ollllmmmmmmddo.
        .ollmmmmmmmmddo.
        ..olmmmmmmmddo..
        ...ommmmmmddo...
        ....ommmmddo....
        .....ommddo.....
        ......omdo......
        .......oo.......
        ................"""),
    # Cut like a gem and set in gold.
    ("sovereign_heart", "b"): ({**ROYAL, "g": "8a5210", "G": "d6982a", "y": "ffe07a", "w": "f8ecff"}, """
        ................
        ...yyG....yGg...
        ..yhhlG..yllmg..
        .yhwhllGGlmmmdg.
        .yhhhllhhmmmddg.
        .Ghllhhwhhmmddg.
        .Glllhhhhlmdddg.
        .Gmllmhhlmmddog.
        ..Gmlmmllmddog..
        ...Gmmmllmdog...
        ....Gmmlmdog....
        .....Gmldog.....
        ......Gmog......
        .......gg.......
        ................
        ................"""),
    # Burnt black around a star.
    ("sovereign_heart", "c"): ({"o": "07090f", "d": "121826", "m": "1e2738", "l": "31405a", "h": "5c7596",
                                "c": "1fa6a0", "C": "56e6d2", "w": "f4fffb"}, """
        ................
        ................
        ...ooo....ooo...
        ..ollho..ollmo..
        .olhlcmoomcmddo.
        .olhmmcmCmcmddo.
        .olllmmCwCmmcdo.
        .olcmCCwwwCCmdo.
        ..ommmmCwCmmdo..
        ...omcmmCmcdo...
        ....ocmmcmdo....
        .....omcddo.....
        ......omdo......
        .......oo.......
        ................
        ................"""),
}


def draw(palette: dict[str, str], art: str) -> Image.Image:
    rows = [row.strip() for row in art.strip().splitlines()]
    assert len(rows) == 16 and all(len(row) == 16 for row in rows), [len(row) for row in rows]
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, key in enumerate(row):
            if key != ".":
                image.putpixel((x, y), (*bytes.fromhex(palette[key]), 255))
    return image


def main() -> None:
    if "--candidates" in sys.argv:
        folder = Path(sys.argv[sys.argv.index("--candidates") + 1])
        folder.mkdir(parents=True, exist_ok=True)
        for (item, letter), (palette, art) in CANDIDATES.items():
            draw(palette, art).save(folder / f"{item}_{letter}.png")
        return
    for item, letter in PICK.items():
        draw(*CANDIDATES[item, letter]).save(ITEM_DIR / f"{item}.png")


if __name__ == "__main__":
    main()
