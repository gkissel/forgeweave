![Forgeweave](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/banner.png)

# Forgeweave

Forgeweave brings modular tool building, material traits, modifiers, melting, alloying and casting to Minecraft 1.21.1, 26.1.2, 26.2, 26.3 and 26.4.1 on NeoForge. You cut patterns, shape parts from the material you choose, and assemble them into a tool whose stats come from what it is made of. A tool that reaches 0 durability breaks but is never destroyed: you repair it at the Tool Station and keep going.

The mod ships 28 tool shapes, 8 armor pieces, 262 materials, 202 traits, 65 modifiers and a multiblock smeltery. It is MIT licensed and open source.

The numbers on this page are for Minecraft 1.21.1. The other versions have fewer materials, because some of the mods they belong to are not out for them yet.

## ![Features](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/section-features.png)

### ![Build tools from parts](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-modular-tools.png)

There are 28 tool shapes and 2 kinds of ammo, and every one is assembled from interchangeable parts.

- 10 mining and farming tools: pickaxe, shovel, hatchet, mattock, kama, hammer, excavator, lumberaxe, scythe and vein hammer.
- 14 melee weapons: broadsword, longsword, rapier, battlesign, frying pan, dagger, battleaxe, scimitar, katana, warmace, cleaver, halberd, spear and glaive.
- 3 ranged weapons: shortbow, longbow and crossbow.
- 1 offhand shield.
- Ammo: material arrows and shuriken.

The first tool takes 3 blocks. The Stencil Table turns a blank pattern into a part pattern, the Part Builder turns a pattern and a material into a part, and the Tool Station assembles the parts. Large tools are built at the Tool Forge, which also takes 5% off repair costs. The Crafting Station is a crafting table that keeps its items when you close it, and the Pattern Chest and Part Chest keep their inventory when you break them.

![Modular tools](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/modular-tools.jpg)

### ![262 materials](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-materials.png)

Each material has its own stats and its own traits, and a material can grant different traits through a head than through a handle or an armor plate. The roster has 3 groups:

- 55 base materials that are always available, such as wood, bamboo, stone, flint, bone, leather, wool, phantom membrane, iron, copper, cobalt, ardite, manyullyn, obsidian, prismarine, slime and netherite.
- 29 original Forgeweave materials from the mod's own ores and alloys.
- 178 materials that load only when the mod that owns them is installed.

About 48 metals come in a full set of forms: ingot, nugget, plate, double plate, rod, gear, wire and 3 sizes of dust.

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
- Silky: "Grants Silk Touch, at the cost of 3 mining speed and 3 damage."
- Soulbound: "The tool or armor piece stays with you even after you die."
- Elytra Flight: "Spends a real elytra to teach the chestplate to glide exactly as a worn elytra does."
- Night Vision: "You see in the dark for as long as you wear the helmet. Works once all 8 golden carrots are in."
- Double Jump: "Press jump again in the air to rise 1.25 blocks, 1 time each time you leave the ground. It does not make a fall hurt less."
- Water Walking: "You walk and run on water as on land. Sneak to sink. A fall of more than 3 blocks goes through the surface."

Chestplates also take Deft, Hushed and Slow Glide. Deft breaks blocks 10% faster per level, up to 2 levels. With Hushed, mobs only notice you from half the distance while you sneak. With Slow Glide, you hold jump to fall at 3 blocks per second for up to 3 seconds. It does not reduce fall damage.

A stronger flight modifier takes the place of a weaker one. You get the slots back, but not the ingredients. Elytra Flight replaces Double Jump and Slow Glide, and Creative Flight replaces Elytra Flight.

Embossing spends a spare part to give a finished tool that part material's traits without changing its stats. It costs no modifier slot, and a tool takes 1 embossment.

The Modifier Worktable works on modifiers a tool already has. A wet sponge takes 1 level off a modifier and returns the slots that level held, a compass moves a modifier up or down the list, and you can hide or show modifier visuals.

By default a Forgeweave tool cannot be enchanted at the enchanting table or with a book at the anvil. A server option turns that on.

