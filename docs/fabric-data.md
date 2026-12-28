# Data and assets on Fabric

Both loaders use one set of files: `src/main/resources` and `src/generated/resources`. They are in NeoForge's form, and `./gradlew runData` generates the second one as before. When the Fabric module builds, the task `:fabric:convertResources` writes the Fabric form of the roughly 11,600 files that need one into `fabric/build`. Nothing it writes is committed, so there is no second copy to keep in step and `runData` is the only generator to rerun.

The converter is `FabricResources` in `fabric/src/convert`. It stops the build on any `neoforge:` name it has no Fabric form for.

## What changes on the way

| NeoForge | Fabric |
| --- | --- |
| `neoforge:conditions`, with the kind in `type` | `fabric:load_conditions`, with the kind in `condition` |
| `neoforge:or`, `neoforge:not` | `fabric:or`, `fabric:not` |
| `neoforge:mod_loaded` | `fabric:all_mods_loaded` |
| `neoforge:item_exists` | `forgeweave:item_exists` |
| `neoforge:tag_empty` | `forgeweave:tag_empty` |
| `forgeweave:common_tag_filled`, `compat_toggle` | The same id and fields, registered by `ForgeweaveFabricConditions` |
| `neoforge:compound`, `difference` and `components` ingredients, with the kind in `type` | `forgeweave:any`, `fabric:difference` and `fabric:components`, with the kind in `fabric:type`. A strict `components` one is `forgeweave:exact` |
| `neoforge:overlays` in `pack.mcmeta` | `fabric:overlays` |
| `data/forgeweave/neoforge/biome_modifier/` | `data/forgeweave/fabric/biome_modifier/`, with `fabric:add_features` |
| `neoforge:fluid_container` item models | Vanilla's bucket model with `forgeweave:masked_fluid` over it |
| `render_type` in a block model | `assets/forgeweave/fabric_block_layers.json`, one list of blocks for each layer, which `BlockLayers` reads |

The converter also writes the fluid tag `forgeweave:ingot_metals`: each fluid that a casting recipe pours into an ingot cast at 144 mB, except clay and dirt, which make bricks there. `docs/fabric-port.md` says what the tag is for.

`forgeweave:any` takes what any of its children take, like `fabric:any`. The smeltery reads the children to list melting forms, and Fabric's own type does not hand them out.

`fabric:tags_populated` cannot replace `tag_empty`. It passes as soon as a tag has a file, and we ship files for tags whose entries are all optional. The game also refuses to say what a tag holds while recipes load, so a small mixin (`TagLoaderMixin`) remembers which item tags the reload filled.

Fabric API on 1.21.1 changes biomes from code only, once, when the mod starts. `ForgeweaveFabricBiomes` reads the converted `biome_modifier` files out of the jar and hands them over. Their load conditions are asked when the biomes are built.

Some files have no Fabric form and stay out of the Fabric jar:

- The four loot modifiers. `ForgeweaveFabricLoot` adds the same tables with Fabric API's loot event, and a test keeps the two lists the same.
- NeoForge's fluid temperature map. The Fabric stand-in for it is code.
- `datapacks/`. They hold NeoForge data maps, for Powah and Apotheosis. Powah has a Fabric build, so there our molten metals are no heat source for it.
- NeoForge's own metadata in `META-INF`, and the KubeJS plugin list. KubeJS has no Fabric build for 1.21.1.

## Why the conditions are not in every file twice

Each loader ignores the other's key, so the conditional files could carry both. On 26.4.1, where this was measured, that would have cost 250 KB in the jar and about 20 ms at startup. We still convert, for two reasons. Ingredients, biome modifiers and bucket models need a separate Fabric file anyway, because one field cannot hold both forms. And two hand-edited copies of each condition would drift apart.

## Tags

Fabric API defines every `c:` tag NeoForge does, but for two empty ones, and holds the same vanilla items in them. It also has some 30 tags of its own, such as `c:concrete`, and older plural names such as `c:tools/bows`. None of our files or code reads those. NeoForge calls slime balls `c:slimeballs` and Fabric API `c:slime_balls`; on Fabric our files fill both.

## Checks

- `FabricResourcesTest` reads the conditions of every file in both forms, with a reader for each loader that shares no code with the converter, and compares the answers.
- `scripts/compat/loaders/run_loaders.sh` boots a server of each loader and compares what they loaded. `scripts/compat/README.md` describes it.

## Partner mods on Fabric 1.21.1

Checked on 2026-12-28, by starting a Fabric server with every partner found on Modrinth and listing the materials that loaded.

| Waits for | Materials | On Fabric 1.21.1 |
| --- | --- | --- |
| Nothing | 84 | Load |
| A partner | 173 at most | 31 open |

- The 31 are aluminium, ambrosium, blazing crystal, brass, bronze, ebony psimetal, electrum, elementarium palladium, energised steel, gravitite, invar, iridium, ivory psimetal, lead, nickel, niotic crystal, nitro crystal, osmium, platinum, psigem, psimetal, quartz enriched iron, silicon, silver, spirited crystal, tin, titanium, tungsten, uraninite, zanite and zinc.
- The mods were The Aether 1.5.11, Galosphere 1.5.4, Psi 111, Powah 5.1.0 (Refabricated), Tech Reborn 5.11.19, Energized Power 3.0.17, Mythic Metals 0.24.6 and Refined Storage 2.0.14.
- Applied Energistics 2, Create, Modern Industrialization, Botania, Occultism, Re:Avaritia, Silent Gear and L_Ender's Cataclysm have no Fabric build for 1.21.1 on Modrinth. The files for them stay in the jar behind their conditions, which reject a file without a log line.
- Refined Storage's own link to our casters, which hands an Autocrafter's pattern to a caster, is not in the Fabric build.
- JEI, EMI, Jade, WTHIT and CC: Tweaked have Fabric builds, and our plugins for them are in the jar.
