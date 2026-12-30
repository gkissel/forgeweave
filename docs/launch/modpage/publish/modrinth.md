![Forgeweave](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/banner.png)

# Forgeweave

Forgeweave brings modular tools and armor, material traits, modifiers, melting, alloying and casting to Minecraft 1.21.1, 26.1.2, 26.2, 26.3 and 26.4.1. It runs on NeoForge, and there is a beta for Fabric. You cut patterns, shape parts from the material you choose, and assemble them into a tool whose stats come from what it is made of. A tool that reaches 0 durability breaks but is never destroyed: you repair it at the Tool Station and keep going.

The mod ships 28 tool shapes, 8 armor pieces, 263 materials, 202 traits, 65 modifiers and a multiblock smeltery. It is MIT licensed and open source.

The numbers on this page are for NeoForge on Minecraft 1.21.1. The other versions have fewer materials, because some of the mods they belong to are not out for them.

### Fabric beta

- Out for the same 5 Minecraft versions. [Get the Fabric files here](https://modrinth.com/mod/forgeweave/versions?l=fabric).
- Needs Fabric Loader and Fabric API.
- Back up your world first, and report what breaks on [GitHub](https://github.com/gkissel/forgeweave/issues).
- It has the content of Forgeweave 1.3.3 for now, so diamond tools, wood and stone armor and leveling arrows are not in it.
- It has no Ponder scenes, and nothing for mods that have no Fabric version.

## ![Features](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/section-features.png)

### ![Build tools from parts](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-modular-tools.png)

There are 28 tool shapes and 2 kinds of ammo, and every one is assembled from interchangeable parts.

- 10 mining and farming tools: pickaxe, shovel, hatchet, mattock, kama, hammer, excavator, lumberaxe, scythe and vein hammer.
- 14 melee weapons: broadsword, longsword, rapier, battlesign, frying pan, dagger, battleaxe, scimitar, katana, warmace, cleaver, halberd, spear and glaive.
- 3 ranged weapons: shortbow, longbow and crossbow.
- 1 offhand shield.
- Ammo: material arrows and shuriken.

The first tool takes 3 blocks. The Stencil Table turns a blank pattern into a part pattern, the Part Builder turns a pattern and a material into a part, and the Tool Station assembles the parts. Large tools are built at the Tool Forge, which has every tool and armor button on one page and takes 5% off repair costs. The Crafting Station is a crafting table that keeps its items when you close it, and the Pattern Chest and Part Chest keep their inventory when you break them.

![Modular tools](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/modular-tools.jpg)

### ![263 materials](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-materials.png)

Each material has its own stats and its own traits, and a material can grant different traits through a head than through a handle or an armor plate. The roster has 3 groups:

- 56 base materials that are always available, such as wood, stone, flint, bone, leather, slime, iron, copper, cobalt, ardite, manyullyn, obsidian, diamond and netherite.
- 29 original Forgeweave materials from the mod's own ores and alloys.
- 178 materials that load only when the mod that owns them is installed.

You carve wood, stone, bone, diamond and the like at the Part Builder. Metals are melted and cast. Diamond is only ever carved, and 1 diamond is worth 1 ingot.

About 48 metals come in a full set of forms: ingot, nugget, plate, double plate, rod, gear, wire and 3 sizes of dust. Create, Immersive Engineering, EnderIO, Mekanism and Occultism can each make the dusts.

![Materials](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/materials.jpg)

### ![202 traits](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-traits.png)

A trait is what a material does beyond its numbers. The tooltip states the real figure for each one. A few examples, quoted from the game:

- Autosmelt (firewood): "Harvested blocks drop their furnace-smelted result."
- Lightweight (cobalt): "15% more mining, attack and bow draw speed."
- Petramor (ardite): "Mining stone, ore or any other pickaxe block has a 10% chance to repair 5 durability."
- Momentum (hepatizon): "Mining without pause builds speed, 1.25% a block up to 40% after 32."
- Cheap (stone): "A repair gives back 25% more durability than the material is worth."

Traits cover combat, mining, armor and utility. The mod adds 6 status effects for them to work with: Bleeding, Lacerated, Splintered, Enderference, Pierced and Grievous Wound.

On a bow or crossbow, every trait and modifier that changes a hit works on each arrow it shoots: vanilla, tipped, spectral or made at the Tool Station.

![Traits](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/traits.jpg)

### ![65 modifiers and embossing](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-modifiers.png)

Modifiers are applied to a finished tool at the Tool Station and spend its modifier slots. Examples, quoted from the game:

- Veinmine: "Hold the Vein Mine key to take a whole run of ore, logs or soil in one swing: 4 blocks a level, up to 20 at level 5."
- Reinforced: "A 20% chance per level to negate durability damage outright, so level 5 never wears at all."
- Elytra Flight: "Spends a real elytra to teach the chestplate to glide exactly as a worn elytra does."
- Night Vision: "You see in the dark for as long as you wear the helmet. Works once all 8 golden carrots are in."
- Double Jump: "Press jump again in the air to rise 1.25 blocks, 1 time each time you leave the ground. It does not make a fall hurt less."

Armor also takes Water Walking, Slow Glide, Hushed for quiet sneaking and Deft for faster mining. Elytra Flight replaces Double Jump and Slow Glide, and Creative Flight replaces Elytra Flight. You get the slots back, but not the ingredients.

Embossing spends a spare part to give a finished tool that part material's traits without changing its stats. It costs no modifier slot, and a tool takes 1 embossment.

The Modifier Worktable works on modifiers a tool already has. A wet sponge takes 1 level off and returns its slots, a compass moves a modifier up or down the list, and you can hide or show modifier visuals.

By default a Forgeweave tool cannot be enchanted at the enchanting table or with a book at the anvil. A server option turns that on.

![Modifiers](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/modifiers.jpg)

### ![Tools and armor level up with use](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-leveling.png)

Every tool and armor piece earns experience by doing its job: breaking blocks, killing mobs, landing shots, or keeping damage off you. Arrows and shuriken level up too, from the damage they deal, paid when the target dies. Each level grants 1 modifier slot and nothing else.

The first level costs 500 experience and so does the second. After that each level costs twice the one before: 1000, 2000, 4000. There is no level cap by default. The 5 area tools (hammer, excavator, lumberaxe, scythe and vein hammer) cost 9 times as much.

A level-up plays a chime, prints a line in chat, and gives the tool a named rank on its tooltip, from "Like new" at level 0 to "Awesome" at level 11.

### ![A multiblock smeltery](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-smeltery.png)

![The 4 smeltery tiers](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/smeltery-tiers.png)

![10 ore in each tier give 15, 20, 25 and 30 ingots](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/smeltery-tiers.jpg)

Build the smeltery from grout and seared bricks, then melt, alloy and cast. Casting tables, casting basins, faucets and channels move the metal, and casts come as reusable gold casts or single-use clay casts. The mod ships 43 alloy recipes, 5 fuels and 195 fluids. 11 of the alloys need another mod's metals.

The core in the wall decides how much metal an ore gives. There are 4 cores, and each one after the first is made by pouring fluid over the one before:

| Core | Ingots per ore | How you get it |
|---|---|---|
| Standard | 1.5 | Crafted from 8 seared bricks |
| Nether | 2 | Half a bucket of blazing blood over a Standard Core |
| End | 2.5 | 1 bucket of molten dragon breath over a Nether Core |
| Deep | 3 | 2 buckets of deep blood over an End Core |

When you place a better core, molten metal runs through the walls and recasts them in the new tier's look. After that the mortar keeps moving slowly, in each tier's own way. Client options turn both animations off.

Mobs that walk into a smeltery melt. 7 recipes cover them, and deep blood comes from a warden.

The Seared Furnace and the Seared Reservoir are separate multiblocks with their own controllers. The Energized Tank heats a smeltery with Forge Energy instead of burning fuel, and its overdrive button doubles both the melting speed and the energy cost. The coil on its face shows how full it is and lights up in overdrive.

Seared blocks come in 25 patterns for walls and floors, and 12 of them also have stairs and a slab. To keep a tier's look anywhere, craft the blocks with grout (Standard), a nether brick (Nether), end stone (End) or sculk (Deep).

Clear glass comes as blocks and panes, plain or in 16 colors.

![Smeltery](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/smeltery.jpg)

### ![Casters](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-casters.png)

A Seared Caster goes in the wall of a smeltery, a Seared Furnace or a Seared Reservoir. Items go in by hand, hopper or pipe, and it melts and casts them with every cast built in. An Alloy Caster takes up to 3 metals, mixes them and casts the alloy. A Caster Hub in the same wall is one door for all of them: put your items in there and it finds a Caster that can cast them.

Applied Energistics 2, Refined Storage and Super Cool Calculator can order from the Casters. See Integrations below.

### ![Modular armor](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-armor.png)

Armor is built the way tools are, from parts. There are 8 pieces: a light helmet, chestplate, leggings and boots, and a heavy version of each. Each part has its own job:

| Part | What it gives |
|---|---|
| Plating | Armor and durability. Its shape decides which piece you get |
| Maille | Toughness and knockback resistance |
| Large plate, heavy pieces only | The extra 40% of armor |

Every solid material that makes a tool head makes armor too. A set of wood has 5 armor, stone, flint and bone have 8, iron 15, obsidian 18 and diamond 20. Worn armor shows the finish of its material, such as wood grain, stone chips or slime bubbles.

A light piece is plating and maille, built at the Tool Station. A heavy piece adds a large plate and is built only at the Tool Forge. Made of one material, it has 1.4 times the armor of the light piece. Heavy armor slows you by 3% to 8% per piece (19% for the set).

You can mix materials. A maille or large plate better than the plating counts in full, and a worse one takes away only 25% of the difference. A light iron set has 15 armor and no toughness. With cobalt maille it has 15 armor and 8 toughness.

Every part also gives its material's traits. The same trait on two parts counts once. Each piece has its own modifier slots.

Each worn piece levels on its own, from the damage it kept off you.

![Light and heavy armor of wood, stone, bone and slime](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/armor.jpg)

### ![Forgeweave's own ores and alloys](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-trackb-ores.png)

Forgeweave adds 11 ores and 18 alloys that need no other mod. The ores generate in all 3 dimensions:

- Nether: fulmenite, murkiron and warspar.
- End, outer islands only: duskspar, nightshale, hollowstone and voidglass.
- Overworld: hardcinder, voltcinder and resonite in deepslate, and starfall stone in surface stone.

3 of them name mining levels above what a netherite tool reaches: hardcinder, then warspar, then resonite. Fulmenite ore is unstable and can explode.

The Nether also has cobalt and ardite, plus brimspar, which is a smeltery fuel. Raw metal packs into blocks of 9, and a block melts with the same ore bonus. Slime islands generate too, with magma slime islands in the Nether.

![Forgeweave ores](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/trackb-ores.jpg)

### ![Materials for more than 35 mods](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-mod-materials.png)

178 materials appear when the mod that owns them is installed, with no setup. If the mod is missing, its materials do not load. The full list is under Integrations below.

![Mod materials](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/mod-materials.jpg)

### ![Deep compat with 5 mods](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-deep-compat.png)

Forgeweave gear takes part in the systems of 5 mods: Mekanism modules, Draconic fusion crafting and modules, Apotheosis gem sockets and affixes, Create goggles, and Occultism rituals.

![Deep compat](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/deep-compat.jpg)

### ![Tool Planner](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-tool-planner.png)

The Tool Planner shows any tool, weapon or armor piece in any mix of materials and modifiers before you spend a single ingot, with its stats, its traits and what it looks like. You can save a build, export it as a code and import someone else's.

"Make blueprint" puts a plan on 1 paper. Hold the blueprint when you open a Tool Station, and one click loads the parts from your inventory. Then the station lists the modifiers still to add. The blueprint is not used up.

### ![Drying Rack and gadgets](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-gadgets.png)

The Drying Rack turns raw meat into jerky and cooked meat into leather, with no power and no fuel. There are 10 kinds of jerky. Stone Torches, Stone Ladders, Wooden Rails, Punji Sticks and a refillable plate of Mom's Spaghetti come with it.

Slime Channels carry items, mobs and players along floors, walls and ceilings. They come in 6 colors, and a redstone signal stops them. 1 congealed slime smelts into 3.

### ![Guide book and Ponder scenes](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-guide-book.png)

New players get the guide book "Materials and You" the first time they join. It has 10 sections and an index of all traits. Each trait page says whether the trait works on tools, armor or both, and which materials give it. Each material page lists the numbers of every part you can make from it.

On NeoForge for Minecraft 1.21.1 and 26.1.2, 11 Ponder scenes show how to build the smeltery, cast, assemble armor and use the Casters, the Energized Tank and the other multiblocks.

![Guide book](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/guide-book.jpg)

### ![2 art sets](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-art-sets.png)

The default look is Forged, new original 16x16 art. The pack "Forgeweave Legacy Art" is built in and off by default. Turn it on in the resource pack screen to switch 215 textures to the Legacy look.

![Art sets](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/art-sets.jpg)

### ![Server options](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-config.png)

Server settings live in 4 files under `config/forgeweave/`: general, content, compat and worldgen.

- 24 compat toggles switch integrations on or off. Turning one off never deletes anything.
- Content toggles switch off whole families, such as melee weapons, ranged weapons, armor, the smeltery, modifiers or tool leveling.
- Worldgen options set whether cobalt, ardite, Forgeweave's ores and slime islands generate, and how often.


### ![Addon API, datapacks and KubeJS](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-addon-api.png)

Materials are datapack JSON, so adding one needs no code and no art. Forgeweave reads 12 datapack registries, and a datapack can define new traits by naming one of the mod's built-in behaviors and supplying its numbers. Other mods can build against the public API in `dev.gkissel.forgeweave.api` to add tools, parts, traits and modifiers.

Through the same API another mod can run the smeltery, the Casters and the stations without a player, so a villager or a machine can melt, cast, build, repair and add modifiers. The guide is in [docs/addons.md](https://github.com/gkissel/forgeweave/blob/master/docs/addons.md).


## ![Integrations](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/section-integrations.png)

Every integration is optional. Forgeweave runs with none of them installed.

### ![JEI](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-jei.png)

17 recipe categories cover parts, assembly, repair, modifiers, embossing, melting, alloying, casting, the Casters, fuel, cores and drying.

![JEI](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/jei.jpg)

### ![EMI](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-emi.png)

Forgeweave has its own EMI plugin. Every recipe category and the station fill buttons work in EMI, with or without JEI installed.

### ![Ponder](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-ponder.png)

Ponder and Flywheel are bundled in the NeoForge jar for Minecraft 1.21.1 and 26.1.2, so the 11 scenes work without a separate download. The other versions and the Fabric beta have no scenes.

### ![Jade and WTHIT](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-jade-wthit.png)

Both overlays show Forgeweave lines: casting cooldown, smeltery fluid and mining level.

### ![KubeJS](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-kubejs.png)

The `ForgeweaveEvents.traits` startup event registers script traits, and `ServerEvents.registry` can write entries into any of the 12 Forgeweave registries.

### ![Dark Mode Everywhere](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-dark-mode-everywhere.png)

Forgeweave tells Dark Mode Everywhere not to recolor the smeltery fluid display and the Tool Station's tool layers, so both keep their real colors.

### ![Apotheosis](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-apotheosis.png)

- The Socketed modifier adds 1 gem socket per level, up to 3, and gems seat in them.
- Forgeweave gear found as loot can carry Apotheosis affixes. Gear you build is never affixed.
- With Apothic Enchanting installed and the `allowVanillaEnchanting` server option on, Forgeweave gear can be enchanted at the Apotheosis enchanting table.


### ![Create](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-create.png)

The Goggles modifier mounts Create's goggles on a helmet at no modifier slot cost. Forgeweave also adds 136 mixing, crushing and pressing recipes, and 4 materials: zinc, brass, andesite alloy and rose quartz.

![Create](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/create.jpg)

### ![Mekanism](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-mekanism.png)

Gear with an atomic matter alloy part is a Mekanism module container: the Modification Station installs MekaTool and MekaSuit modules into it. Atomic matter alloy is made in the Antiprotonic Nucleosynthesizer. The Rayward armor modifier blocks 25% of radiation per level, so 4 levels stop it. All of Forgeweave's metal ores, cobalt and ardite included, go through the 2x, 3x and 4x ore steps, with 201 Mekanism recipes in total. There are 12 Mekanism materials.

![Mekanism](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/mekanism.jpg)

### ![Draconic Evolution](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-draconic-evolution.png)

Fusion crafting upgrades a tool made of a Draconic core material, through the draconium, wyvern, draconic and chaotic tiers. Gear made of one of the 4 welds (duskweld, emberweld, starweld, voidweld) hosts Draconic modules. Chaotic tier hits damage the Chaos Guardian's crystals. 10 materials in total.

### ![Occultism](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-occultism.png)

A ritual binds a spirit into a finished tool and grants a modifier without spending reagents. 4 spirits answer: foliot, djinni, afrit and marid. The modifier still costs its modifier slots. Occultism's crusher spirits also grind Forgeweave's ores, raw ores and ingots. 3 materials: iesnium, spirit attuned gem and dragonyst.

![Occultism](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/occultism.jpg)

### ![Mystical Agriculture](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-mystical-agriculture.png)

12 resource crops for Forgeweave's ores and brimspar, and 9 essence materials. Gear with an essence metal part takes Mystical Agriculture augments at that mod's own table. Essence gear has 1 augment slot, or 2 from awakened supremium upward.

![Mystical Agriculture](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/mystical-agriculture.jpg)

### ![Immersive Engineering and EnderIO](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-immersive-engineering-enderio.png)

Processing recipes for Forgeweave metals: 125 for Immersive Engineering's arc furnace, crusher and press, and 79 for EnderIO's alloy smelter and SAG mill. EnderIO also gets 8 alloy materials.

![Immersive Engineering](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/immersive-engineering.jpg)
![EnderIO](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/enderio.jpg)

### ![Powah](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-powah.png)

Forgeweave's molten fluids count as heat sources for Powah's thermo generator. The Surgebound modifier has 5 levels. In the game's words, it "raises the tool's energy capacity 25% and its mining speed 5% per level, and the nitro step at level 5 doubles both instead." 6 materials.

![Powah](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/powah.jpg)

### ![Allthemodium](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-allthemodium.png)

Forgeweave's ores generate in Allthemodium's mining dimension. Forgeweave tools can mine Allthemodium ore and Allthemodium tools can mine Forgeweave ore. 6 materials: allthemodium, vibranium, unobtainium and 3 alloys of them.

### ![Elementarium](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-elementarium.png)

6 materials: chromium, hafnium, molybdenum, palladium, tantalum and vanadium. On Minecraft 1.21.1, palladium also loads with Galosphere alone.

### ![Better Combat and Epic Fight](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-better-combat-epic-fight.png)

Forgeweave weapons come with movesets for both mods.

### ![Applied Energistics 2](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-ae2.png)

All five Minecraft versions. On 26.2, 26.3 and 26.4.1 Applied Energistics 2 itself is still an alpha.

A Pattern Provider can order from a Seared Caster or an Alloy Caster, or from all of them through a Caster Hub, and the Caster picks the cast and the alloy that make the pattern's result. How to set it up is in [docs/autocrafting.md](https://github.com/gkissel/forgeweave/blob/master/docs/autocrafting.md). AE2's materials are here too.

### ![Refined Storage](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-refined-storage.png)

Minecraft 1.21.1 and 26.1.2.

An Autocrafter orders from the Casters the same way. The setup is in [docs/autocrafting.md](https://github.com/gkissel/forgeweave/blob/master/docs/autocrafting.md). Refined Storage's materials are here too.

### ![Super Cool Calculator](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-super-cool-calculator.png)

Minecraft 1.21.1 and 26.1.2.

A Processing Calculator orders from the Casters the same way. The setup is in [docs/super-cool-calculator.md](https://github.com/gkissel/forgeweave/blob/master/docs/super-cool-calculator.md). Its Stellar Steel, Neutronium, Dark Matter and Star Shards make tool parts.

### ![CC:Tweaked](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-cc-tweaked.png)

With CC:Tweaked installed, computers and turtles can move items and fluids through the smeltery, casting blocks, tanks and chests. They can also read a smeltery's fuel, fluids and melting progress, and start a faucet. The methods and a Lua example are in [docs/computercraft.md](https://github.com/gkissel/forgeweave/blob/master/docs/computercraft.md).

### ![Material presets](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-material-presets.png)

These 23 mods get materials and nothing else: Tensura: Reincarnated, Excessive Utilities, Extra Utilities: Reutilized, Twilight Forest, Ice and Fire, Neo Vitae, Thaumaturge, Silent Gear, Just Dire Things, Actually Additions, Extreme Reactors, Avaritia, ProjectE, Psi, The Aether, L_Ender's Cataclysm, Born in Chaos, Caverns & Chasms, PneumaticCraft, Forbidden and Arcanus, Industrial Foregoing, Modern Industrialization and Eternal Ores.

Tensura: Reincarnated, Excessive Utilities, Extra Utilities: Reutilized, L_Ender's Cataclysm, Born in Chaos and Caverns & Chasms are out for Minecraft 1.21.1 only, so their materials are too.

Also on 1.21.1, the silver of Tensura: Reincarnated melts in the smeltery and makes the same parts as any other silver.

## ![What you need](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/section-requirements.png)

| Minecraft | NeoForge | Fabric beta | Java |
|---|---|---|---|
| 1.21.1 | 21.1.248 or newer | Fabric API 0.116.19 or newer | 21 |
| 26.1.2 | 26.1.2.124 or newer | Fabric API 0.155.5 or newer | 25 |
| 26.2 | 26.2.0.93 or newer | Fabric API 0.161.2 or newer | 25 |
| 26.3 | 26.3.0.99 or newer | Fabric API 0.170.0 or newer | 25 |
| 26.4.1 | 26.4.1.5-beta or newer | Fabric API 0.170.1 or newer | 25 |

- NeoForge needs no other mod. Fabric needs Fabric API and Fabric Loader 0.20.1 or newer.
- Mod Menu opens the config screen on Fabric. It is optional, like every mod under Integrations.
- Install it on the client and the server.
- MIT license. Source: https://github.com/gkissel/forgeweave
