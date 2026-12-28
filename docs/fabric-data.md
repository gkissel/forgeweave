# Data and assets on Fabric

Both loaders use one set of files: `src/main/resources` and `src/generated/resources`. They are in NeoForge's form, and `./gradlew runData` generates the second one as before. When the Fabric module builds, the task `:fabric:convertResources` writes the Fabric form of the roughly 10,400 files that need one into `fabric/build`. Nothing it writes is committed, so there is no second copy to keep in step and `runData` is the only generator to rerun.

The converter is `FabricResources` in `fabric/src/convert`. It stops the build on any `neoforge:` name it has no Fabric form for.

## What changes on the way

| NeoForge | Fabric |
| --- | --- |
| `neoforge:conditions`, with the kind in `type` | `fabric:load_conditions`, with the kind in `condition` |
| `neoforge:or`, `neoforge:not` | `fabric:or`, `fabric:not` |
| `neoforge:mod_loaded` | `fabric:all_mods_loaded` |
| `neoforge:registered` | `fabric:registry_contains` |
| `neoforge:tag_empty` | `forgeweave:tag_empty` |
| `forgeweave:item_registered`, `common_tag_filled`, `compat_toggle` | The same id and fields, registered by `ForgeweaveFabricConditions` |
| `neoforge:compound`, `difference` and `components` ingredients | `forgeweave:any`, `fabric:difference`, `fabric:components` |
| `neoforge:overlays` in `pack.mcmeta` | `fabric:overlays` |
| `data/forgeweave/neoforge/biome_modifier/` | `data/forgeweave/fabric/biome_modifier/`, with `fabric:add_features` |
| `neoforge:fluid_container` item models | Vanilla's bucket model with `forgeweave:masked_fluid` over it |
| `type` in a blockstate, for our own model types | `fabric:type` |

The converter also writes the fluid tag `forgeweave:ingot_metals`: each fluid that a casting recipe pours into an ingot cast at 144 mB, except clay and dirt, which make bricks there. `docs/fabric-port.md` says what the tag is for.

`forgeweave:any` takes what any of its children take, like `fabric:any`. The smeltery reads the children to list melting forms, and Fabric's own type does not hand them out.

`fabric:tags_populated` cannot replace `tag_empty`. It passes as soon as a tag has a file, and we ship files for tags whose entries are all optional. The game also refuses to say what a tag holds while recipes load, so a small mixin (`MappedRegistryMixin`) remembers which item tags the reload filled.

Some files have no Fabric form and stay out of the Fabric jar:

- The four loot modifiers. `ForgeweaveFabricLoot` adds the same tables with Fabric API's loot event, and a test keeps the two lists the same.
- NeoForge's fluid temperature map. The Fabric stand-in for it is code.
- `datapacks/`, for Mekanism, Powah and Apotheosis, which have no Fabric build for 26.4.1.
- NeoForge's own metadata in `META-INF`, and the KubeJS and WTHIT plugin lists. The Fabric mod does not have those plugin classes.

## Why the conditions are not in every file twice

Each loader ignores the other's key, so all 10,114 conditional files could carry both. Measured on 2026-12-27:

| | One key | Both keys |
| --- | --- | --- |
| The conditional files, zipped | 4,342 KB | 4,593 KB |
| Reading and parsing them, warm | 110 to 116 ms | 127 to 148 ms |

That is 250 KB in a 34 MB jar and about 20 ms, which nobody would notice. We still convert, for two reasons. Ingredients, biome modifiers and bucket models need a separate Fabric file anyway, because one field cannot hold both forms. And two hand-edited copies of each condition would drift apart.

## Tags

NeoForge and Fabric API define the same `c:` tags, except `c:lighter_than_air`, a fluid tag only NeoForge has. A few tags hold other vanilla items on each side: `c:ice`, `c:flowers`, `c:flowers/small`, `c:natural_logs` and `c:natural_logs/overworld`. None of our files or code reads any of them.

## Checks

- `FabricResourcesTest` reads the conditions of every file in both forms, with a reader for each loader that shares no code with the converter, and compares the answers.
- `BucketModelClientGameTest` draws the bucket model in a real client.
- `scripts/compat/loaders/run_loaders.sh` boots a server of each loader and compares what they loaded. `scripts/compat/README.md` describes it.

## Partner mods on Fabric 26.4.1

Checked on 2026-12-27, on Modrinth and in the jars' own data.

| Waits for | Materials | On Fabric 26.4.1 |
| --- | --- | --- |
| Nothing | 84 | Load |
| Any mod that fills the metal's `c:` tag | 19 | 15 open with Tech Reborn 6.3.0, and tin also with Energized Power 3.0.17 |
| A specific partner | 129 | 2 open with Re:Avaritia 1.4.6: `crystal_matrix` and `infinity` |

- Tech Reborn's 15 are aluminium, brass, bronze, electrum, invar, iridium, lead, nickel, platinum, silver, tin, titanium, tungsten, uranium and zinc. For uranium it fills the raw material tag and ships no `c:ingots/uranium`.
- Tech Reborn and Re:Avaritia are listed for 26.4. Their own metadata accepts 26.4.1.
- `cosmic_neutronium` waits for `avaritia:neutronium_ingot`, the id AvaritiaNeo uses on 1.21.1. Re:Avaritia calls it `avaritia:neutron_ingot`, on both loaders. Once #1653 reaches this branch the material opens with Re:Avaritia too, which makes 3 of the 129.
- Re:Avaritia's NeoForge file for 26.4 refuses to load on 26.4.1, so on this version only the Fabric one can be used.
- No other partner on Modrinth that a material, recipe or compat class names has a Fabric build for 26.4 or 26.4.1. Just Dire Things, ProjectE and Twilight Forest are not on Modrinth, and the study in #1492 counted no Fabric 26.4.1 build among them. The files for all of these stay in the jar behind their conditions, which reject a file without a log line.
- JEI, Jade and CC: Tweaked have Fabric builds for 26.4.1, and our plugins for them are in the Fabric build. WTHIT has one too, but our WTHIT plugin is off on 26.4.1 on both loaders.
