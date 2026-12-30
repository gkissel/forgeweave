#!/usr/bin/env python3
"""Generates issue #1046's Better Combat and Epic Fight datapack files from one mapping table,
sibling to scripts/generate_compat_processing.py and scripts/generate_compat_smeltery.py.

Both mods are data-only integrations, unlike every `compat` entry D-M8-5 already toggles: neither
reads a static number from these files for attack damage, speed or range. Better Combat multiplies
whatever the stack's live `minecraft:attack_damage`/`attack_speed` attributes already are (a temporary
`ADD_MULTIPLIED_BASE` modifier, applied then removed around the vanilla attack call --
`net.bettercombat.network.ServerNetwork`, version 2.3.1+1.21.1-neoforge). Epic Fight reads
`itemstack.getAttributeModifiers()` directly and layers its own impact/armor-negation stats on top
(`yesman.epicfight.world.capabilities.item.CapabilityItem#getAttributeModifiersAsWeapon`, version
21.15.6-mc1.21.1-neoforge; the warmace row re-checked against the pinned 21.17.3.1-mc1.21.1-neoforge). Forgeweave already computes attack damage and speed per stack
(`ToolItem#getDefaultAttributeModifiers`), so both mods see the real numbers with no Forgeweave-side
Java seam -- no `compat/<mod>/` package, no config toggle. This mirrors D-M8-5's own carve-out and the
Track A material preset precedent (docs/SCOPE.md: "existence gating already does the job a toggle
would"): these files are existence-gated by construction. Both mods' own loaders silently skip a file
whose target item id is not currently registered, and neither even scans its data folder unless the
mod itself is present (`net.bettercombat.logic.WeaponRegistry#loadAttributes`,
`yesman.epicfight.api.data.reloader.ItemCapabilityReloadListener`) -- so no `neoforge:conditions` gate
is written or needed.

Presets/types are drawn only from ids independently confirmed against each mod's real source (see the
PR body for the full research citations):
  - Better Combat 33 built-in `weapon_attributes` presets (directory listing, commit `616829c5`).
  - Epic Fight's 17 built-in weapon "type" ids (`EpicFightItemCapabilityPresets`, branch `1.21.1`).

Usage: python3 scripts/generate_combat_movesets.py
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BC_DIR = ROOT / "src/main/resources/data/forgeweave/weapon_attributes"
EF_WEAPON_DIR = ROOT / "src/main/resources/data/forgeweave/capabilities/weapons"
EF_ARMOR_DIR = ROOT / "src/main/resources/data/forgeweave/capabilities/armors"
EF_SKIN_DIR = ROOT / "src/main/resources/assets/forgeweave/item_skins"

# The 33 confirmed Better Combat presets (data/bettercombat/weapon_attributes/*.json, commit
# 616829c5509712024b14ebd8f26db6f0ba0e5138) -- for this script's own sanity check, not shipped.
BC_PRESETS = {
    "anchor", "axe", "battlestaff", "bow_two_handed_heavy", "bow_two_handed_light", "claw",
    "claymore", "coral_blade", "crossbow_two_handed_heavy", "crossbow_two_handed_light", "cutlass",
    "dagger", "double_axe", "fist", "glaive", "halberd", "hammer", "heavy_axe", "katana", "lance",
    "mace", "pickaxe", "rapier", "scythe", "sickle", "soul_knife", "spear", "staff", "sword",
    "trident", "twin_blade", "vanilla_mace", "wand",
}

# The 17 confirmed Epic Fight built-in weapon types (EpicFightItemCapabilityPresets, branch 1.21.1).
EF_TYPES = {
    "axe", "sword", "greatsword", "longsword", "uchigatana", "dagger", "trident", "shield",
    "pickaxe", "shovel", "hoe", "bokken", "spear", "tachi", "fist", "bow", "crossbow",
}

# Every Forgeweave weapon and tool (dev.gkissel.forgeweave.menu.ToolAssemblyRecipes#ENTRIES minus
# armor and the two AmmoToolItems -- see this issue's own GeneratedCombatMovesetTest, which re-derives
# this exact set from the registry rather than trusting this list). One row per item:
# (item_id, better_combat_preset, epic_fight_type, one-line reasoning for the PR/SCOPE.md table).
# A preset of None writes no Better Combat file.
#
# shuriken, kunai, francisca and arrow are deliberately absent: they are ToolConstants' own thrown/fired
# ammo, and ShurikenItem carries no melee attack attributes at all (ToolConstants#SHURIKEN's javadoc:
# "inert here because ShurikenItem carries no melee attributes at all") -- there is no swing for either
# mod's weapon system to animate.
WEAPON_MOVESETS = [
    # -- Sword family and the other Tool Station/Forge melee weapons --
    ("broadsword", "claymore", "longsword",
     "a two-handed sword (maintainer decision, 2026-12-20). Claymore is Better Combat's plain two-handed sword; its extra reach and uneven combo damage are cancelled (BC_RANGE_BONUS and BC_ATTACKS below). Epic Fight's longsword type is its ordinary two-handed sword; greatsword would add reach of its own"),
    ("longsword", "sword", "longsword",
     "Better Combat has no distinct longsword preset so it shares the plain sword moveset; Epic Fight ships a longsword type by that exact name"),
    ("rapier", "rapier", "dagger",
     "Better Combat names a rapier preset outright; Epic Fight has none, so its fast, low-damage-cutoff profile (13, lowest of the sword family) fits the low-impact dagger type best"),
    ("dagger", "dagger", "dagger", "exact name and shape match on both mods"),
    ("scimitar", "cutlass", "tachi",
     "a curved single-edge blade: Better Combat's cutlass is a curved-blade preset by design, Epic Fight's tachi is its curved-saber type"),
    ("katana", "katana", "uchigatana",
     "exact match: Better Combat names the preset katana outright, Epic Fight's uchigatana is literally its katana-style type"),
    ("glaive", "glaive", "spear",
     "Better Combat names the preset glaive outright. Epic Fight has no glaive or halberd type; spear is its only two-handed polearm moveset"),
    ("spear", "spear", "spear",
     "exact name and shape match on both mods. Better Combat's spear preset adds 1 block of its own on top of the reach attribute; the spear already carries its reach as that attribute, so its file cancels the preset's (BC_RANGE_BONUS below)"),
    ("trident", "trident", "trident",
     "exact name and shape match on both mods. Better Combat's trident preset has a reach of its own, which the attribute on the stack already gives (BC_RANGE_BONUS below)"),
    ("cleaver", "claymore", "greatsword",
     "a big blade with an extra plate riveted on and a tough handle reads as a heavy two-handed sword on both mods"),
    ("warmace", "vanilla_mace", "axe",
     "WarmaceItem's hurtEnemy/postHurtEnemy delegate straight to vanilla's MaceItem, so Better Combat's vanilla_mace preset (built for that exact vanilla item) is an exact behavioral match. The maintainer decided on 2026-09-18 that the war mace behaves exactly like vanilla's mace under both mods. Epic Fight 21.15.6 shipped no capability for vanilla's mace, but the pinned 21.17.3.1 ships data/minecraft/capabilities/weapons/mace.json as an axe with armor_negation 50 and impact 3.5, so the war mace's file carries the same values (EF_ATTRIBUTES below). It stays the first candidate for a Forgeweave-owned move set"),
    ("halberd", "halberd", "spear",
     "exact name match on Better Combat; Epic Fight has no halberd type, and spear is its only long two-handed polearm. No armor_negation here: the Puncture innate already does that through CombatSeams, and both would stack"),
    ("battlesign", "staff", "axe",
     "a flat implement on a handle whose innate blocks and reflects. Epic Fight's shield type looked like a thematic match, but its own SHIELD moveset carries no addComboAttacks at all (only BLOCK/BLOCK_SHIELD pose modifiers), confirmed from EpicFightMovesets.java -- a main-hand item given that type could not attack. axe's real one-handed swing is the closest held-weapon animation available; the blocking/reflecting behavior stays Forgeweave's own DEFLECT innate through CombatSeams, off Epic Fight entirely. Better Combat has no shield-shaped preset either, so staff (its closest pole-mounted guard implement) stands in there"),
    ("shield", None, "shield",
     "an offhand item with no swing, so it takes no Better Combat preset, the way vanilla's shield ships none: giving it one would make a raised offhand count as a dual-wielded weapon. Epic Fight's shield type is what its own vanilla shield file uses, and holds the guard pose"),
    ("frying_pan", "hammer", "axe",
     "a single blunt head on a handle swings the same short crushing arc as Better Combat's blunt-impact hammer preset. Epic Fight's fist type is bare-knuckle punching (EpicFightMovesets#GLOVE), not a held swing, so it is wrong here for the same reason it is wrong for the warmace; axe's real one-handed swinging combo is the closest built-in animation match for a blunt head on a handle"),
    # -- Axe family --
    ("hatchet", "axe", "axe", "exact match: single axe head, mines the axe tag"),
    ("battleaxe", "double_axe", "axe",
     "two broad_axe_head parts on a tough rod is literally a double-headed axe on Better Combat's own preset by that name; Epic Fight has one axe type for the whole family"),
    ("lumberaxe", "heavy_axe", "axe",
     "a broad axe head plus a large plate on a tough rod is bigger than the hatchet's single head, matching Better Combat's heavy_axe over its plain axe; still Epic Fight's one axe type"),
    ("mattock", "axe", "axe",
     "an axe head leads its part list (axe_head before shovel_head) and mines the axe tag first of its two; no dual-tool preset exists on either mod"),
    # -- Harvest tools whose Epic Fight type follows their own mineable/* tag exactly --
    ("kama", "sickle", "hoe",
     "Better Combat names a sickle preset outright, matching the kama's shape; Epic Fight has no sickle type, so hoe -- the exact tag the kama itself mines -- is the strongest available match"),
    ("scythe", "scythe", "hoe",
     "exact name match on Better Combat; Epic Fight has no scythe type, so hoe -- the exact tag the scythe mines -- is the strongest available match"),
    ("hammer", "hammer", "pickaxe",
     "exact name match on Better Combat; Epic Fight has no hammer type, so pickaxe -- the exact tag the hammer mines -- is the strongest available match"),
    ("vein_hammer", "hammer", "pickaxe",
     "same reasoning as the hammer: no Better Combat preset distinguishes a mining hammer from a war hammer, and it mines the same pickaxe tag"),
    ("excavator", "pickaxe", "shovel",
     "Better Combat ships no shovel preset at all, so pickaxe (its only generic mining-tool moveset) is the closest available; Epic Fight's shovel type matches the excavator's own mined tag exactly"),
    ("pickaxe", "pickaxe", "pickaxe", "exact match on both"),
    ("shovel", "pickaxe", "shovel",
     "Better Combat ships no shovel preset, so its generic pickaxe moveset is the closest stand-in; Epic Fight's shovel type is an exact match"),
    # -- Bows and the crossbow --
    ("shortbow", "bow_two_handed_light", "bow",
     "the fastest-drawing, most mobile of the three launchers (12-tick draw) fits Better Combat's light bow preset; Epic Fight has one bow type for the whole family"),
    ("longbow", "bow_two_handed_heavy", "bow",
     "the slowest-drawing bow (30-tick draw, no speed-up while charging) fits Better Combat's heavy preset; same single Epic Fight bow type"),
    ("crossbow", "crossbow_two_handed_heavy", "crossbow",
     "the slowest draw of all three launchers (45 ticks) fits Better Combat's heavy crossbow preset; Epic Fight's one crossbow type is an exact match"),
]

# Epic Fight stats a weapon file carries on top of its type. The war mace gets the numbers Epic
# Fight 21.17.3.1 gives vanilla's mace (data/minecraft/capabilities/weapons/mace.json), so the two
# fight alike (maintainer decision, 2026-09-18). Forgeweave writes its own file with those values.
EF_ATTRIBUTES = {
    "warmace": {"armor_negation": 50.0, "impact": 3.5},
}

# Better Combat reach a weapon file replaces its preset's with. The glaive, halberd, spear and trident carry their
# reach as a vanilla attribute on the stack, and Better Combat would add the preset's on top of it. The
# broadsword has ordinary sword reach, which the claymore preset would lengthen by a quarter block.
# Zero would mean "inherit" there (WeaponAttributesHelper#override), hence the thousandth.
BC_RANGE_BONUS = {
    "broadsword": 0.001,
    "glaive": 0.001,
    "halberd": 0.001,
    "spear": 0.001,
    "trident": 0.001,
}

# The four light and four heavy armor pieces (Epic Fight only -- Better Combat has no armor schema at
# all, confirmed from its source: `weapon_attributes` is the entirety of its datapack surface).
# Weight and stun_armor are Forgeweave's own numbers (Epic Fight's own README: weight shortens stun
# time, raises skill stamina cost and lowers attack speed the more of it a piece carries). The heavy
# set reuses ToolConstants#HEAVY_ARMOR_FACTOR (1.4, the same multiplier the heavy set's own defense
# already applies) rather than a second, disconnected heaviness number.
EF_LIGHT_ARMOR_WEIGHT = 0.5
EF_LIGHT_ARMOR_STUN = 0.15
HEAVY_ARMOR_FACTOR = 1.4  # ToolConstants.HEAVY_ARMOR_FACTOR

ARMOR_PIECES = ["helmet", "chestplate", "leggings", "boots"]


# The claymore preset's combo deals 0.75x, 1x and 1.25x. The broadsword swings at its own damage every
# time, as it did on the sword preset. Attacks merge by position, so each row keeps the preset's animation.
BC_ATTACKS = {
    "broadsword": [{"damage_multiplier": 1}] * 3,
}


# How Epic Fight draws an item, one file per item in assets/<namespace>/item_skins. In its battle mode it draws
# first person itself unless a held item says otherwise (yesman.epicfight.client.events.engine.RenderEngine,
# 21.18.0; its own file for the filled map does). These four have a first person of their own, in client/throwing.
# In third person Epic Fight's trident renderer levels the shaft while it is aimed.
EF_SKINS = {
    "trident": {"renderer": "minecraft:trident", "force_vanilla_first_person": True},
    "kunai": {"force_vanilla_first_person": True},
    "francisca": {"force_vanilla_first_person": True},
    "shuriken": {"force_vanilla_first_person": True},
}


def write_json(path: Path, data: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n")


def weapon_files() -> int:
    count = 0
    for item_id, bc_preset, ef_type, _reasoning in WEAPON_MOVESETS:
        assert bc_preset is None or bc_preset in BC_PRESETS, f"{item_id}: {bc_preset!r} is not a confirmed Better Combat preset"
        assert ef_type in EF_TYPES, f"{item_id}: {ef_type!r} is not a confirmed Epic Fight weapon type"
        if bc_preset is not None:
            moveset = {"parent": f"bettercombat:{bc_preset}"}
            if item_id in BC_RANGE_BONUS:
                moveset["attributes"] = {"range_bonus": BC_RANGE_BONUS[item_id]}
            if item_id in BC_ATTACKS:
                moveset.setdefault("attributes", {})["attacks"] = BC_ATTACKS[item_id]
            write_json(BC_DIR / f"{item_id}.json", moveset)
            count += 1
        capability = {"type": f"epicfight:{ef_type}"}
        if item_id in EF_ATTRIBUTES:
            capability = {"attributes": {"common": EF_ATTRIBUTES[item_id]}, **capability}
        write_json(EF_WEAPON_DIR / f"{item_id}.json", capability)
        count += 1
    return count


def armor_files() -> int:
    count = 0
    for piece in ARMOR_PIECES:
        write_json(EF_ARMOR_DIR / f"{piece}.json", {
            "attributes": {"weight": EF_LIGHT_ARMOR_WEIGHT, "stun_armor": EF_LIGHT_ARMOR_STUN},
        })
        write_json(EF_ARMOR_DIR / f"heavy_{piece}.json", {
            "attributes": {
                "weight": round(EF_LIGHT_ARMOR_WEIGHT * HEAVY_ARMOR_FACTOR, 2),
                "stun_armor": round(EF_LIGHT_ARMOR_STUN * HEAVY_ARMOR_FACTOR, 2),
            },
        })
        count += 2
    return count


def skin_files() -> int:
    for item_id, skin in EF_SKINS.items():
        write_json(EF_SKIN_DIR / f"{item_id}.json", skin)
    return len(EF_SKINS)


def main() -> None:
    written = weapon_files() + armor_files() + skin_files()
    print(f"wrote {written} files "
          f"({len(WEAPON_MOVESETS)} weapons + {len(ARMOR_PIECES)} armor pieces x 2 sets + {len(EF_SKINS)} skins)")


if __name__ == "__main__":
    main()
