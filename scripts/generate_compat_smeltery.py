#!/usr/bin/env python3
"""Generates issue #873's compat-metal smeltery rows (M6 epic #824, JC3 reversal): melting recipes,
casting recipes and the cast_only flip for every Track A / recovery compat metal, plus melting/
casting for the three new PlusTiC-inspiration alloys (alumite, osgloglas, osmiridium). Sibling to
scripts/generate_track_b_recipes.py -- same cobalt casting template, same clone-by-substitution
approach -- extended with per-recipe `neoforge:conditions` (compat metals are gated; Track B never was)
and, for compat metals only, a concrete-item-id fix on the ingot casting row (see CONCRETE_INGOT below).

Casting scope note (disclosed, not silent): a compat metal's tool-part casting rows (every
template but the ingot, nugget and block ones) all cast into Forgeweave's own generic part items, so
they clone unchanged. Only the ingot row casts into the *provider's* own item, and only that
one concrete id is independently verified (it is the same id the material's own `neoforge:item_exists`
condition already names). Nugget and block rows never name an item: common_form_casting_recipes
writes them with a `common_tag` result, which pours whichever tagged nugget or block is installed, and
a condition that keeps the row out when no mod ships one. They are the `*_common.json` files. Elementarium's
six metals are the exception: it ships no tag files, so their rows name its items.
A metal whose mod tags neither has them by id in OWN_FORMS (issue #1485).

Usage: python3 scripts/generate_compat_smeltery.py
"""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from _compat_smeltery_data import (  # noqa: E402
    build_table, common_ingot_tags, extract_provider_items, melt_temperature, COMMON_TAG_CONDITION,
    INGOT_RESULT_OVERRIDES, OWN_TAG_METALS, SMELTERY_METALS)

ROOT = Path(__file__).resolve().parent.parent
MATERIAL_DIR = ROOT / "src/main/resources/data/forgeweave/forgeweave/material"
CASTING_DIR = ROOT / "src/main/resources/data/forgeweave/forgeweave/casting_recipe"
MELTING_DIR = ROOT / "src/main/resources/data/forgeweave/forgeweave/melting_recipe"

# materials whose condition is a `neoforge:or` across more than one provider (JC2): the ingot casting
# row needs one file per provider instead of one file naming an id that might not be the one installed.
#
# #997 (D-M8-18) added silver: Occultism ships its own silver ingot and tags it into `c:ingots/silver`
# exactly as Immersive Engineering does, so the preset is the same material with a widened gate, not
# a second one. JC2's "gate by material name, not by mod" is the whole point -- a pack with Occultism
# and no IE still gets silver.
#
# With two of those providers installed, every one of their rows matches the same pour. The 1.0.0
# release fix makes the winner a rule instead of an accident of file order: the first provider in
# the material's own neoforge:or wins, except Eternal Ores, which always comes last (see
# FALLBACK_LAST_NAMESPACES). The winner's row is `ingot_<id>.json` at the default priority 0; the
# k-th fallback is `ingot_<id>_<mod>.json` at priority -k. MaterialTest pins the rule.
OR_MATERIALS = {
    material_id for material_id, info in build_table().items()
    if len(info["provider_items"]) > 1
}

# The three new alumite/osgloglas/osmiridium alloys: Forgeweave-owned ingot/nugget/block items (added
# to dev.gkissel.forgeweave.trackb.TrackBAlloy.ALL), so their full casting template needs no
# result-id surgery -- only the condition injection every compat recipe gets.
ALLOYS = {
    "alumite": [{"type": "neoforge:item_exists", "item": "immersiveengineering:ingot_aluminum"}],
    "osgloglas": [
        {"type": "neoforge:item_exists", "item": "mekanism:ingot_osmium"},
        {"type": "neoforge:item_exists", "item": "mekanism:ingot_refined_obsidian"},
    ],
    "osmiridium": [
        {"type": "neoforge:item_exists", "item": "mekanism:ingot_osmium"},
        {"type": "neoforge:item_exists", "item": "modern_industrialization:iridium_ingot"},
    ],
    # Issue #946: the three Draconic Evolution fusion metals. Same treatment as the three alloys
    # above -- Forgeweave-owned ingot/nugget/block items, so the full casting template clones
    # unchanged and only the condition is injected -- gated on the DE core each metal's fusion
    # recipe consumes. They deliberately get no alloy_recipe row anywhere: a fusion craft on DE's
    # own multiblock is the only thing that makes the ingot, and melting it back down and recasting
    # it is the only loop the smeltery closes.
    # #965 -- duskweld, the inert-tier weld metal, gated on the Draconic Evolution core its own
    # fusion recipe consumes exactly as the three below it are.
    "duskweld": [{"type": "neoforge:item_exists", "item": "draconicevolution:draconium_core"}],
    "emberweld": [{"type": "neoforge:item_exists", "item": "draconicevolution:wyvern_core"}],
    "starweld": [{"type": "neoforge:item_exists", "item": "draconicevolution:awakened_core"}],
    "voidweld": [{"type": "neoforge:item_exists", "item": "draconicevolution:chaotic_core"}],
    # Issue #993: atomic matter alloy, the same treatment one mod over. It gets no alloy_recipe row
    # either -- a nucleosynthesis run on Mekanism's own Antiprotonic Nucleosynthesizer is the only
    # thing that makes the ingot, and melting it back down and recasting it is the only loop the
    # smeltery closes. Its material JSON deliberately carries no condition (see TrackBAlloy), but
    # these recipes do: a melting or casting row keyed on an absent mod's item is a broken recipe.
    "atomic_matter_alloy": [{"type": "neoforge:item_exists", "item": "mekanism:alloy_atomic"}],
}

