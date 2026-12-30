# Writing a Forgeweave addon

This is the guide for adding content to Forgeweave from outside it: a datapack, a KubeJS script, or another mod's Java. It closes the surface epic [#1008](https://github.com/gkissel/forgeweave/issues/1008).

Every example here comes from the test addon under `src/gametest/java/dev/gkissel/forgeweave/gametest/addon/` and `src/gametest/resources/data/gametest_addon/`, which is compiled by the build and driven by GameTests. `AddonDocsExampleTest` fails the build if an example here stops matching the file it names, so nothing below is invented.

The test addon is not published. It lives in the GameTest-only `gametest` source set, folded into the mod's file list for `runGameTestServer` alone.

## What you can add, and how

| | Datapack | KubeJS | Java |
| --- | --- | --- | --- |
| Materials and their part stats | yes | yes | ship the JSON |
| Traits, over a library behavior | yes | — | ship the JSON |
| Traits, your own behavior type | names it | — | `TraitRegistry.registerBehavior` |
| Traits, one finished trait | — | `ForgeweaveEvents.traits` | `TraitRegistry.register` |
| Modifiers, over a library behavior | yes | yes | ship the JSON |
| Modifiers, your own behavior type | names it | — | `ModifierRegistry.registerBehavior` |
| Modifiers, one finished modifier | — | — | `ModifierRegistry.register` |
| All thirteen recipe registries | yes | yes | ship the JSON |
| Tools and tool parts | **no** | **no** | `ForgeweaveTools` |
| Smeltery wall, floor, tank and I-O blocks | block tag | block tag | block tag |
| Reclaiming an upgrade on a part swap | — | — | `UpgradeHosts.register` |
| Granting tool XP | — | — | `ToolLeveling.addXp` |
| Running the smeltery and the stations without a player | — | — | `ForgeweaveSmithing` |
| Guide book sections and pages | **no** | **no** | **no** |
| Part kinds, armor piece kinds | **no** | **no** | **no** |

Everything in the Java column lives under `dev.gkissel.forgeweave.api`. That package imports nothing but Minecraft, NeoForge and itself, so it is safe to build against and safe to classload anywhere. What it promises and for how long is [ADR-0006](adr/0006-addon-api-stability.md).

## Materials

A material is JSON in your own namespace, at `data/<your namespace>/forgeweave/material/<name>.json`, and needs no code at all. Part sprites are greyscale and tinted from the `color` field, so a material needs no art either.

<!-- from src/gametest/resources/data/gametest_addon/forgeweave/material/addon_alloy.json -->
```json
{
  "head": {
    "durability": 320,
    "mining_speed": 5.5,
    "attack_damage": 4.0
  },
  "handle": {
    "durability_modifier": 1.1,
    "durability": 30
  },
  "extra_durability": 25,
  "incorrect_for_tool": "minecraft:incorrect_for_iron_tool",
  "traits": {
    "general": ["gametest_addon:addon_pack_trait", "gametest_addon:addon_java_trait"]
  },
  "crafting_items": [
    { "ingredient": "minecraft:sniffer_egg", "value": 144 }
  ],
  "repair_item": "minecraft:sniffer_egg",
  "color": "#4FA3C8"
}
```

`head`, `handle`, `extra_durability`, `bow`, `bowstring`, `shaft`, `fletching`, `plating` and `maille` are all optional stat blocks; a material supplies the ones its parts need. `plating` and `maille` are the armor stats, so armor materials are datapack-definable even though armor piece kinds are not.

`traits` is one list of trait ids per part. `general` covers every part. `head`, `handle`, `shaft`, `projectile`, `armor` and `fletching` are optional, and each one replaces `general` on its own part instead of adding to it: tool heads, tool handles (and crossbow bodies, which give `general` as well), arrow shafts, arrow heads and shuriken blades (on top of their `head` list), armor plating and maille, and fletching. `shield` is optional too and is what every part of a shield gives; without it a shield gives the `armor` traits. Leave another list out and that part gives the `general` traits, so a file written before `fletching` existed loads and works as it did. A list under any other name does nothing, and the log warns about it. Use `fletching` when a material also makes other parts and its fletching needs an arrow trait. Phantom membrane does this:

```json
"traits": {
  "general": ["forgeweave:duskmend"],
  "armor": ["forgeweave:skyfall"],
  "fletching": ["forgeweave:featherglide"]
}
```

A top-level `neoforge:conditions` array gates whether the material exists at all, which is how Forgeweave's own compat metals wait for the mod that owns their ingot. The crafting-item ingredient is read leniently, so naming an item another mod owns does not fail the load when that mod is absent.

To wait for one item, use `{"type": "forgeweave:item_registered", "value": "ae2:fluix_crystal"}`. It passes when an item with that id exists. To wait for a whole mod, use `neoforge:mod_loaded`.