![Modifiers](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/modifiers.jpg)

### ![Tools and armor level up with use](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-leveling.png)

Every tool and armor piece earns experience by doing its job: breaking blocks, killing mobs, landing shots, or keeping damage off you. Each level grants 1 modifier slot and nothing else.

The first level costs 500 experience and so does the second. After that each level costs twice the one before: 1000, 2000, 4000. There is no level cap by default. The 5 area tools (hammer, excavator, lumberaxe, scythe and vein hammer) cost 9 times as much, so their first level is 4500.

A level-up plays a chime, prints a line in chat, and gives the tool a named rank on its tooltip. The ranks for levels 0 to 11 run from "Like new" through Clumsy, Comfortable, Accustomed, Adept, Expert, Master, Grandmaster, Heroic, Legendary and Godlike to "Awesome".


### ![A multiblock smeltery](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-smeltery.png)

![The 4 smeltery tiers](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/smeltery-tiers.png)

![The 4 tiers in the game](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/smeltery-tiers.jpg)

Build the smeltery from grout and seared bricks, then melt, alloy and cast. Casting tables, casting basins, faucets and channels move the metal, and casts come as reusable gold casts or single-use clay casts. The mod ships 43 alloy recipes, 5 fuels and 195 fluids. 11 of the alloys need another mod's metals.

The core in the wall decides how much metal an ore gives. There are 4 cores, and each one after the first is made by pouring fluid over the one before:

| Core | Ingots per ore | How you get it |
|---|---|---|
| Standard | 1.5 | Crafted from 8 seared bricks |
| Nether | 2 | Half a bucket of blazing blood over a Standard Core |
| End | 2.5 | 1 bucket of molten dragon breath over a Nether Core |
| Deep | 3 | 2 buckets of deep blood over an End Core |

Mobs that walk into a smeltery melt. 7 recipes cover them, and deep blood comes from a warden.

The Seared Furnace and the Seared Reservoir are separate multiblocks with their own controllers. The Energized Tank heats a smeltery with Forge Energy instead of burning fuel, and its overdrive button doubles both the melting speed and the energy cost.

Seared blocks come in 25 patterns for walls and floors, including bricks, tiles, herringbone, honeycomb, runes and a pillar. 12 of them also have stairs and a slab. A stonecutter cuts any pattern into any other, except seared cobblestone, and cracked bricks can't be cut back.

Clear glass comes as blocks and panes, plain or in 16 colors.

![Smeltery](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/smeltery.jpg)

### ![Casters](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-casters.png)

A Seared Caster goes in the wall of a smeltery, a Seared Furnace or a Seared Reservoir. Items go in by hand, hopper or pipe, and it melts and casts them with every cast built in. An Alloy Caster takes up to 3 metals, mixes them and casts the alloy. A Caster Hub in the same wall is one door for all of them: put your items in there and it finds a Caster that can cast them.

Applied Energistics 2 can order from the Casters, and on Minecraft 1.21.1 and 26.1.2 so can Refined Storage and Super Cool Calculator. See Integrations below.

### ![Modular armor](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-armor.png)

Armor is built the way tools are, from parts. There are 8 pieces: a light helmet, chestplate, leggings and boots, and a heavy version of each. Each part has its own job:

| Part | What it gives |
|---|---|
| Plating | Armor and durability. Its shape decides which piece you get |
| Maille | Toughness and knockback resistance |
| Large plate, heavy pieces only | The extra 40% of armor |

A light piece is plating and maille, built at the Tool Station. A heavy piece adds a large plate and is built only at the Tool Forge. Made of one material, it has 1.4 times the armor of the light piece. Heavy armor slows you by 3% to 8% per piece (19% for the set).

You can mix materials. A maille or large plate that is better than the plating counts in full, and a worse one takes away only 25% of the difference. For example, a light set of all iron has 15 armor and no toughness. Swap the maille for cobalt and it has 15 armor and 8 toughness.