VALUE_NUGGET = 16
VALUE_INGOT = 144
VALUE_BLOCK = VALUE_INGOT * 9
# Melting file suffix of a nugget or block that a material names by item id instead of by tag.
ITEM_SUFFIXES = {VALUE_NUGGET: "_nugget", VALUE_BLOCK: "_block"}


def write_json(path: Path, data: dict) -> None:
    path.write_text(json.dumps(data, indent=2) + "\n")


def form_suffix(ingredient: dict | list[dict]) -> str:
    """Melting-recipe filename suffix for a crafting_items ingredient, or "" for a material's one
    and only form (a plain concrete item, or a tag with no ingots/nuggets/storage_blocks/raw_materials
    family segment -- e.g. silicon's bare c:silicon)."""
    if isinstance(ingredient, list):
        return form_suffix(ingredient[0])
    tag = ingredient.get("tag")
    if tag is None:
        return ""
    if "ingots/" in tag:
        return "_ingot"
    if "nuggets/" in tag:
        return "_nugget"
    if "storage_blocks/" in tag:
        return "_block"
    if "raw_materials/" in tag:
        return "_raw"
    return ""


def cast_only_flip() -> None:
    """Deliverable 4 (issue #873 scope addition): every compat metal material flips to
    `cast_only: true`, mirroring material/cinderstone.json -- crafting_items stays for repair/reference,
    the Part Builder path is what the flag itself removes (PartBuilderRecipes reads it directly)."""
    count = 0
    for material_id in SMELTERY_METALS:
        path = MATERIAL_DIR / f"{material_id}.json"
        data = json.loads(path.read_text())
        if data.get("cast_only"):
            continue
        # Insert right after crafting_items/repair_item, before enchantability -- matches
        # cinderstone.json's own key order.
        ordered = {}
        for key, value in data.items():
            ordered[key] = value
            if key == "repair_item":
                ordered["cast_only"] = True
        if "cast_only" not in ordered:
            ordered["cast_only"] = True
        write_json(path, ordered)
        count += 1
    print(f"flipped cast_only on {count} compat metal materials")


def melting_recipes() -> None:
    table = build_table()
    count = 0
    for material_id in SMELTERY_METALS:
        info = table[material_id]
        fluid = f"forgeweave:molten_{material_id}"
        # Issue #954: pinned once per material so every form needs the same fuel, rather than each
        # form deriving its own temperature from its own amount (MeltingRecipe#calcTemperature).
        temperature = melt_temperature(material_id)
        for entry in info["crafting_items"]:
            suffix = form_suffix(entry["ingredient"])
            if "item" in entry["ingredient"]:
                suffix = ITEM_SUFFIXES.get(entry["value"], suffix)
            if len(info["crafting_items"]) == 1 and entry["ingredient"].get("tag", "").startswith("forgeweave:"):
                # The mods have only the ingot. An _ingot file would get dust rows for tags that nothing fills.
                suffix = ""
            name = f"{material_id}{suffix}.json"
            if isinstance(entry["ingredient"], dict) and entry["ingredient"].get("tag") == "c:ingots/hop_graphite":
                name = f"{material_id}{suffix}_immersiveengineering.json"
            # A concrete item input only decodes when that item exists, so it gates on that item
            # alone; the material's wider neoforge:or would load the row with the item missing
            # (quartz_enriched_iron's RefinedStorage item under Eternal Ores alone).
            item = entry["ingredient"].get("item") if isinstance(entry["ingredient"], dict) else None
            condition = [{"type": "neoforge:item_exists", "item": item}] if item else info["condition"]
            if material_id in OWN_TAG_METALS and suffix in ("_nugget", "_block"):
                # Each mod leaves out some of these forms, and an empty tag shows as an "Empty Tag" item.
                condition = [*condition, {"type": COMMON_TAG_CONDITION, "tags": [entry["ingredient"]["tag"]]}]
            write_json(MELTING_DIR / name, {
                "input": entry["ingredient"],
                "fluid": fluid,
                "amount": entry["value"],
                **({"ore": True} if suffix == "_raw" else {}),
                "temperature": temperature,
                "neoforge:conditions": condition,
            })
            count += 1
    print(f"wrote {count} compat metal melting recipes")


