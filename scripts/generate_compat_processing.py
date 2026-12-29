#!/usr/bin/env python3
"""Generates issue #995's (M8-11, docs/SCOPE.md D-M8-12/D-M8-13/D-M8-16) recipe JSON for three
processing mods and one data map for a fourth, from the same material tables
scripts/generate_track_b_recipes.py and scripts/generate_material_forms.py already keep. One script,
four output trees, sibling to those two and to scripts/generate_compat_smeltery.py.

Every row carries a `neoforge:conditions` gate on both the target mod (`neoforge:mod_loaded`, so a
pack without it simply drops the row rather than failing to load a recipe type nobody registered) and
this issue's own compat toggle (`forgeweave:compat_toggle`, dev.gkissel.forgeweave.config
.ForgeweaveConfigCondition) -- see that class's javadoc for why a custom condition is the smallest
thing that reaches an off path for a recipe type Forgeweave does not own the lookup code for.

The four basic alloys (manyullyn, rose_gold, embercast, osmiridium) are BASIC_ALLOYS below, not the
issue's own guess (manyullyn, alumite, rose gold, pig iron). The issue asks to confirm its guess
"against the shipped alloying recipes rather than trusting this list" -- see
BasicAlloyClassifierTest, which re-derives the same four independently from
data/forgeweave/forgeweave/alloy_recipe/*.json and is what actually enforces this list, not this
script. alumite and pig_iron both take three inputs (alumite: aluminium + iron + obsidian; pig_iron:
iron + blood + clay), not "ingot plus ingot" -- obsidian and blood/clay are catalyst/fuel fluids with
no ingot form of their own (ForgeweaveFluids' own class javadoc calls both out by name). embercast
(duskspar + ardite) and osmiridium (osmium + iridium) are the two the issue's guess missed: both take
exactly two inputs, and neither input is itself the result of another alloy_recipe (the "ingot", not
"alloy", half of the rule) -- see BasicAlloyClassifierTest's own javadoc for the full rule.

Usage: python3 scripts/generate_compat_processing.py
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RECIPE_DIR = ROOT / "src/main/resources/data/forgeweave/recipe"
POWAH_DATA_MAP = ROOT / "src/main/resources/datapacks/powah/data/powah/data_maps/fluid/heat_source.json"

# Issue #995's own confirmed set -- see this module's docstring and BasicAlloyClassifierTest.
# (output_id, input1_material, input2_material)
BASIC_ALLOYS = [
    ("manyullyn", "cobalt", "ardite"),
    ("rose_gold", "copper", "gold"),
    ("embercast", "duskspar", "ardite"),
    ("osmiridium", "osmium", "iridium"),
]

# dev.gkissel.forgeweave.trackb.TrackBOre.ALL, all 11 -- every one has an ore block regardless of
# TrackBOre#dropsCrystal (fulmenite's block still exists and is still silk-touchable; dropsCrystal only
# changes what falls out when it is NOT silk touched, per MaterialForms' own javadoc).
TRACK_B_ORES = [
    "fulmenite", "duskspar", "voltcinder", "murkiron", "hardcinder",
    "nightshale", "warspar", "hollowstone", "resonite", "starfall_stone", "voidglass",
]

# The 45 materials D-M8-6 gives a plate form (dev.gkissel.forgeweave.material.MaterialForms.ALL minus
# fulmenite and brimspar, the two dust-only gem-type entries -- see MaterialForm#PLATE_FAMILY's own
# javadoc, "output-only, made for other mods' presses").
TRACK_B_ORES_WITH_PLATE = [o for o in TRACK_B_ORES if o != "fulmenite"]
TRACK_B_ALLOYS = [
    "ironbrand", "quakestone", "shardline", "embercast", "riftalloy", "tideiron",
    "cinderforge", "dreadalloy", "sunsteel", "hollowsteel", "truesteel", "stormalloy",
    "glowveil", "daybrass", "faultsteel", "skipalloy", "mendalloy", "mendstone",
    "alumite", "osgloglas", "osmiridium",
    "duskweld", "emberweld", "starweld", "voidweld",
]
OWN_ITEM_METALS = [
    "cobalt", "ardite", "manyullyn", "rose_gold", "steel", "knightslime",
    "pig_iron", "amethyst_bronze", "queens_slime", "hepatizon",
]
PLATE_MATERIALS = TRACK_B_ORES_WITH_PLATE + TRACK_B_ALLOYS + OWN_ITEM_METALS

# The dust routes (issue #1728, docs/SCOPE.md D-M8-30). Every dust Forgeweave registers has to come out
# of all five machines, so these lists cover the whole of MaterialForms.ALL. DustRecipeTest walks that
# roster and fails when one is missing.
ORES = TRACK_B_ORES + ["cobalt", "ardite", "brimspar"]
RAW_METALS = TRACK_B_ORES_WITH_PLATE + ["cobalt", "ardite"]
CRYSTALS = ["fulmenite", "brimspar"]
# The ores that are metal, which Mekanism takes through all its ore steps (D-M8-31). Brimspar is a fuel
# crystal with no ingot, so it stops at the dust, as diamond and emerald do in Mekanism's own recipes.
CHAIN_ORES = [ore for ore in ORES if ore != "brimspar"]
INGOTS = PLATE_MATERIALS + ["fulmenite", "atomic_matter_alloy"]

# What Immersive Engineering and Mekanism already grind into dust by themselves. A row of ours for the
# same input would be a second recipe for the machine to choose from.
IE_OWN_ORES = {"cobalt", "ardite"}
IE_OWN_INGOTS = {"cobalt", "ardite", "manyullyn", "rose_gold", "steel"}
MEKANISM_OWN_INGOTS = {"steel"}

# Issue #1336: the two groups dev.gkissel.forgeweave.material.MaterialFamily can switch off, cut down
# to the materials that have rows here. The Track B names below are compat metals with their own mod
# gate, so no group covers them. GeneratedProcessingRecipeTest checks every row against the enum.
COMPAT_ALLOYS = {"alumite", "osgloglas", "osmiridium", "duskweld", "emberweld", "starweld", "voidweld"}
MATERIAL_TOGGLES = {
    **{material: "trackBMaterials" for material in TRACK_B_ORES + TRACK_B_ALLOYS + ["atomic_matter_alloy"] if material not in COMPAT_ALLOYS},
    **{material: "modernMaterials" for material in ("rose_gold", "amethyst_bronze", "queens_slime", "hepatizon")},
}

# docs/SCOPE.md D-M8-11's fuel ladder rungs that are Forgeweave's own fluids (D-M8-13: "Forgeweave's
# molten fluids", not vanilla lava, which Powah already carries its own entry for). Temperatures are
# ForgeweaveFluids' own registered numbers (dev.gkissel.forgeweave.fluid.ForgeweaveFluids); pinned
# against them by PowahHeatSourceTest rather than retyped from a second table.
POWAH_HEAT_SOURCES = [
    ("forgeweave:blazing_blood", 1500),
    ("forgeweave:molten_magma", 1700),
    ("forgeweave:molten_brimspar", 1900),
    ("forgeweave:molten_pyrealloy", 2100),
]


def write_json(path: Path, data: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n")


def conditions(mod_id: str, toggle: str, material_id: str | None = None, form_item: str | None = None) -> list:
    """`material_id` is the metal a row makes: its group's toggle joins the gate (issue #1336).
    `form_item` is the material form a row makes. A pack can switch it off (issue #1370)."""
    rows = [
        {"type": "neoforge:mod_loaded", "modid": mod_id},
        {"type": "forgeweave:compat_toggle", "toggle": toggle},
    ]
    if material_id in MATERIAL_TOGGLES:
        rows.append({"type": "forgeweave:compat_toggle", "toggle": MATERIAL_TOGGLES[material_id]})
    if form_item is not None:
        rows.append({"type": "neoforge:registered", "value": f"forgeweave:{form_item}"})
    return rows


def ingot_tag(material_id: str) -> dict:
    return {"tag": f"c:ingots/{material_id}"}


def dust_sources(own_ores: set = frozenset(), own_ingots: set = frozenset()) -> list:
    """(material, file suffix, input kind, input tag) for everything a grinder turns into a dust.

    The rates sit with each machine below, and they all keep to the same limits: 2 dusts for an ore block,
    less for a raw ore than a Standard Core gives (1.5), and never more than 1 for a crystal or an ingot.
    A dust melts into the ingot it came from, so anything above 1 there would make metal out of nothing.
    """
    return ([(ore, "", "ore", f"c:ores/{ore}") for ore in ORES if ore not in own_ores]
            + [(metal, "_from_raw", "raw", f"c:raw_materials/{metal}") for metal in RAW_METALS if metal not in own_ores]
            + [(metal, "_from_raw_block", "raw_block", f"c:storage_blocks/raw_{metal}")
               for metal in RAW_METALS if metal not in own_ores]
            + [(gem, "_from_crystal", "crystal", f"c:gems/{gem}") for gem in CRYSTALS]
            + [(metal, "_from_ingot", "ingot", f"c:ingots/{metal}") for metal in INGOTS if metal not in own_ingots])

def create_mixing_recipes() -> int:
    count = 0
    for alloy_id, input1, input2 in BASIC_ALLOYS:
        write_json(RECIPE_DIR / "create/mixing" / f"{alloy_id}.json", {
            "neoforge:conditions": conditions("create", "createRecipes", alloy_id),
            "type": "create:mixing",
            "heat_requirement": "heated",
            "ingredients": [ingot_tag(input1), ingot_tag(input2)],
            "results": [{"id": f"forgeweave:{alloy_id}_ingot"}],
        })
        count += 1
    return count


def create_crushing_recipes() -> int:
    """A raw ore gives one dust, the way Create's own wheels give one crushed ore."""
    amounts = {"ore": 2, "raw": 1, "raw_block": 9, "crystal": 1, "ingot": 1}
    count = 0
    for material, suffix, kind, tag in dust_sources():
        write_json(RECIPE_DIR / "create/crushing" / f"{material}{suffix}.json", {
            "neoforge:conditions": conditions("create", "createRecipes", material, f"{material}_dust"),
            "type": "create:crushing",
            "ingredients": [{"tag": tag}],
            "processing_time": 200,
            "results": [{"id": f"forgeweave:{material}_dust", "count": amounts[kind]}],
        })
        count += 1
    return count


def create_pressing_recipes() -> int:
    count = 0
    for material_id in PLATE_MATERIALS:
        write_json(RECIPE_DIR / "create/pressing" / f"{material_id}.json", {
            "neoforge:conditions": conditions("create", "createRecipes", material_id, f"{material_id}_plate"),
            "type": "create:pressing",
            "ingredients": [ingot_tag(material_id)],
            "results": [{"id": f"forgeweave:{material_id}_plate"}],
        })
        count += 1
    return count


def ie_arc_furnace_recipes() -> int:
    count = 0
    for alloy_id, input1, input2 in BASIC_ALLOYS:
        write_json(RECIPE_DIR / "immersive_engineering/arc_furnace" / f"{alloy_id}.json", {
            "neoforge:conditions": conditions("immersiveengineering", "immersiveEngineeringRecipes", alloy_id),
            "type": "immersiveengineering:arc_furnace",
            "input": ingot_tag(input1),
            "additives": [ingot_tag(input2)],
            "results": [{"id": f"forgeweave:{alloy_id}_ingot"}],
            "energy": 51200,
            "time": 200,
        })
        count += 1
    return count


def ie_crusher_recipes() -> int:
    """The rates of IE's own crusher rows for iron: a raw ore has a one in three chance of a second dust."""
    amounts = {"ore": 2, "raw": 1, "raw_block": 12, "crystal": 1, "ingot": 1}
    count = 0
    for material, suffix, kind, tag in dust_sources(IE_OWN_ORES, IE_OWN_INGOTS):
        dust = f"forgeweave:{material}_dust"
        recipe = {
            "neoforge:conditions": conditions("immersiveengineering", "immersiveEngineeringRecipes", material, f"{material}_dust"),
            "type": "immersiveengineering:crusher",
            "input": {"tag": tag},
            "result": {"id": dust, "count": amounts[kind]},
            "energy": 27000 if kind == "raw_block" else 3000,
        }
        if kind == "raw":
            recipe["secondaries"] = [{"chance": 0.33333334, "output": {"id": dust}}]
        write_json(RECIPE_DIR / "immersive_engineering/crusher" / f"{material}{suffix}.json", recipe)
        count += 1
    return count


def ie_metal_press_recipes() -> int:
    count = 0
    for material_id in PLATE_MATERIALS:
        write_json(RECIPE_DIR / "immersive_engineering/metal_press" / f"{material_id}.json", {
            "neoforge:conditions": conditions("immersiveengineering", "immersiveEngineeringRecipes", material_id, f"{material_id}_plate"),
            "type": "immersiveengineering:metal_press",
            "input": ingot_tag(material_id),
            "mold": "immersiveengineering:mold_plate",
            "result": {"id": f"forgeweave:{material_id}_plate"},
            "energy": 2400,
        })
        count += 1
    return count


# EnderIO has a 26.1.2 build, so its rows use 26.1's ingredient JSON (a bare "#tag" string). Create,
# Immersive Engineering and Mekanism have none yet, so theirs keep the 1.21.1 shape until they do.
def enderio_alloy_smelting_recipes() -> int:
    count = 0
    for alloy_id, input1, input2 in BASIC_ALLOYS:
        write_json(RECIPE_DIR / "enderio/alloy_smelting" / f"{alloy_id}.json", {
            "neoforge:conditions": conditions("enderio", "enderIoRecipes", alloy_id),
            "type": "enderio:alloy_smelting",
            "inputs": [
                {"count": 1, "ingredient": f"#c:ingots/{input1}"},
                {"count": 1, "ingredient": f"#c:ingots/{input2}"},
            ],
            "output": {"count": 1, "id": f"forgeweave:{alloy_id}_ingot"},
            "energy": 6400,
            "experience": 0.5,
        })
        count += 1
    return count


def enderio_sag_milling_recipes() -> int:
    """Every row says "bonus": "none". A grinding ball multiplies any other row, and an ingot that gave
    more than one dust would never run out. No raw block rows, because Ender IO has none for any metal."""
    count = 0
    for material, suffix, kind, tag in dust_sources():
        if kind == "raw_block":
            continue
        write_json(RECIPE_DIR / "enderio/sag_milling" / f"{material}{suffix}.json", {
            "neoforge:conditions": conditions("enderio", "enderIoRecipes", material, f"{material}_dust"),
            "type": "enderio:sag_milling",
            "input": f"#{tag}",
            "outputs": [{"item": {"id": f"forgeweave:{material}_dust", "count": 2 if kind == "ore" else 1}}],
            "energy": 2400,
            "bonus": "none",
        })
        count += 1
    return count


# Issue #994 (M8-10, D-M8-15): Mekanism's own ore chains, for the eleven Track B ores
# at first and for cobalt and ardite since issue #1728. The chemicals
# are Mekanism's own, read off its shipped rows (data/mekanism/recipe/processing/lead/*) rather than
# retyped from the wiki, and so are the multipliers: 2x enriching, 3x purifying, 4x injecting, then
# the shard -> clump -> dirty dust -> dust walk back down at 1:1.
#
# No 5x chain. That one starts at the Chemical Dissolution Chamber, which turns the ore into a
# *slurry* and washes and crystallizes it -- a chemical form of a Forgeweave metal, which D-M8-6
# names as a non-goal ("no liquid or gas forms of Forgeweave materials"). So the chains stop at the
# four the issue names, and no crystal form is registered. See MaterialForm.ORE_CHAIN.
def mekanism_dust_recipes() -> int:
    """Everything but the ore blocks of CHAIN_ORES, whose rows are the 2x head of mekanism_ore_chain_recipes. The
    rates are Mekanism's own for lead, and like its own rows an ore is enriched and an ingot is crushed."""
    steps = {
        "ore": ("dust_from_ore", 1, 2),
        "raw": ("dust_from_raw", 3, 4),
        "raw_block": ("dust_from_raw_block", 1, 12),
        "crystal": ("dust_from_crystal", 1, 1),
        "ingot": ("dust_from_ingot", 1, 1),
    }
    count = 0
    for material, _suffix, kind, tag in dust_sources(own_ingots=MEKANISM_OWN_INGOTS):
        if kind == "ore" and material in CHAIN_ORES:
            continue
        name, taken, given = steps[kind]
        machine = crushing if kind in ("crystal", "ingot") else enriching
        write_json(RECIPE_DIR / "mekanism" / material / f"{name}.json", {
            "neoforge:conditions": conditions("mekanism", "mekanismModules", material, f"{material}_dust"),
            **machine(tagged(tag, taken), form_output(material, "dust", given)),
        })
        count += 1
    return count

MEKANISM_OXYGEN = "mekanism:oxygen"
MEKANISM_HYDROGEN_CHLORIDE = "mekanism:hydrogen_chloride"


def mekanism_ore_chain_recipes() -> int:
    """Per ore the three chain heads, the three steps back down to a dust, and the 3x and 4x heads for the
    raw ore and its block at the rates Mekanism gives lead."""
    count = 0
    for ore_id in CHAIN_ORES:
        for name, recipe in mekanism_chain_rows(ore_id) + mekanism_raw_rows(ore_id):
            gate = conditions("mekanism", "mekanismModules", ore_id,
                              recipe["output"]["id"].removeprefix("forgeweave:"))
            source = (recipe.get("input") or recipe["item_input"])["ingredient"].removeprefix("#")
            if source.startswith(("c:shards/", "c:clumps/", "c:dirty_dusts/")):
                gate.append({"type": "neoforge:not", "value": {"type": "neoforge:tag_empty", "tag": source}})
            recipe["neoforge:conditions"] = gate
            write_json(RECIPE_DIR / "mekanism" / ore_id / f"{name}.json", recipe)
            count += 1
    return count


def mekanism_chain_rows(ore_id: str) -> list:
    ore = tagged(f"c:ores/{ore_id}")
    return [
        ("dust_from_ore", enriching(ore, form_output(ore_id, "dust", 2))),
        ("clump_from_ore", purifying(ore, MEKANISM_OXYGEN, form_output(ore_id, "clump", 3))),
        ("shard_from_ore", injecting(ore, MEKANISM_HYDROGEN_CHLORIDE, form_output(ore_id, "shard", 4))),
        ("clump_from_shard", purifying(tagged(f"c:shards/{ore_id}"), MEKANISM_OXYGEN,
                                       form_output(ore_id, "clump", 1))),
        ("dirty_dust_from_clump", crushing(tagged(f"c:clumps/{ore_id}"),
                                           form_output(ore_id, "dirty_dust", 1))),
        ("dust_from_dirty_dust", enriching(tagged(f"c:dirty_dusts/{ore_id}"),
                                           form_output(ore_id, "dust", 1))),
    ]


def tagged(tag: str, count: int = 1) -> dict:
    # Mekanism 10.8 takes the amount next to a plain ingredient, which writes a tag as "#c:...".
    return {"count": count, "ingredient": f"#{tag}"}


def mekanism_raw_rows(ore_id: str) -> list:
    """A fulmenite crystal is what its ore drops, so it counts as the raw ore. It has no block."""
    if ore_id in CRYSTALS:
        raw, suffix = f"c:gems/{ore_id}", "crystal"
    else:
        raw, suffix = f"c:raw_materials/{ore_id}", "raw"
    rows = [
        (f"clump_from_{suffix}", purifying(tagged(raw), MEKANISM_OXYGEN, form_output(ore_id, "clump", 2))),
        (f"shard_from_{suffix}", injecting(tagged(raw, 3), MEKANISM_HYDROGEN_CHLORIDE,
                                           form_output(ore_id, "shard", 8))),
    ]
    if ore_id in RAW_METALS:
        block = tagged(f"c:storage_blocks/raw_{ore_id}")
        rows += [
            ("clump_from_raw_block", purifying(block, MEKANISM_OXYGEN, form_output(ore_id, "clump", 18), 2)),
            ("shard_from_raw_block", injecting(block, MEKANISM_HYDROGEN_CHLORIDE, form_output(ore_id, "shard", 24), 2)),
        ]
    return rows

def form_output(ore_id: str, form: str, count: int) -> dict:
    return {"count": count, "id": f"forgeweave:{ore_id}_{form}"}


def enriching(item_input: dict, output: dict) -> dict:
    return {"type": "mekanism:enriching", "input": item_input, "output": output}


def crushing(item_input: dict, output: dict) -> dict:
    return {"type": "mekanism:crushing", "input": item_input, "output": output}


def purifying(item_input: dict, chemical: str, output: dict, amount: int = 1) -> dict:
    return chemical_recipe("mekanism:purifying", item_input, chemical, output, amount)


def injecting(item_input: dict, chemical: str, output: dict, amount: int = 1) -> dict:
    return chemical_recipe("mekanism:injecting", item_input, chemical, output, amount)


def chemical_recipe(recipe_type: str, item_input: dict, chemical: str, output: dict, amount: int) -> dict:
    return {
        "type": recipe_type,
        "chemical_input": {"amount": amount, "ingredient": chemical},
        "item_input": item_input,
        "output": output,
        "per_tick_usage": True,
    }


def powah_heat_source_data_map() -> int:
    values = {}
    for fluid_id, temperature in POWAH_HEAT_SOURCES:
        values[fluid_id] = {
            "temperature": temperature,
            "neoforge:conditions": conditions("powah", "powahHeatSources"),
        }
    write_json(POWAH_DATA_MAP, {"values": values})
    return len(values)


def main() -> None:
    total = 0
    total += create_mixing_recipes()
    total += create_crushing_recipes()
    total += create_pressing_recipes()
    total += ie_arc_furnace_recipes()
    total += ie_crusher_recipes()
    total += ie_metal_press_recipes()
    total += enderio_alloy_smelting_recipes()
    total += enderio_sag_milling_recipes()
    total += mekanism_dust_recipes()
    total += mekanism_ore_chain_recipes()
    print(f"wrote {total} recipe files")
    print(f"wrote {powah_heat_source_data_map()} Powah heat_source entries")


if __name__ == "__main__":
    main()
