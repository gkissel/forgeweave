"""Fill common-tag melting gaps for supported metals without replacing existing recipes.

New forms do not belong here. dev.gkissel.forgeweave.recipe.MeltingForms prices every form of a metal
from its ingot row, so a form needs a row of its own only when its price is an exception.
"""

import json
from pathlib import Path

from _compat_smeltery_data import melt_temperature

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "src/main/resources/data/forgeweave/forgeweave"
ORE_METALS = {
    "aluminium", "copper", "gold", "iesnium", "iridium", "iron", "lead", "nickel",
    "osmium", "platinum", "silver", "tin", "titanium", "tungsten", "uranium", "zinc",
}
FORMS = {
    "dust": ("dusts", 144, False),
    "tiny_dust": ("tiny_dusts", 16, False),
}
ORE_FORMS = {
    "ore": ("ores", 144, True),
    "raw": ("raw_materials", 144, True),
    "raw_block": ("storage_blocks", 1296, True),
    "clump": ("clumps", 144, False),
    "shard": ("shards", 144, False),
    "crystal": ("crystals", 144, False),
    "dirty_dust": ("dirty_dusts", 144, False),
}

# Mekanism 10.8 tags its own items mekanism:clumps/<metal> and so on, and no longer c:clumps/<metal>.
# Rows for these families take both tags. Its dusts are still in c:dusts.
MEKANISM_FAMILIES = ("clumps", "shards", "crystals", "dirty_dusts")

# Create's crushed ores (issue #1250), by the metal's name in Create's own ids. They share one tag
# for every metal (create:crushed_raw_materials), so each row names its item. Crushing has already
# multiplied the ore, so they start at one ingot in a Standard Core and grow with the core tier from
# there (`processed_ore`), as dirty dust does. Create
# also has crushed_raw_quicksilver, which is left out because no Forgeweave fluid matches it.
CREATE_CRUSHED = {
    "aluminium": "aluminum", "copper": "copper", "gold": "gold", "iron": "iron", "lead": "lead",
    "nickel": "nickel", "osmium": "osmium", "platinum": "platinum", "silver": "silver", "tin": "tin",
    "uranium": "uranium", "zinc": "zinc",
}

def mekanism_tag_rows():
    """Put Mekanism's own tag next to the common one, in rows that already exist too. One row with both
    lists the form once in a recipe viewer, where a second row would list it twice."""
    count = 0
    for path in sorted((DATA / "melting_recipe").glob("*.json")):
        recipe = json.loads(path.read_text())
        value = recipe["input"]
        tags = value["children"] if isinstance(value, dict) else [value]
        common = [tag for tag in tags if isinstance(tag, str)
                  and tag.startswith(tuple(f"#c:{family}/" for family in MEKANISM_FAMILIES))]
        if not common:
            continue
        recipe["input"] = {
            "neoforge:ingredient_type": "neoforge:compound",
            "children": common + [tag.replace("#c:", "#mekanism:") for tag in common],
        }
        path.write_text(json.dumps(recipe, indent=2) + "\n")
        count += 1
    print(f"wrote {count} rows with Mekanism's own tag")

def crushed_rows():
    count = 0
    for name, create_name in CREATE_CRUSHED.items():
        # The dust row already has the fluid, the amount, the fuel tier and the metal's own gate.
        recipe = json.loads((DATA / "melting_recipe" / f"{name}_dust.json").read_text())
        item = f"create:crushed_raw_{create_name}"
        recipe["input"] = item
        recipe["processed_ore"] = True
        recipe["neoforge:conditions"] = [
            {"type": "forgeweave:item_registered", "value": item}, *recipe.get("neoforge:conditions", [])]
        (DATA / "melting_recipe" / f"{name}_crushed.json").write_text(json.dumps(recipe, indent=2) + "\n")
        count += 1
    print(f"wrote {count} Create crushed ore rows")

# Dirty dust scales like a crushed ore: it is the last step of an ore chain before plain dust, so nobody
# gets the bonus by skipping machines, and nothing makes it from an ingot. Clumps, shards, crystals and
# plain dusts give one ingot in every core. MeltingForms.PROCESSED_ORES is the same list for forms
# without a row.
PROCESSED_ORE_FORMS = ("dirty_dust",)

def processed_ore_flags():
    """Flag the rows that already exist too."""
    count = 0
    for form in PROCESSED_ORE_FORMS:
        for path in sorted((DATA / "melting_recipe").glob(f"*_{form}.json")):
            recipe = {}
            for key, value in json.loads(path.read_text()).items():
                recipe[key] = value
                if key == "amount":
                    recipe["processed_ore"] = True
            path.write_text(json.dumps(recipe, indent=2) + "\n")
            count += 1
    print(f"flagged {count} processed ore rows")

def uranium_powder_row():
    """Create Nuclear crushes one raw uranium into nine powders and tags them c:dusts/uranium, where every
    other mod's dust is worth a whole ingot. The item row wins over the tag row."""
    recipe = json.loads((DATA / "melting_recipe/uranium_dust.json").read_text())
    item = "createnuclear:uranium_powder"
    recipe |= {"input": item, "amount": 16}
    recipe["neoforge:conditions"] = [{"type": "forgeweave:item_registered", "value": item}, *recipe["neoforge:conditions"]]
    (DATA / "melting_recipe/uranium_dust_createnuclear.json").write_text(json.dumps(recipe, indent=2) + "\n")


def main():
    count = 0
    existing = {
        (recipe["fluid"], json.dumps(recipe["input"], sort_keys=True))
        for path in (DATA / "melting_recipe").glob("*.json")
        for recipe in [json.loads(path.read_text())]
    }
    for ingot in sorted((DATA / "melting_recipe").glob("*_ingot.json")):
        name = ingot.stem.removesuffix("_ingot")
        material_path = DATA / "material" / f"{name}.json"
        if not material_path.exists() and name != "gold":
            continue
        material = json.loads(material_path.read_text()) if material_path.exists() else {"cast_only": True}
        if not material.get("cast_only"):
            continue
        base = json.loads(ingot.read_text())
        if base["fluid"] != f"forgeweave:molten_{name}":
            continue
        # Issue #1150: the common tag name is the one the ingot row already melts, not the material
        # id. Elementarium tags its chromium dust c:dusts/chromium; c:dusts/elementarium_chromium
        # has no members, so a row keyed on the material id could never match anything.
        common = base["input"] if isinstance(base["input"], str) else ""
        common = common.removeprefix("#c:ingots/") if common.startswith("#c:ingots/") else name
        forms = FORMS | (ORE_FORMS if name in ORE_METALS else {})
        for suffix, (tag, amount, ore) in forms.items():
            target = DATA / "melting_recipe" / f"{name}_{suffix}.json"
            if target.exists():
                continue
            tag_name = f"raw_{common}" if suffix == "raw_block" else common
            recipe = {"input": f"#c:{tag}/{tag_name}", "fluid": base["fluid"], "amount": amount}
            key = (base["fluid"], json.dumps(recipe["input"], sort_keys=True))
            if key in existing:
                continue
            if ore:
                recipe["ore"] = True
            if "temperature" in base:
                recipe["temperature"] = base["temperature"]
            if "neoforge:conditions" in base:
                recipe["temperature"] = melt_temperature(name)
                recipe["neoforge:conditions"] = base["neoforge:conditions"]
            target.write_text(json.dumps(recipe, indent=2) + "\n")
            existing.add(key)
            count += 1
    print(f"wrote {count} missing melting forms")
    mekanism_tag_rows()
    crushed_rows()
    uranium_powder_row()
    processed_ore_flags()


if __name__ == "__main__":
    main()