ALLOY_FORM_TAGS = {"ingot": "ingots", "nugget": "nuggets", "block": "storage_blocks"}


def alloy_melting_recipes() -> None:
    count = 0
    for alloy_id, condition in ALLOYS.items():
        fluid = f"forgeweave:molten_{alloy_id}"
        temperature = melt_temperature(alloy_id)  # Issue #954, same one-per-material pin as above.
        for form, value in (("ingot", VALUE_INGOT), ("nugget", VALUE_NUGGET), ("block", VALUE_BLOCK)):
            write_json(MELTING_DIR / f"{alloy_id}_{form}.json", {
                "input": {"tag": f"c:{ALLOY_FORM_TAGS[form]}/{alloy_id}"},
                "fluid": fluid,
                "amount": value,
                "temperature": temperature,
                "neoforge:conditions": condition,
            })
            count += 1
    print(f"wrote {count} alloy melting recipes")


def casting_recipes() -> None:
    table = build_table()
    templates = sorted(CASTING_DIR.glob("*_cobalt.json"))

    total = 0
    for material_id in SMELTERY_METALS:
        info = table[material_id]
        condition = info["condition"]
        provider_items = info["provider_items"]
        for template in templates:
            out_name = template.name.replace("cobalt", material_id)
            if template.name.startswith(("nugget_cobalt", "block_cobalt", "clay_nugget_cobalt")):
                # Casting scope note above: nugget/block casting cut for compat metals.
                continue
            data = json.loads(template.read_text().replace("cobalt", material_id))
            if template.name.startswith(("ingot_cobalt", "clay_ingot_cobalt")):
                if material_id in OR_MATERIALS:
                    # One row per provider, all matching the same pour. The preferred provider (first
                    # in extract_provider_items' order) keeps the bare name at the default priority;
                    # each fallback gets a lower one, so CastingRecipe#find pours the preferred ingot
                    # whenever it exists and the next one down only when it does not.
                    for rank, provider_item in enumerate(provider_items):
                        provider_mod = provider_item.split(":")[0]
                        variant_name = out_name.replace(f"_{material_id}.json", f"_{material_id}_{provider_mod}.json")
                        variant = dict(data)
                        variant["result"] = {"id": provider_item}
                        variant["neoforge:conditions"] = [{"type": "neoforge:item_exists", "item": provider_item}]
                        if provider_item == INGOT_RESULT_OVERRIDES.get(material_id):
                            # Elementarium's ingot also waits for its toggle, the gate's first branch.
                            variant["neoforge:conditions"] = [
                                *elementarium_gates(condition)[0], *variant["neoforge:conditions"]]
                        if rank == 0:
                            (CASTING_DIR / variant_name).unlink(missing_ok=True)  # Its pre-priority name.
                            variant_name = out_name
                        else:
                            variant["priority"] = -rank
                        write_json(CASTING_DIR / variant_name, variant)
                        total += 1
                    continue
                if material_id in INGOT_RESULT_OVERRIDES:
                    ingot = INGOT_RESULT_OVERRIDES[material_id]
                    data["result"] = {"id": ingot}
                    data["neoforge:conditions"] = condition + [{"type": "neoforge:item_exists", "item": ingot}]
                else:
                    data["result"] = {"id": provider_items[0]}
                    # A gate that also opens on the common tag does not promise this mod's ingot (issue #1735).
                    data["neoforge:conditions"] = [{"type": "neoforge:item_exists", "item": provider_items[0]}] \
                        if common_ingot_tags(condition) else condition
            else:
                data["neoforge:conditions"] = condition
            write_json(CASTING_DIR / out_name, data)
            total += 1
        print(f"cloned casting recipes for {material_id}")
    print(f"wrote {total} compat metal casting recipes")


