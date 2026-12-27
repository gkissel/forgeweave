"""Plate and gear casting rows for every metal with a molten fluid.

Upstream 1.12 registers both for each metal it melts, next to the ingot and nugget pours
(TinkerSmeltery#registerOredictMeltingCasting): a plate for one ingot and a gear for four, the cast kept.
Here a metal is a melting row that takes its common ingot tag. The rows use that row's fluid, ingot price
and gate, and also wait for a plate or gear to exist. They pour whichever one is tagged. Elementarium's own
six metals name its items instead: it writes its tags while the game runs, and the tag condition reads the tag
files a mod ships, so with that mod alone it never passed.

`amount` is the usual price. Some mods make a gear from one or two ingots, and MeltingForms melts it for that
much, so CastingRecipe lowers the price to match when it picks such a gear. Do not write those mods here.

Usage: python3 scripts/generate_plate_gear_casting.py
"""
import json
from pathlib import Path

from _compat_smeltery_data import COMMON_TAG_CONDITION, FALLBACK_LAST_NAMESPACES, INGOT_RESULT_OVERRIDES, extract_provider_items
from generate_common_metal_recipes import METALS
from generate_compat_smeltery import CASTING_DIR, MELTING_DIR, ROOT, TAGGED_ITEM_METALS, elementarium_gates, write_json

OWN_FORMS = ROOT / "src/generated/resources/data/c/tags/item"
FORMS = {"plate": ("plates", 1), "gear": ("gears", 4)}


def item_conditions(gate: list[dict]) -> list[dict]:
    """The gate without its `not` entries, which name items the metal does not come from."""
    return [entry for entry in gate if entry["type"] != "neoforge:not"]


def ingot_row(metal: str) -> Path:
    """Quartz enriched iron has an item row beside its tag row; the tag row is the one with every provider."""
    tagged = MELTING_DIR / f"{metal}_ingot.json"
    return tagged if tagged.exists() else MELTING_DIR / f"{metal}.json"


def metals() -> dict[str, dict]:
    """File name stem -> fluid, mB per ingot, common metal names and gate. Two rows into one fluid are one metal."""
    found: dict[str, dict] = {}
    for path in sorted(MELTING_DIR.glob("*.json")):
        row = json.loads(path.read_text())
        values = row["input"] if isinstance(row["input"], list) else [row["input"]]
        names = [value["tag"].removeprefix("c:ingots/") for value in values
                 if value.get("tag", "").startswith("c:ingots/")]
        metal = path.stem.removesuffix("_ingot")
        if not names and metal in TAGGED_ITEM_METALS and path == ingot_row(metal):
            names = [metal]
        if not names:
            continue
        gate = elementarium_gates(row.get("neoforge:conditions", []))[0]
        same = next((metal for metal in found.values() if metal["fluid"] == row["fluid"]), None)
        if same:
            assert (same["ingot"], same["gate"]) == (row["amount"], gate), path
            same["names"] += [name for name in names if name not in same["names"]]
            continue
        found[path.stem.replace("_ingot", "", 1)] = {
            "fluid": row["fluid"], "ingot": row["amount"], "names": names, "gate": gate}
    return found


def second_provider_rows() -> None:
    """The rows for a mod that shares a metal with Elementarium (palladium, issue #1485). They open on that
    mod's ingot and pour whichever plate or gear is tagged, after Elementarium's own."""
    total = 0
    for path in sorted(MELTING_DIR.glob("elementarium_*_ingot.json")):
        melting = json.loads(path.read_text())
        name = melting["input"]["tag"].removeprefix("c:ingots/")
        for rank, other in enumerate(elementarium_gates(melting.get("neoforge:conditions", []))[1], 1):
            mod = other["item"].split(":")[0]
            for form, (family, ingots) in FORMS.items():
                tags = [f"c:{family}/{name}"]
                for clay in ("", "clay_"):
                    write_json(CASTING_DIR / f"{clay}{form}_elementarium_{name}_{mod}.json", {
                        "station": "table",
                        "cast": {"item": f"forgeweave:{clay}cast_{form}"},
                        "fluid": melting["fluid"],
                        "amount": melting["amount"] * ingots,
                        "result": {"common_tag": tags, "prefer": [mod]},
                        **({"consumes_cast": True} if clay else {}),
                        "neoforge:conditions": [other, {"type": COMMON_TAG_CONDITION, "tags": tags}],
                        "priority": -rank,
                    })
                    total += 1
    print(f"wrote {total} plate and gear casting recipes for a second mod's metal")


def main() -> None:
    total = 0
    for stem, metal in metals().items():
        name = metal["names"][0]
        listed = METALS[name][1] if name in METALS else [
            item.split(":")[0] for item in extract_provider_items(item_conditions(metal["gate"]))]
        for form, (family, ingots) in FORMS.items():
            own = ["forgeweave"] if (OWN_FORMS / family / f"{name}.json").exists() else []
            prefer = [mod for mod in dict.fromkeys(own + listed) if mod not in FALLBACK_LAST_NAMESPACES]
            tags = [f"c:{family}/{metal_name}" for metal_name in metal["names"]]
            result = {"common_tag": tags, **({"prefer": prefer} if prefer else {})}
            waits_for = {"type": COMMON_TAG_CONDITION, "tags": tags}
            suffix = "_common"
            if stem in INGOT_RESULT_OVERRIDES:
                item = INGOT_RESULT_OVERRIDES[stem].removesuffix("ingot") + form
                result, waits_for, suffix = {"id": item}, {"type": "neoforge:item_exists", "item": item}, ""
            for clay in ("", "clay_"):
                write_json(CASTING_DIR / f"{clay}{form}_{stem}{suffix}.json", {
                    "station": "table",
                    "cast": {"item": f"forgeweave:{clay}cast_{form}"},
                    "fluid": metal["fluid"],
                    "amount": metal["ingot"] * ingots,
                    "result": result,
                    **({"consumes_cast": True} if clay else {}),
                    "neoforge:conditions": [*metal["gate"], waits_for],
                })
                total += 1
    print(f"wrote {total} plate and gear casting recipes")


if __name__ == "__main__":
    main()
    second_provider_rows()
