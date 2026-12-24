#!/usr/bin/env python3
"""Melting and casting rows for the metals that melt but have no tool material (issues #1277 and #1335).

Each metal opens on its common ingot tag alone, so there is no list of provider item ids to keep. The
ingot row is the only melting row: MeltingForms prices every other form from it. `prefer` picks the
item a cast pours when several installed mods supply the metal. Eternal Ores is never listed, which
puts it after the mods that are.

A metal in THEIRS melts into another mod's fluid while that mod is installed, at that mod's own price for an
ingot, so moving the fluid between the two mods never makes metal. A metal in both THEIRS and OWN_FLUID gets
two sets of rows, and only one set loads.

Usage: python3 scripts/generate_common_metal_recipes.py
"""
import json
from fractions import Fraction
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
    # Issue #1335, from Create addons.
    "nethersteel": (1400, ["createbigcannons"]),
    "obdurium": (1400, ["createmetallurgy"]),
    "lithium": (1200, ["tfmg"]),
    "thorium": (1400, ["createnuclear"]),
}

# metal: (mod, its mB per ingot). The fluid is <mod>:molten_<metal>. The gate asks for its bucket rather than
# for the mod, because a version of the mod without the fluid would make the row fail to parse.
THEIRS = {
    "nethersteel": ("createbigcannons", 90),
    "obdurium": ("createmetallurgy", 90),
    "lithium": ("createmetallurgy", 90),
}
OWN_FLUID = METALS.keys() - {"nethersteel", "obdurium"}

# Create Nuclear makes a thorium ingot from 8 dusts (25 mB of its fluid each, 200 mB an ingot), and a raw
# thorium is worth one dust. At the usual one ingot each, melting them would be 8 times cheaper than the mod.
# An ore block drops 2 to 5 raw thorium.
THORIUM_DUST = 144 // 8
CREATE_NUCLEAR_THORIUM = {
    "thorium_dust": (["createnuclear:thorium_dust"], THORIUM_DUST, False),
    "thorium_raw": (["createnuclear:raw_thorium"], THORIUM_DUST, True),
    "thorium_ore": (["createnuclear:thorium_ore", "createnuclear:deepslate_thorium_ore"], THORIUM_DUST * 7 // 2, True),
}

INGOT = 144
# casting row: (tag family, ingots, station and cast)
CASTS = {
    "ingot": ("ingots", Fraction(1), {"station": "table", "cast": {"item": "forgeweave:cast_ingot"}}),
    "clay_ingot": ("ingots", Fraction(1), {"station": "table", "cast": {"item": "forgeweave:clay_cast_ingot"}}),
    "nugget": ("nuggets", Fraction(1, 9), {"station": "table", "cast": {"item": "forgeweave:cast_nugget"}}),
    "clay_nugget": ("nuggets", Fraction(1, 9), {"station": "table", "cast": {"item": "forgeweave:clay_cast_nugget"}}),
    "block": ("storage_blocks", Fraction(9), {"station": "basin"}),
}


def filled(tag: str) -> dict:
    return {"type": "forgeweave:common_tag_filled", "tags": [tag]}


def write(path: Path, row: dict) -> None:
    path.write_text(json.dumps(row, indent=2) + "\n")


def item_exists(item: str) -> dict:
    return {"type": "neoforge:item_exists", "item": item}


def sources(metal: str) -> list[tuple[str, str, int, list[dict]]]:
    """(file name suffix, fluid, mB per ingot, extra conditions) for each fluid the metal can melt into."""
    found, bucket = [], None
    if metal in THEIRS:
        mod, ingot = THEIRS[metal]
        fluid = f"{mod}:molten_{metal}"
        bucket = item_exists(f"{fluid}_bucket")
        found.append((f"_{mod}" if metal in OWN_FLUID else "", fluid, ingot, [bucket]))
    if metal in OWN_FLUID:
        found.append(("", f"forgeweave:molten_{metal}", INGOT,
                      [{"type": "neoforge:not", "value": bucket}] if bucket else []))
    return found


def main() -> None:
    for metal, (temperature, prefer) in METALS.items():
        for suffix, fluid, ingot, extra in sources(metal):
            gate = [filled(f"c:ingots/{metal}"), *extra]
            write(DATA / f"melting_recipe/{metal}_ingot{suffix}.json", {
                "input": {"tag": f"c:ingots/{metal}"},
                "fluid": fluid,
                "amount": ingot,
                "temperature": temperature,
                "neoforge:conditions": gate,
            })
            for form, (family, ingots, station) in CASTS.items():
                tag = f"c:{family}/{metal}"
                write(DATA / f"casting_recipe/{form}_{metal}{suffix}_common.json", {
                    **station,
                    "fluid": fluid,
                    "amount": int(ingot * ingots),
                    "result": {"common_tag": [tag], "prefer": prefer},
                    **({"consumes_cast": True} if form.startswith("clay_") else {}),
                    "neoforge:conditions": gate if family == "ingots" else [*gate, filled(tag)],
                })
    for name, (items, amount, ore) in CREATE_NUCLEAR_THORIUM.items():
        write(DATA / f"melting_recipe/{name}_createnuclear.json", {
            "input": {"item": items[0]} if len(items) == 1 else [{"item": item} for item in items],
            "fluid": "forgeweave:molten_thorium",
            "amount": amount,
            "temperature": METALS["thorium"][0],
            **({"ore": True} if ore else {}),
            "neoforge:conditions": [item_exists(item) for item in items],
        })


if __name__ == "__main__":
    main()