def common_ingot_casting_recipes() -> None:
    """Issue #1250: the ingot row for a shared metal when only a mod we do not list supplies it. Its
    result names the common tag, which CastingRecipe resolves to a real item as the row loads. It is
    off while a listed provider is installed, so it never adds a second JEI row for the same pour."""
    total = 0
    for path in sorted(MATERIAL_DIR.glob("*.json")):
        gate = json.loads(path.read_text()).get("neoforge:conditions", [])
        tags = common_ingot_tags(gate)
        if not tags:
            continue
        providers = extract_provider_items(gate)
        for prefix in ("ingot", "clay_ingot"):
            row = json.loads((CASTING_DIR / f"{prefix}_{path.stem}.json").read_text())
            row["result"] = {"common_tag": tags}
            row["priority"] = -len(providers)
            row["neoforge:conditions"] = [
                {"type": COMMON_TAG_CONDITION, "tags": tags},
                *({"type": "neoforge:not", "value": {"type": "neoforge:item_exists", "item": item}}
                  for item in providers),
            ]
            write_json(CASTING_DIR / f"{prefix}_{path.stem}_common.json", row)
            total += 1
    print(f"wrote {total} common-tag ingot casting recipes")


# Item-keyed ingot rows whose metal does have a c:ingots/<id> tag, read from the mods' own jars.
TAGGED_ITEM_METALS = {
    "inferium", "prudentium", "tertium", "imperium", "supremium", "awakened_supremium", "insanium",
    "prosperity", "soulium", "quartz_enriched_iron", "hellforged", "vibranium_allthemodium_alloy",
    "unobtainium_allthemodium_alloy", "unobtainium_vibranium_alloy",
}
# The station's own templates, and the tag family and amount each one pours.
COMMON_FORMS = {
    "nugget": ("nuggets", VALUE_NUGGET), "clay_nugget": ("nuggets", VALUE_NUGGET),
    "block": ("storage_blocks", VALUE_BLOCK),
}
# A ludicrite block is eight ingots around an end crystal, so pouring one would skip the crystal.
NO_COMMON_BLOCK = {"ludicrite"}


def elementarium_gates(gate: list[dict]) -> tuple[list[dict], list[dict]]:
    """Splits the `or` gate of a metal another mod shares with Elementarium (palladium, issue #1485) into
    Elementarium's own conditions and the other mods' ingots. Any other gate comes back whole."""
    values = gate[0].get("values", []) if len(gate) == 1 else []
    if values and values[0]["type"] == "neoforge:and":
        return values[0]["values"], values[1:]
    return gate, []


def own_tag_form_rows(metal: str, melting: dict) -> int:
    """Nuggets and blocks for a metal behind Forgeweave's own tags (issue #1482), for the forms its material lists."""
    listed = {entry["ingredient"].get("tag") for entry in build_table()[metal]["crafting_items"]}
    gate = melting["neoforge:conditions"]
    count = 0
    for form, (family, amount) in COMMON_FORMS.items():
        tag = f"forgeweave:{family}/{metal}"
        if tag not in listed:
            continue
        data = json.loads((CASTING_DIR / f"{form}_cobalt.json").read_text())
        data["fluid"] = melting["fluid"]
        data["amount"] = amount
        data["result"] = {"common_tag": [tag], "prefer": [item.split(":")[0] for item in extract_provider_items(gate)]}
        data["neoforge:conditions"] = [*gate, {"type": COMMON_TAG_CONDITION, "tags": [tag]}]
        write_json(CASTING_DIR / f"{form}_{metal}_common.json", data)
        count += 1
    return count