Do not use `neoforge:registered` in a file your addon's jar ships for one of Forgeweave's registries. A client that joins a server reads that file from its own jar and tests the conditions without any registries, so `neoforge:registered` always fails there. The server has the entry and the client does not: it is missing from JEI, the guide book and the creative tab. You won't see this in singleplayer. A datapack in the world folder isn't affected, because the server sends its entries in full. Normal recipes, advancements and loot tables load on the server only, so `neoforge:registered` works in those.

`neoforge:tag_empty` does not work in these files, because they load before item tags do. Use `{"type": "forgeweave:common_tag_filled", "tags": ["c:ingots/lead"]}` instead: it passes when any installed mod ships one of those item tags with an item that exists. Forgeweave's shared metals (aluminium, brass, bronze, constantan, electrum, graphite, invar, iridium, lead, nickel, osmium, platinum, silicon, silver, tin, titanium, tungsten, uranium and zinc) use it, so a mod that tags its ingot `c:ingots/<metal>` gets the molten fluid, the parts and its melting and casting rows with no extra work. Uranium also opens on `c:raw_materials/uranium`, because some mods add the ore and no ingot. Lumium, signalum, enderium, cast iron, stainless steel, plutonium and antimony work the same way but aren't tool materials: you get the fluid and the melting and casting rows, with no parts.

The condition reads mod files only. An ingot tagged by a world datapack or a KubeJS script does not turn a metal on: these registries load before datapack tags, and KubeJS tag scripts run later still. To open a metal from a datapack, override its files under `data/forgeweave/forgeweave/` without the condition. You need `material/<metal>.json`, `melting_recipe/<metal>_ingot.json` and the casting rows you want.

A casting recipe's result can name tags the same way, `"result": {"common_tag": ["c:ingots/lead"]}`. Pair it with the condition above. When several mods supply the tag, the recipe pours the item of the first mod in the optional `"prefer": ["mekanism", "create"]` list. After those it takes a mod that also ships the metal's ingot, then the first item by id, with Eternal Ores last.

Every metal Forgeweave melts also pours plates at 144 mB and gears at 576, taking the item from `c:plates/<metal>` and `c:gears/<metal>`. Tag yours there and the row loads with no extra work. In a row of your own, write `amount` as the form's usual price. When the recipe picks an item that melts for less, such as a two-ingot Modern Industrialization gear, it charges that much less too.

### Forms that melt without a row

One melting row for `c:ingots/<metal>` also prices every other form of that metal, so you don't write rows for them. The forms are nuggets, storage blocks, ores, raw ores, raw blocks, dusts, small and tiny dusts, clumps, shards, crystals, plates, double plates, gears, rods, wires, foils, sheet metal and a few items that mods never tagged. A row for `c:gems/<gem>` does the same for the forms a gem has. `MeltingForms` holds the full table and the prices.

