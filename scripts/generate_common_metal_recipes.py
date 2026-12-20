#!/usr/bin/env python3
"""Melting and casting rows for the metals that have a molten fluid but no tool material (issue #1277).

Each metal opens on its common ingot tag alone, so there is no list of provider item ids to keep. The
ingot row is the only melting row: MeltingForms prices every other form from it. `prefer` picks the
item a cast pours when several installed mods supply the metal. Eternal Ores is never listed, which
puts it after the mods that are.

Usage: python3 scripts/generate_common_metal_recipes.py
"""
import json
from pathlib import Path

DATA = Path(__file__).resolve().parent.parent / "src/main/resources/data/forgeweave/forgeweave"

# metal: (melting temperature, preferred mods). 1200 melts over lava, 1400 needs blazing blood, the same
# two steps scripts/_compat_smeltery_data.py gives iron-tier and diamond-tier metals.
METALS = {
    "lumium": (1200, ["alltheores", "ftbmaterials"]),
    "signalum": (1200, ["alltheores"]),
    "enderium": (1400, ["alltheores"]),
    "cast_iron": (1200, ["createbigcannons", "tfmg", "ftbstuff"]),
    "stainless_steel": (1400, ["modern_industrialization", "ftbmaterials"]),
    "plutonium": (1400, ["modern_industrialization", "ftbmaterials"]),
    "antimony": (1200, ["modern_industrialization", "ftbmaterials"]),
}

INGOT = 144
# casting row: (tag family, amount, station and cast)
CASTS = {
    "ingot": ("ingots", INGOT, {"station": "table", "cast": {"item": "forgeweave:cast_ingot"}}),
    "clay_ingot": ("ingots", INGOT, {"station": "table", "cast": {"item": "forgeweave:clay_cast_ingot"}}),
    "nugget": ("nuggets", INGOT // 9, {"station": "table", "cast": {"item": "forgeweave:cast_nugget"}}),
    "clay_nugget": ("nuggets", INGOT // 9, {"station": "table", "cast": {"item": "forgeweave:clay_cast_nugget"}}),
    "block": ("storage_blocks", INGOT * 9, {"station": "basin"}),
}


def filled(tag: str) -> dict:
    return {"type": "forgeweave:common_tag_filled", "tags": [tag]}


def write(path: Path, row: dict) -> None:
    path.write_text(json.dumps(row, indent=2) + "\n")


def main() -> None:
    for metal, (temperature, prefer) in METALS.items():
        fluid = f"forgeweave:molten_{metal}"
        gate = filled(f"c:ingots/{metal}")
        write(DATA / f"melting_recipe/{metal}_ingot.json", {
            "input": {"tag": f"c:ingots/{metal}"},
            "fluid": fluid,
            "amount": INGOT,
            "temperature": temperature,
            "neoforge:conditions": [gate],
        })
        for form, (family, amount, station) in CASTS.items():
            tag = f"c:{family}/{metal}"
            write(DATA / f"casting_recipe/{form}_{metal}_common.json", {
                **station,
                "fluid": fluid,
                "amount": amount,
                "result": {"common_tag": [tag], "prefer": prefer},
                **({"consumes_cast": True} if form.startswith("clay_") else {}),
                "neoforge:conditions": [gate] if family == "ingots" else [gate, filled(tag)],
            })


if __name__ == "__main__":
    main()