def common_form_casting_recipes() -> None:
    """Nuggets and storage blocks for every metal whose own mod, or any other, tags one. The result is
    resolved from the tag as the row loads, so no provider's item id has to be known here."""
    total = 0
    for ingot_cast in sorted(CASTING_DIR.glob("ingot_*.json")):
        metal = ingot_cast.stem.removeprefix("ingot_")
        melting = next((path for path in (MELTING_DIR / f"{metal}_ingot.json", MELTING_DIR / f"{metal}.json")
                        if path.exists()), None)
        if melting is None:  # A second provider's row, ingot_tin_eternalores.
            continue
        row = json.loads(melting.read_text())
        if metal in OWN_TAG_METALS:
            total += own_tag_form_rows(metal, row)
            continue
        values = row["input"] if isinstance(row["input"], list) else [row["input"]]
        names = [value["tag"].removeprefix("c:ingots/") for value in values
                 if value.get("tag", "").startswith("c:ingots/")]
        if not names:
            if metal not in TAGGED_ITEM_METALS:
                continue
            names = [metal]
        gate = row.get("neoforge:conditions", [])
        prefer = list(dict.fromkeys(item.split(":")[0] for item in extract_provider_items(gate)))
        for form, (family, amount) in COMMON_FORMS.items():
            if metal in INGOT_RESULT_OVERRIDES:
                # Elementarium writes its tags while the game runs, and the tag condition reads the tag
                # files a mod ships, so it never saw them. Its own ids are known, like the ingot's.
                item = INGOT_RESULT_OVERRIDES[metal].removesuffix("ingot") + form.removeprefix("clay_")
                data = json.loads((CASTING_DIR / f"{form}_cobalt.json").read_text())
                data["fluid"] = row["fluid"]
                data["amount"] = amount
                data["result"] = {"id": item}
                own, others = elementarium_gates(gate)
                data["neoforge:conditions"] = [*own, {"type": "neoforge:item_exists", "item": item}]
                write_json(CASTING_DIR / f"{form}_{metal}.json", data)
                total += 1
                for rank, other in enumerate(others, 1):  # Below Elementarium's, like the ingot rows.
                    item = other["item"].removesuffix("ingot") + form.removeprefix("clay_")
                    write_json(CASTING_DIR / f"{form}_{metal}_{item.split(':')[0]}.json", {
                        **data, "result": {"id": item}, "priority": -rank,
                        "neoforge:conditions": [{"type": "neoforge:item_exists", "item": item}]})
                    total += 1
                continue
            if (CASTING_DIR / f"{form}_{metal}.json").exists() or (form == "block" and metal in NO_COMMON_BLOCK):
                continue
            tags = [f"c:{family}/{name}" for name in names]
            data = json.loads((CASTING_DIR / f"{form}_cobalt.json").read_text())
            data["fluid"] = row["fluid"]
            data["amount"] = amount
            data["result"] = {"common_tag": tags, **({"prefer": prefer} if prefer else {})}
            data["neoforge:conditions"] = [*gate, {"type": COMMON_TAG_CONDITION, "tags": tags}]
            # #1131 wrote Mekanism's rows by hand. Stay off while one of those applies.
            own = CASTING_DIR / f"{form}_{metal}_mekanism.json"
            if own.exists():
                item = json.loads(own.read_text())["result"]["id"]
                data["neoforge:conditions"].append(
                    {"type": "neoforge:not", "value": {"type": "neoforge:item_exists", "item": item}})
                data["priority"] = -1
            write_json(CASTING_DIR / f"{form}_{metal}_common.json", data)
            total += 1
    print(f"wrote {total} nugget and block casting recipes for other mods' metals")


# Metals whose mod gives its nugget and block no common tag, so the cast pours the item by id. Read
# from the mods' own jars (issue #1485). Witherite has no nugget.
OWN_FORMS = {
    "ancient_metal": {"nugget": "cataclysm:ancient_metal_nugget", "block": "cataclysm:ancient_metal_block"},
    "black_steel": {"nugget": "cataclysm:black_steel_nugget", "block": "cataclysm:black_steel_block"},
    "witherite": {"block": "cataclysm:witherite_block"},
    "dark_metal": {"nugget": "born_in_chaos_v1:dark_metal_nugget", "block": "born_in_chaos_v1:dark_metal_block"},
}


def own_form_casting_recipes() -> None:
    total = 0
    for metal, forms in OWN_FORMS.items():
        for form in COMMON_FORMS:
            item = forms.get(form.removeprefix("clay_"))
            if item is None:
                continue
            data = json.loads((CASTING_DIR / f"{form}_cobalt.json").read_text())
            data["fluid"] = f"forgeweave:molten_{metal}"
            data["result"] = {"id": item}
            data["neoforge:conditions"] = [{"type": "neoforge:item_exists", "item": item}]
            write_json(CASTING_DIR / f"{form}_{metal}.json", data)
            total += 1
    print(f"wrote {total} nugget and block casting recipes by item id")


def alloy_casting_recipes() -> None:
    templates = sorted(CASTING_DIR.glob("*_cobalt.json"))
    total = 0
    for alloy_id, condition in ALLOYS.items():
        for template in templates:
            out_name = template.name.replace("cobalt", alloy_id)
            data = json.loads(template.read_text().replace("cobalt", alloy_id))
            data["neoforge:conditions"] = condition
            write_json(CASTING_DIR / out_name, data)
            total += 1
        print(f"cloned {len(templates)} casting recipes for {alloy_id}")
    print(f"wrote {total} alloy casting recipes")


def main() -> None:
    cast_only_flip()
    melting_recipes()
    alloy_melting_recipes()
    casting_recipes()
    common_ingot_casting_recipes()
    alloy_casting_recipes()
    own_form_casting_recipes()
    common_form_casting_recipes()


if __name__ == "__main__":
    main()