Every part also gives its material's traits. The same trait on two parts counts once. Each piece has its own modifier slots.

Each worn piece levels on its own, from the damage it kept off you.

![Armor](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/armor.jpg)

### ![Forgeweave's own ores and alloys](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-trackb-ores.png)

Forgeweave adds 11 ores and 18 alloys that need no other mod. The ores generate in all 3 dimensions:

- Nether: fulmenite, murkiron and warspar.
- End, outer islands only: duskspar, nightshale, hollowstone and voidglass.
- Overworld: hardcinder, voltcinder and resonite in deepslate, and starfall stone in surface stone.

3 of them name mining levels above what a netherite tool reaches: hardcinder, then warspar, then resonite. Fulmenite ore is unstable and can explode.

The Nether also has cobalt and ardite, plus brimspar, which is a smeltery fuel. Slime islands generate too, with magma slime islands in the Nether.

![Forgeweave ores](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/trackb-ores.jpg)

### ![Materials for more than 35 mods](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-mod-materials.png)

178 materials appear when the mod that owns them is installed, with no setup. If the mod is missing, its materials do not load. The roster covers Allthemodium, Mekanism, Draconic Evolution, Mystical Agriculture, Twilight Forest, Ice and Fire, L_Ender's Cataclysm, EnderIO, AE2, Avaritia, ProjectE and more. The full list is under Integrations below.

![Mod materials](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/mod-materials.jpg)

### ![Deep compat with 5 mods](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-deep-compat.png)

With Mekanism, Draconic Evolution, Apotheosis, Create or Occultism installed, Forgeweave gear takes part in that mod's own systems: Mekanism modules, Draconic fusion crafting and modules, Apotheosis gem sockets and affixes, Create goggles, and Occultism rituals. Each one has its own section under Integrations.

![Deep compat](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/deep-compat.jpg)

### ![Tool Planner](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-tool-planner.png)

The Tool Planner shows any tool, weapon or armor piece in any mix of materials before you spend a single ingot, with its stats, its traits and what it looks like. It plans modifiers too. Each one shows the slots its next level takes, and the preview and the stats include what you add. You can save a build, export it as a code and import someone else's.

"Make blueprint" puts a plan on 1 paper. Hold the blueprint when you open a Tool Station, and one click loads the parts from your inventory. Once the tool is built, the station lists the modifiers still missing and what they cost. The blueprint is not used up, so you can keep it in a chest or hand it to another player.

### ![Drying Rack and gadgets](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-gadgets.png)

The Drying Rack turns raw meat into jerky and cooked meat into leather, with no power and no fuel. There are 10 kinds of jerky. Stone Torches, Stone Ladders, Wooden Rails, Punji Sticks and a refillable plate of Mom's Spaghetti come with it.

Slime Channels carry items, mobs and players along floors, walls and ceilings. They come in 6 colors, and a redstone signal stops them. 1 congealed slime smelts into 3.

### ![Guide book and Ponder scenes](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-guide-book.png)

New players get the guide book "Materials and You" the first time they join. It has 10 sections: intro, tools, materials, casting, smeltery, alloys, modifiers, armor, leveling and gadgets.

The index has a button for the list of traits. Each trait page says whether the trait works on tools, armor or both, and which materials give it. A material's page lists its numbers for each kind of part, including the durability and armor of all 4 platings.

Forgeweave also ships 11 Ponder scenes: the smeltery, smeltery sizes, casting with faucet and channel, armor assembly, the Seared Furnace, the Seared Reservoir, the 4 core tiers, the Energized Tank, the Seared Caster, the Alloy Caster and the Caster Hub.

![Guide book](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/guide-book.jpg)

### ![2 art sets](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-art-sets.png)

The default look is Forged, new original 16x16 art. The pack "Forgeweave Legacy Art" is built in and off by default. Turn it on in the resource pack screen to switch 215 textures to the Legacy look.

![Art sets](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/art-sets.jpg)

### ![Server options](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-config.png)

Server settings live in 4 files under `config/forgeweave/`: general, content, compat and worldgen.