- The form takes its fluid and its fuel from the ingot row, and its price is a share of that row's amount.
- Ores, raw ores and raw blocks get the ore bonus, and dirty dust grows with the core as a `processed_ore` ([ore yield by core](#ore-yield-by-core)). Everything else gives the same amount in every core. A raw form or a dirty dust grows only when `c:ores/<metal>` has an item in it.
- A row of your own for the same item or tag always wins, so use one to change a price.
- Add an item to the `forgeweave:smeltery/no_form_melting` item tag to stop it melting this way.
- The rule reads live tags. If a datapack or KubeJS tags your item as `c:plates/iron`, it melts as an iron plate.
- A damaged item never melts by this rule.
- If your recipe for a form costs less metal than the table's price, players can craft and melt for a profit. Ship your own row with the real cost.

Add `"cast_only": true` if the material is a metal that is poured at the Smeltery rather than stamped at the Part Builder.

## Traits

### Over a library behavior

Forgeweave ships a library of parameterized trait behaviors. Naming one and supplying its parameters is the whole of a trait, in your own namespace at `data/<ns>/forgeweave/trait_definition/<name>.json`:

<!-- from src/gametest/resources/data/gametest_addon/forgeweave/trait_definition/addon_pack_trait.json -->
```json
{
  "behavior": "forgeweave:extra_modifier_slots",
  "count": 2
}
```

A material then names `<ns>:<name>` in its `traits` block, and your pack supplies the `trait.<ns>.<name>.name` and `.description` lang keys. `neoforge:conditions` gates a definition the same way it gates a material.

The full behavior list is `TraitBehaviors`. If a bad `behavior` id fails the parse, the error names every behavior Forgeweave knows about, including the ones addons registered.

### Your own behavior type

When the logic is not something parameters can express, register the behavior *type* from Java and leave the parameters in data. One registration then serves every pack that installs your mod:

<!-- from src/gametest/java/dev/gkissel/forgeweave/gametest/addon/GameTestAddon.java -->
```java
public record FlatAttackBonus(float amount) implements Trait {

    public static final MapCodec<FlatAttackBonus> CODEC =
            Codec.FLOAT.fieldOf("amount").xmap(FlatAttackBonus::new, FlatAttackBonus::amount);

    @Override
    public float attackDamageBonus(ItemStack stack) {
        return amount;
    }
}
```

Registered in your mod's constructor:

<!-- from src/gametest/java/dev/gkissel/forgeweave/gametest/addon/GameTestAddon.java -->
```java
TraitRegistry.registerBehavior(TRAIT_BEHAVIOR_ID, FlatAttackBonus.CODEC);
```

and named from a definition file exactly like a built-in one:

<!-- from src/gametest/resources/data/gametest_addon/forgeweave/trait_definition/addon_java_trait.json -->
```json
{
  "behavior": "gametest_addon:flat_attack_bonus",
  "amount": 2.5
}
```

### One finished trait

`TraitRegistry.register(id, trait)` adds a single finished `Trait` under an id, for logic with nothing to parameterize. A material naming that id gets the behavior the same way it gets a built-in one. Nothing here is gated by `compat.kubejsTraits`. That toggle governs KubeJS script traits only, and your content is governed by your own config.

### From a KubeJS script

Startup scripts get a builder whose callbacks mirror the `Trait` hooks:

```js
// kubejs/startup_scripts/forgeweave_traits.js
ForgeweaveEvents.traits(event => {
    event.register('mypack:frosty')
        .onAfterHit((stack, level, attacker, target) => target.potionEffects.add('minecraft:slowness', 60))
        .onMiningSpeed((stack, effective, originalSpeed, speed) => speed * 1.25)
        .bonusSlots(1)
})
```

This path is behind the `compat.kubejsTraits` config toggle.

### An effect that Waning must not shorten

The behavior `forgeweave:shorten_harmful_effects`, which the Waning traits use, makes harmful effects on the wearer run out sooner. It already leaves instant effects and effects with no end alone. If your mod or pack has a harmful effect that must last its full time, such as a curse, add it to the mob effect tag `forgeweave:incurable`. The file is `data/forgeweave/tags/mob_effect/incurable.json`:

<!-- from src/gametest/resources/data/forgeweave/tags/mob_effect/incurable.json -->
```json
{
  "values": [
    "minecraft:unluck"
  ]
}
```

Forgeweave ships the tag empty. It is there because Minecraft 26 no longer lists what cures an effect.

## Modifiers

The modifier side is deliberately the same shape as the trait side, one registry over.

### Over a library behavior

`data/<ns>/forgeweave/modifier_definition/<name>.json`:

<!-- from src/gametest/resources/data/gametest_addon/forgeweave/modifier_definition/addon_pack_modifier.json -->
```json
{
  "behavior": "forgeweave:bonus_slots",
  "flat": 2
}
```

### Your own behavior type

<!-- from src/gametest/java/dev/gkissel/forgeweave/gametest/addon/GameTestAddon.java -->
```java
public record FlatAttackModifier(float amount) implements Modifier {

    public static final MapCodec<FlatAttackModifier> CODEC =
            Codec.FLOAT.fieldOf("amount").xmap(FlatAttackModifier::new, FlatAttackModifier::amount);

    @Override
    public float attackDamage(int level, float attackDamage, float baseAttackDamage) {
        return attackDamage + amount * level;
    }
}
```

<!-- from src/gametest/java/dev/gkissel/forgeweave/gametest/addon/GameTestAddon.java -->
```java
ModifierRegistry.registerBehavior(MODIFIER_BEHAVIOR_ID, FlatAttackModifier.CODEC);
```

### One finished modifier

<!-- from src/gametest/java/dev/gkissel/forgeweave/gametest/addon/GameTestAddon.java -->
```java
public static final Modifier WHETTED = new Modifier() {
    @Override
    public float attackDamage(int level, float attackDamage, float baseAttackDamage) {
        return attackDamage + WHETTED_PER_LEVEL * level;
    }
};
```

<!-- from src/gametest/java/dev/gkissel/forgeweave/gametest/addon/GameTestAddon.java -->
```java
ModifierRegistry.register(MODIFIER_ID, WHETTED);
```

### A modifier still needs a recipe

Registering or defining a modifier does not put it within a player's reach. A modifier reaches a tool only through a `modifier_recipe` naming its id, whatever defined it:

<!-- from src/gametest/resources/data/gametest_addon/forgeweave/modifier_recipe/addon_whetted.json -->
```json
{
  "modifier": "gametest_addon:whetted",
  "reagents": [
    {
      "ingredient": "minecraft:goat_horn"
    }
  ],
  "cost": 1,
  "max_level": 1
}
```

Your addon supplies the `modifier.<ns>.<name>.name` and `.description` lang keys.

There is no `ForgeweaveEvents.modifiers` KubeJS builder. That is deliberate (ADR-0004 item 3) and stays so until a pack author asks for one.

## The registration window

`TraitRegistry`, `ModifierRegistry`, `ForgeweaveTools` and `UpgradeHosts` all take registrations during **mod construction**: from your mod's constructor, or from an `FMLConstructModEvent` listener.

<!-- from src/gametest/java/dev/gkissel/forgeweave/gametest/addon/GameTestAddon.java -->
```java
public GameTestAddon(IEventBus modEventBus) {
    ITEMS.register(modEventBus);
    BLOCKS.register(modEventBus);
    ForgeweaveTools.registerPart(PartDefinition.stamped(BLADE_ID, PartKind.HEAD, BLADE, PATTERN, BLADE_COST));
    ForgeweaveTools.registerTool(TOOL_DEFINITION, TOOL);
    TraitRegistry.registerBehavior(TRAIT_BEHAVIOR_ID, FlatAttackBonus.CODEC);
    ModifierRegistry.registerBehavior(MODIFIER_BEHAVIOR_ID, FlatAttackModifier.CODEC);
    ModifierRegistry.register(MODIFIER_ID, WHETTED);
    UpgradeHosts.register(host());
}
```

A registration that arrives after the window closes throws, naming the id, rather than being quietly dropped into a table nothing will read again. Two addons claiming one id also throws: that is a packaging bug, not a precedence question.

## Id collisions

**A built-in Forgeweave id always wins**, and this is the one collision that does not throw. Forgeweave keeps the built-in, ignores the registration or the file, and logs the collision. The rule is uniform across traits, modifiers, definitions and behavior types, and it has been the datapack rule since the definition registries shipped.

Use your own namespace and the question never comes up.

## Recipes

All thirteen of Forgeweave's data-driven content registries take JSON in your own namespace:

| Registry | Path under `data/<ns>/forgeweave/` |
| --- | --- |
| Materials | `material/` |
| Trait definitions | `trait_definition/` |
| Modifier definitions | `modifier_definition/` |
| Melting | `melting_recipe/` |
| Casting | `casting_recipe/` |
| Alloying | `alloy_recipe/` |
| Smeltery fuel | `smeltery_fuel/` |
| Entity melting | `entity_melting_recipe/` |
| Core transform | `core_transform_recipe/` |
| Modifier application | `modifier_recipe/` |
| Embossing | `embossing_recipe/` |
| Modifier Worktable | `worktable_recipe/` |
| Gear conversion | `gear_conversion/` |

Copy a shipped file from `src/main/resources/data/forgeweave/forgeweave/<folder>/` for the exact shape. Every one of them accepts a top-level `neoforge:conditions` array.

Your recipes are in the same registries Forgeweave's own are, so **JEI shows them in the existing categories with no work**. A genuinely new recipe type is yours to register with JEI under your own plugin; Forgeweave's JEI categories are closed.

### Gear conversion

A plain tool, sword, shield or armor piece alone in a crafting grid becomes the Forgeweave one. Your mod's gear does too, with no file, when all of this holds:

- Its class is vanilla's (`Item`, `AxeItem` and so on), or a subclass that adds no method and no interface.
- It is in exactly one of the item tags `#minecraft:pickaxes`, `shovels`, `axes`, `hoes`, `swords` and `spears`, or it is an `AxeItem`, `ShovelItem`, `HoeItem` or `ShieldItem`, or an armor piece by its `equippable` slot.
- It repairs with the repair item of a Forgeweave material, such as `c:ingots/steel`.
- It has no component, attribute, mining rule, energy, fluid or item storage that the vanilla item of its kind lacks, and a sword swings at vanilla's speed.
- Its tier uses one of the vanilla or Forgeweave `incorrect_for_*_tool` tags.
- The material mines no deeper and its plating protects no better than your item does.

A rule converts an item the list leaves out. `gear` and `material` are optional and found the usual way when left out:

```json
{
  "item": "yourmod:steel_paxel",
  "gear": "forgeweave:pickaxe",
  "material": "forgeweave:steel"
}
```

To keep an item from converting, add it to the item tag `forgeweave:not_convertible`. The tag wins over a rule. Any other crafting recipe for the same single item wins over the conversion, and an item with data the result cannot carry, such as a socket or a stored charge, never converts. An item that would lose something the preview warns about converts only in a crafting grid that a player has open, and only if that grid's menu has a vanilla `ResultSlot`.

### Ore yield by core

A melting recipe holds a base amount. Two optional flags make the core tier scale it; without either, the amount is the same in every core.

| Flag | Use it for | Standard | Nether | End | Deep |
| --- | --- | --- | --- | --- | --- |
| `"ore": true` | Ores, raw ores and raw blocks | 1.5x | 2x | 2.5x | 3x |
| `"processed_ore": true` | Ores a machine already multiplied: Create's crushed ores and dirty dust | 1x | 1.33x | 1.67x | 2x |

So a 144 mB `processed_ore` row gives 144, 192, 240 and 288 mB. Fractions round down. A row can have one flag, not both, and a row with neither behaves as it always has. The `oreToIngotRatio` server setting scales both flags by the same factor.

Don't put either flag on something players can make from ingots, or a good core turns it into free metal. That is why plain dust has neither.

### Recipes from KubeJS

`event.recipes.forgeweave.melting(...)` does not exist and will not. KubeJS's recipe schema API edits the vanilla recipe manager, whose entries live under `data/<ns>/recipe/` and carry a `type` field. None of the thirteen above is one of those: each is a datapack **registry** loaded by `RegistryDataLoader`, which the recipe manager never sees. A `RecipeSchema` for them would describe something KubeJS has no way to write.

The seam that does reach a datapack registry is `ServerEvents.registry`, and Forgeweave hands it every one of the thirteen:

```js
// kubejs/server_scripts/forgeweave_recipes.js
ServerEvents.registry('forgeweave:melting_recipe', event => {
    event.createFromJson('mypack:molten_mythril', {
        input: { tag: 'c:ingots/mythril' },
        fluid: 'forgeweave:molten_iron',
        amount: 144
    })
})
```

The object is read through Forgeweave's own codec, so a bad field fails exactly the way the same file in a `data/` folder would. Materials and definitions work the same way, under `ServerEvents.registry('forgeweave:material', ...)`, `'forgeweave:trait_definition'` and so on. That is what makes scripting worth the trouble: a loop over your metals writes forty melting recipes without forty files.

## Tools and tool parts

**A tool is registered in Java and cannot be defined by a datapack.** A tool needs an `Item` instance and a model with one tinted layer per part, and a datapack can produce neither. This was the audit's first open question and the maintainer's answer on 2026-09-18; it is not a gap waiting to be filled.

A part and a tool, through `ForgeweaveTools`:

<!-- from src/gametest/java/dev/gkissel/forgeweave/gametest/addon/GameTestAddon.java -->
```java
public static final DeferredItem<Item> BLADE =
        ITEMS.registerItem("test_blade", properties -> ForgeweaveTools.partItem(PartKind.HEAD, properties));
```

<!-- from src/gametest/java/dev/gkissel/forgeweave/gametest/addon/GameTestAddon.java -->
```java
public static final ToolDefinition TOOL_DEFINITION = ToolDefinition.builder(TOOL_ID, ToolFamily.MELEE)
        .part(PartRole.HEAD, BLADE_ID)
        .part(PartRole.HANDLE, Identifier.fromNamespaceAndPath(Forgeweave.MODID, "tool_handle"))
        .weapon()
        .attackSpeed(1.6f)
        .flatAttackBonus(2.0f)
        .build();
```

A slot may name one of Forgeweave's own parts as well as your own, as the handle slot does here.

A registered tool gets a Tool Station tab whose slots are laid out from its part count, assembles and repairs there, shows in the creative tab, renders its layers tinted by the materials it was built from, and answers the same modifier, trait and leveling machinery a built-in tool does. `.weapon()` halves the durability a hit costs. It does not make the tool disable shields: for that, add it to the item tag `forgeweave:disables_shields`. A registered part is offered at the Stencil Table and stamped at the Part Builder at the cost you named, in units where one ingot is `ForgeweaveTools.INGOT_VALUE`.

**Art.** Ship one texture per layer at `<your namespace>:textures/item/<tool>_<layer>.png`, plus a `_broken` variant of the layer that shows damage. Layer names come from the part roles in Forgeweave's back-to-front drawing order, numbered from the second occurrence of a role on: a handle-head-binding tool is `handle`, `head`, `binding`, and a two-headed one is `handle`, `head`, `head2`. Nothing has to be added to a Forgeweave table for those paths to resolve.

## Smeltery blocks

The smeltery scan decides its wall, floor, tank, I-O and energized roles by **block tag**, so your own block joins a role from a tag file with no Java and no Forgeweave change:

| Role | Tag |
| --- | --- |
| Wall | `forgeweave:smeltery/wall` |
| Floor | `forgeweave:smeltery/floor` |
| Tank | `forgeweave:smeltery/tanks` |
| I-O | `forgeweave:smeltery/io` |
| Energized | `forgeweave:smeltery/energized` |

Add your block to the tag from your own `data/forgeweave/tags/block/smeltery/<role>.json`; datapack tag files from different mods merge rather than replace, so you are adding to the shipped members rather than shadowing them.

## Reclaiming an upgrade on a part swap

If your mod attaches something to a Forgeweave tool (a module, a socket, an augment), register an `UpgradeHosts.Host` so a part swap that invalidates it hands it back as items instead of destroying it. Forgeweave asks every host at the one point a swap is resolved, and what the hosts return joins the parts the swap already gives back.

<!-- from src/gametest/java/dev/gkissel/forgeweave/gametest/addon/GameTestAddon.java -->
```java
public static UpgradeHosts.Host host() {
    return (original, replacement) -> original.is(TOOL.get()) && !replacement.is(TOOL.get())
            ? List.of(new ItemStack(PATTERN.get()))
            : List.of();
}
```

The contract: mutate `replacement` and never `original`; strip only what the replacement genuinely cannot use; return what the player should get, empty when nothing changed; and return nothing at all when your own config toggle is off. Off is inert, not destructive.

## Granting tool XP

`ToolLeveling.addXp(stack, amount, player)` is the one call every XP source makes, and your mod can grant XP for its own activity today.

It is **not** in the api package, and that is deliberate. It is a call into Forgeweave rather than a type an addon implements, and the api package may import only Minecraft, NeoForge and itself. Moving it would mean dragging `config`, `item`, `menu` and `tool` in behind it, or adding an indirection with exactly one implementation. It stays public where it is and carries the same promise as the api package ([ADR-0006](adr/0006-addon-api-stability.md) tier 3).

## What is closed

Say so up front in your own documentation rather than discovering it late.

- **A new tool from a datapack.** Java only, as above.
- **The guide book.** `BookStructure` reads its sections from the mod classpath rather than the resource manager, so nothing outside the Forgeweave jar can add a section or a page, and a resource pack cannot override one. This is the largest item the audit found and the least asked for; it stays closed until an addon author asks, the posture ADR-0004 took on the KubeJS modifier builder.
- **Part kinds and armor piece kinds.** `PartItem.Kind` and `ToolConstants.Role` are enums tied to `Material`'s stat block fields, and armor piece types are vanilla's four-value enum. A new part kind is a new stat system, not a registration. Armor *materials* are open, through `plating` and `maille`.
- **Item forms for a material** (ingot, nugget, dust, plate, gear, wire, ore chain). Forgeweave generates these for its own metals only. Ship your own items; the forms of a metal belong to the mod that owns it.
- **JEI categories.** Register your own JEI plugin for a genuinely new recipe type. Your entries in Forgeweave's registries need nothing.
- **Forgeweave's config file.** You cannot add a toggle to it, and `forgeweave:compat_toggle` can only name the five toggles it knows. Use `neoforge:mod_loaded` or your own condition type, and put your toggles in your own config.

## When your addon is removed

Four cases, and only the last one loses anything.

| What defined it | What happens to a player's stack |
| --- | --- |
| A modifier | The entry keeps its id and level and contributes nothing. Unknown ids are kept, not dropped, and work again the moment the addon returns. |
| A trait | The same. Every hook site treats an unresolvable trait id as no trait. |
| A material | A finished tool keeps working: its stats were baked in at assembly. What breaks is anything that looks the material up live: the tooltip's material name, repair, and the traits that material granted. Loose, unassembled **parts** are worse off: the stations refuse them with a message until the addon returns. |
| A tool or part item | Lost. The item id itself is gone, so vanilla's own behavior applies. Nothing Forgeweave can do, and worth saying in your own documentation. |

Removing an addon that defined traits or modifiers is safe and reversible. Removing one that defined materials degrades tools rather than breaking them. Removing one that defined tools loses them.

## The sync budget

Every one of the thirteen registries passes its codec as its network codec, so all of it is sent to every client on login. Your content rides that path with no extra work, and a client with only Forgeweave installed still receives an addon server's definitions, because the payload is data rather than classes.

Materials are the bulk of it. Forgeweave's own roster is budgeted by a test at 193 KB, but that test walks Forgeweave's own data folder and cannot see yours. What actually goes out is logged at server start:

```
Material registry sync payload: 85 of 85 materials encode to 60880 bytes
```

That is a server where 85 of Forgeweave's own materials passed their `neoforge:conditions`, so a little over 700 bytes each. Read the line on your own install rather than guessing: a few hundred addon materials are fine and a few thousand are not. If you are shipping a large roster, keep stat blocks a material's parts do not use out of the JSON.

The same caveat applies to JEI: its display-recipe budget was measured against Forgeweave's own material roster, so an install with several large addons builds larger lists than anything CI measures.

## Running the stations without a player

A villager, a golem or a machine from your mod can do a smith's whole job: melt ore, open faucets, cast parts, build tools, repair them, swap parts, and add or remove modifiers. `ForgeweaveSmithing.stations()` works at blocks and `ForgeweaveSmithing.gear()` answers questions about tools, parts and materials. Both follow the rules a player follows, because they run the code behind the menus. A large tool still needs a Tool Forge, and a family or material the server switched off stays off.

Call them on the server thread, from common setup on. They throw an `IllegalStateException` before that, and everything that takes a `ServerLevel` throws one on any other thread.

`VillageSmith` is the example. The test that uses it starts a villager with raw iron and coal and ends with a repaired steel broadsword.

<!-- from src/gametest/java/dev/gkissel/forgeweave/gametest/addon/VillageSmith.java -->
```java
/**
 * Works at a Tool Station, Tool Forge or Part Builder with what lies in those slots of the villager's
 * bag. Returns {@code null} when it worked, or what a player would have read instead.
 */
static Component work(ServerLevel level, BlockPos station, Villager smith, int... slots) {
    SimpleContainer bag = smith.getInventory();
    List<ItemStack> inputs = IntStream.of(slots).mapToObj(bag::getItem).toList();
    StationResult made = ForgeweaveSmithing.stations().work(level, station, inputs, smith, false);
    if (!made.succeeded()) {
        return made.refusal();
    }
    // The inputs are paid for by now. What was made and what is left over still needs a place.
    Stream.concat(Stream.of(made.output()), made.returned().stream())
            .map(bag::addItem)
            .filter(noRoom -> !noRoom.isEmpty())
            .forEach(noRoom -> smith.spawnAtLocation(level, noRoom));
    return null;
}

/** Sets a Caster to make {@code part} out of the metal that is put into it. */
static boolean prepareCaster(ServerLevel level, BlockPos caster, Identifier part) {
    Stations stations = ForgeweaveSmithing.stations();
    return ForgeweaveSmithing.gear().part(level, part).flatMap(PartInfo::cast)
            .map(cast -> stations.setCast(level, caster, cast) && stations.setSource(level, caster, null))
            .orElse(false);
}
```

### Working at a station

`Stations.work` takes the block's position and a stack for each slot, does one job and returns a `StationResult`. The block and the stacks decide the job, and `action` says which it was.

| Block | Stacks | `action` |
| --- | --- | --- |
| Tool Station, Tool Forge | one part per slot, in the order of `GearType.parts` | `ASSEMBLE` |
| Tool Station, Tool Forge | a tool, then its repair material | `REPAIR` |
| Tool Station, Tool Forge | a tool, then new parts for it | `SWAP_PARTS` |
| Tool Station, Tool Forge | a tool, then what a modifier takes | `MODIFY` |
| Part Builder | a pattern, then one or two stacks of material | `MAKE_PART` |
| Stencil Table | a blank pattern, or a cut one if the server allows that | `MAKE_PATTERN` |
| Modifier Worktable | a tool, then the two reagent slots | `REWORK_MODIFIERS` |

- The stacks are yours. The call shrinks them by what the job costs, and never touches items a player left in the station. Store `output` and `returned` yourself: `returned` holds the shards left over at a Part Builder, the parts a swap took off and the dry sponge of a Modifier Worktable.
- A part swap on a damaged tool uses up an old part that pays for repairs, such as a head or a plating, and leaves it out of `returned`. Repair the tool first if your worker should keep that part.
- With `simulate` set to `true` nothing is shrunk and you get the same answer.
- A refusal spends nothing. `refusal` is the message a player would read at that station, ready to show. Where a player only sees an empty result slot, it says that these items don't make anything.
- Never shrink a stack that belongs to someone's item handler. Pass copies instead, then take the counts in `used` out of the handler.
- `worker` is optional and decides where the crafting sound comes from. No advancement, statistic or XP is given to anyone.
- Forgeweave doesn't check claims or any other protection. Ask the claim mod before you send a worker to a block.
- A position with no station, or in a chunk that isn't loaded, is refused as well. The same stack object in two slots, or more stacks than the station has slots, throws an `IllegalArgumentException`.

The Stencil Table and the Modifier Worktable have buttons, and `work` takes the player's pick as `choice`. `choices` lists what there is to pick:

- At the Stencil Table it is the item id of the pattern, such as `forgeweave:pattern_sword_blade`.
- At the Modifier Worktable it is the id of a modifier on the tool. A wet sponge takes a level off it. A compass moves it one place on, or one place back if the compass is in the second slot and the first is an empty stack. The compass isn't used up. Paper and glass hide and show how the modifiers look, and need no choice.

### Faucets, casting tables and other blocks to click

These calls do what a click or a button does, and each one can be read as well.

| Call | Block | What it does |
| --- | --- | --- |
| `setPouring`, `isPouring` | faucet | Opens or closes it. An open faucet fills the table below and then stops by itself, so opening it once makes one cast. |
| `takeByHand` | casting table, casting basin | Takes the result, or the cast once the result is gone. Gives nothing while there is fluid on the table. |
| `takeByHand` | drying rack | Takes what hangs there, dry or not. |
| `takeByHand` | Seared Caster, Alloy Caster | Takes back one stack that waits to be melted. |
| `setAlloying`, `SmelteryState.alloying` | smeltery core | Switches alloying on or off. |
| `setFlow`, `flow` | seared channel, Casters, Caster Hub | Sets what one side lets through. |
| `setItemMoving`, `itemMoving` | Casters, Caster Hub | Sets whether the block pulls and pushes items, and whether a Hub fills one Caster before the next. |
| `setOverdrive`, `isOverdriven` | energized tank | Switches overdrive on or off. |

To cast a part, put its cast into slot 0 of the table, call `pourFirst` with the metal, and open the faucet. Take the part out once it has cooled. Then `takeByHand` gives the cast back, and the table is free for another.

With a duct in place of the drain you don't need `pourFirst`. Put a bucket of the metal into the duct's item slot and only that metal comes through. Read the slot to see the filter, and take the bucket out to clear it. The bucket has to be a full one, as it does for a player, and a worker can fill an empty one at a drain.

### The smeltery and the Casters

`smeltery` reads a core: whether it stands, its heat, its fuel, the fluids inside and what melts in each slot. `melting` says what an item would melt into there and whether it is hot enough. `pourFirst` moves a fluid to the bottom, where a drain or a faucet takes from first. It works for a seared reservoir too.

`caster` reads a seared Caster or an Alloy Caster, and `setCast`, `setAlloy` and `setSource` change what a player sets on its screen. Casts are built into a Caster, so no cast item is needed. The Casting Basin item stands for the basin.

A Caster that casts from the smeltery's tank makes as many at once as the metal allows and goes on until the metal runs out. For one sword blade, let it melt items and put in two ingots.

Moving items and fluids needs no Forgeweave class. These blocks have the NeoForge capabilities:

| Block | Items | Fluids and energy |
| --- | --- | --- |
| Smeltery core | one item in each melting slot, in and out | only the fluid that upgrades the core |
| Chute | the core's slots | none |
| Drain | none | the smeltery's tank: the bottom fluid first, or the one you name |
| Duct | its filter slot, one full bucket | the smeltery's tank, that filter's fluid only |
| Seared tank | none | fluid, which is also where fuel goes |
| Energized tank | none | energy, and the fluid sample |
| Casting table, casting basin | slot 0 takes a cast while it is empty, slot 1 gives the result | fill it with exactly what the recipe needs |
| Seared Caster, Alloy Caster, Caster Hub | in and out as each face is set. With no side given, both | leftover metal, out only |
| Seared channel | none | fluid, only in: at the top, and at each side set to `IN` |
| Pattern Chest, Part Chest, seared furnace | in and out | none |
| Drying rack | in, and out once it is dry | none |
| Tool Station, Tool Forge, Part Builder, Stencil Table, Modifier Worktable | none, use `work` | none |

A hopper or a pipe never gets a cast back out of a casting table. Use `takeByHand` for that.

### What is left to you

- The Crafting Station runs vanilla recipes. Ask the recipe manager for those.
- To name a tool, set `minecraft:custom_name` on the stack.
- A seared furnace doesn't tell how far it is. Wait until the finished item shows up in its slot.
- Items a player left inside a station stay there, since they are the player's.

### Gear without a block

`Gear.info` tells what a stack is, whether it is broken and what each part is made of. `types` and `type` list the tools and armor with their parts in order. `part` has the pattern, the cast, the cost in millibuckets (144 to an ingot) and the materials for one part.

`buildForFree` makes a finished tool out of nothing. It is there for trades and rewards, and it is the only call here that makes an item nobody paid for. A loot table can do the same with the `forgeweave:assemble_tool` function and no Java.

To recognize our gear by tag, these are the ones it is in:

- `minecraft:swords`, `axes`, `pickaxes`, `shovels`, `hoes`, `head_armor`, `chest_armor`, `leg_armor` and `foot_armor`.
- `c:tools/melee_weapon`, `mining_tool`, `ranged_weapon`, `bow`, `crossbow`, `shield`, `spear`, `mace` and `shear`.
- `forgeweave:large_tools`, for what only a Tool Forge builds.
- `c:casts` and `c:patterns`, for the casts and patterns.

A broken tool keeps its tags. Ask `Gear.info` before you hand it to a fighter.

## Stability

What is promised, for how long, and how a break is announced: [ADR-0006](adr/0006-addon-api-stability.md).

The short version. Datapack JSON shapes and the stack serialization contract are stable from the release the api package shipped in. The Java API under `dev.gkissel.forgeweave.api` is provisional for one minor release, then stable on the same terms. The `api.smithing` package is newer than the rest, so its provisional release is the first one that carries it. Everything outside that package is internal and may change without notice, whatever its visibility.