- 24 compat toggles switch integrations on or off. Turning one off never deletes anything: gear keeps what it carries and it works again when the toggle comes back.
- Content toggles switch off whole families, such as melee weapons, ranged weapons, armor, the smeltery, modifiers or tool leveling.
- Worldgen options set whether cobalt, ardite, Forgeweave's ores and slime islands generate, and how often.

Players get client options too, including extra tooltips, the held bow pose and whether trait feedback shows.


### ![Addon API, datapacks and KubeJS](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/feature-addon-api.png)

Materials are datapack JSON, so adding one needs no code and no art. Forgeweave reads 12 datapack registries, and a datapack can define new traits by naming one of the mod's built-in behaviors and supplying its numbers. KubeJS startup scripts can register traits through the `ForgeweaveEvents.traits` event. Other mods can build against the public API in `dev.gkissel.forgeweave.api` to add tools, parts, traits and modifiers.

Through the same API another mod can run the smeltery, the Casters and the stations without a player, so a villager or a machine can melt, cast, build, repair and add modifiers. The guide is in [docs/addons.md](https://github.com/gkissel/forgeweave/blob/master/docs/addons.md).


## ![Integrations](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/section-integrations.png)

Every integration is optional. Forgeweave runs with none of them installed.

### ![JEI](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-jei.png)

17 recipe categories: part crafting, tool assembly, large tool assembly, tool repair, modifier application, the Modifier Worktable, embossing, melting, entity melting, alloying, casting table, casting basin, Seared Caster, Alloy Caster, smeltery fuel, core transform and drying.

![JEI](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/jei.jpg)

### ![EMI](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-emi.png)

Forgeweave has its own EMI plugin. Every recipe category and the station fill buttons work in EMI, with or without JEI installed.

### ![Ponder](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-ponder.png)

Ponder and Flywheel are bundled in the Forgeweave jar, so the 11 scenes work without a separate download.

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

The Goggles modifier mounts Create's goggles on a helmet at no modifier slot cost. Forgeweave also adds 60 mixing, crushing and pressing recipes, and 4 materials: zinc, brass, andesite alloy and rose quartz.

![Create](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/create.jpg)

### ![Mekanism](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-mekanism.png)

Gear with an atomic matter alloy part is a Mekanism module container: the Modification Station installs MekaTool and MekaSuit modules into it. Atomic matter alloy is made in the Antiprotonic Nucleosynthesizer. The Rayward armor modifier blocks 25% of radiation per level, so 4 levels stop it. Forgeweave adds 66 Mekanism ore processing recipes and 12 Mekanism materials.

![Mekanism](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/mekanism.jpg)

### ![Draconic Evolution](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-draconic-evolution.png)

Fusion crafting upgrades a tool made of a Draconic core material, through the draconium, wyvern, draconic and chaotic tiers. Gear made of one of the 4 welds (duskweld, emberweld, starweld, voidweld) hosts Draconic modules. Chaotic tier hits damage the Chaos Guardian's crystals. 10 materials in total.

### ![Occultism](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-occultism.png)

A ritual binds a spirit into a finished tool and grants a modifier without spending reagents. 4 spirits answer: foliot, djinni, afrit and marid. The modifier still costs its modifier slots. Occultism's crusher spirits also grind Forgeweave ores. 3 materials: iesnium, spirit attuned gem and dragonyst.

![Occultism](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/occultism.jpg)

### ![Mystical Agriculture](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-mystical-agriculture.png)

12 resource crops for Forgeweave's ores and brimspar, and 9 essence materials. Gear with an essence metal part takes Mystical Agriculture augments at that mod's own table. Augment slots are separate from modifier slots. Essence gear has 1 augment slot, or 2 from awakened supremium upward.

![Mystical Agriculture](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/publish/screens/mystical-agriculture.jpg)

### ![Immersive Engineering and EnderIO](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-immersive-engineering-enderio.png)

Processing recipes for Forgeweave metals: 60 for Immersive Engineering's arc furnace, crusher and press, and 15 for EnderIO's alloy smelter and SAG mill. EnderIO also gets 8 alloy materials.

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

Forgeweave weapons come with movesets for both mods, in 27 weapon attribute files and 36 capability files.

### ![Applied Energistics 2](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-ae2.png)

All five Minecraft versions. On 26.2, 26.3 and 26.4.1 Applied Energistics 2 itself is still an alpha.

A Pattern Provider can order from a Seared Caster or an Alloy Caster, or from all of them through a Caster Hub, and the Caster picks the cast and the alloy that make the pattern's result. How to set it up is in [docs/autocrafting.md](https://github.com/gkissel/forgeweave/blob/master/docs/autocrafting.md). AE2's materials are here too.

### ![Refined Storage](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-refined-storage.png)

Minecraft 1.21.1 and 26.1.2.

An Autocrafter can order from a Seared Caster or an Alloy Caster, or from all of them through a Caster Hub. The Caster finds the cast and the alloy in the Autocrafter's patterns. The setup is in [docs/autocrafting.md](https://github.com/gkissel/forgeweave/blob/master/docs/autocrafting.md). Refined Storage's materials are here too.

### ![Super Cool Calculator](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-super-cool-calculator.png)

Minecraft 1.21.1 and 26.1.2.

A Processing Calculator can order from a Seared Caster or an Alloy Caster, or from all of them through a Caster Hub. The setup is in [docs/super-cool-calculator.md](https://github.com/gkissel/forgeweave/blob/master/docs/super-cool-calculator.md). Its Stellar Steel, Neutronium, Dark Matter and Star Shards make tool parts.

### ![CC:Tweaked](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-cc-tweaked.png)

With CC:Tweaked installed, computers and turtles can move items and fluids through the smeltery, casting blocks, tanks and chests. They can also read a smeltery's fuel, fluids and melting progress, and start a faucet. The methods and a Lua example are in [docs/computercraft.md](https://github.com/gkissel/forgeweave/blob/master/docs/computercraft.md).

### ![Material presets](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/integration-material-presets.png)

These 22 mods get materials and nothing else: Excessive Utilities, Extra Utilities: Reutilized, Twilight Forest, Ice and Fire, Neo Vitae, Thaumaturge, Silent Gear, Just Dire Things, Actually Additions, Extreme Reactors, Avaritia, ProjectE, Psi, The Aether, L_Ender's Cataclysm, Born in Chaos, Caverns & Chasms, PneumaticCraft, Forbidden and Arcanus, Industrial Foregoing, Modern Industrialization and Eternal Ores.

These materials are on Minecraft 1.21.1 only, because their mods are not out for the other versions:

- Excessive Utilities (7): enchanted metal, demon metal, evil infused iron, unstable, bedrockium, magical wood and moon stone.
- Extra Utilities: Reutilized (4): enchanted metal, demon metal, evil infused iron and experience.
- L_Ender's Cataclysm (7): ancient metal, black steel, witherite, lacrima, koboleton bone, ignitium and cursium.
- Born in Chaos (3): dark metal, monster skin and spiny shell.
- Caverns & Chasms (2): necromium and sanguine.


## ![What you need](https://raw.githubusercontent.com/gkissel/forgeweave/master/docs/launch/modpage/assets/section-requirements.png)

| | |
|---|---|
| Minecraft 1.21.1 | NeoForge 21.1.248 or newer, Java 21 |
| Minecraft 26.1.2 | NeoForge 26.1.2.124 or newer, Java 25 |
| Minecraft 26.2 | NeoForge 26.2.0.93 or newer, Java 25 |
| Minecraft 26.3 | NeoForge 26.3.0.99 or newer, Java 25 |
| Minecraft 26.4.1 | NeoForge 26.4.1.5-beta or newer, Java 25 |
| Required mods | None |
| Bundled | Ponder and Flywheel |
| Optional | Every mod under Integrations |
| Install on | Client and server |
| License | MIT |
| Source | https://github.com/gkissel/forgeweave |
