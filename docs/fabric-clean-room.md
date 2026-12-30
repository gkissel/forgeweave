# Clean-room spec for four Fabric files

All eight files this page names, the four below and the four at its end, were written again from it on 2026-12-28, by someone who had read neither NeoForge's source nor the files they replaced.

On this branch the page is history. `ICondition`, `ForgeweaveFabricLoot` and the converter came over from `fabric/26.4.1` after the rewrite and were changed for 1.21.1. `MaskedFluidItemModel` is another class here, because item models work differently, and its writer did not open NeoForge's source for it either.

## What was read of NeoForge

- The gameplay events and item methods (`docs/fabric-hooks.md`) were first written for 26.4.1. Their writer had unpacked NeoForge 26.4.1's sources jar and printed the doc comments and method signatures of its event classes, and read the signatures of its extension interfaces from the compiled jar. They read no method bodies and no patches.
- The port to 1.21.1 opened no NeoForge source. The stand-ins that are new here were written from our own call sites, vanilla's code and Fabric API. How NeoForge 21.1.248 behaves was measured with the tests in `HookParityGameTests`.

## The four files

Four files in the Fabric module were written by someone who had read NeoForge's source: its load condition classes, its "add table" loot modifier and its fluid container item model. NeoForge is LGPL and Forgeweave is MIT, so someone who has not read that source writes them again from this page.

| File, under `fabric/src/main/java/dev/gkissel/forgeweave/fabric/` | Job |
| --- | --- |
| `data/ICondition.java` | The interface our three condition classes implement |
| `data/ForgeweaveFabricConditions.java` | Registers the four `forgeweave:` load conditions |
| `data/ForgeweaveFabricLoot.java` | Adds our loot to four vanilla tables |
| `client/model/MaskedFluidItemModel.java` | Draws the fluid in our buckets |

## Rules for the writer

- Do not open NeoForge's source, a decompiled NeoForge jar, or the current or past versions of these four files. Delete them before you start, and do not look at `git log -p`.
- You may read this page, our own code that calls these files, Minecraft's own classes, and Fabric API's source and documentation (Apache-2.0).
- The names listed here are fixed, because other files of ours use them. The rest of the structure is yours.
- When this page and a test disagree, the test decides. When this page is silent, choose what is simplest and say so in the commit.

## `ICondition`

Three classes in `src/main/java` are compiled for both loaders: `ItemRegisteredCondition`, `CommonTagCondition` and `ForgeweaveConfigCondition`. The Fabric build replaces the NeoForge type name in their imports with this one (`fabric/shared/types.txt`), so the interface must fit them as they are.

What the callers use:

- A method `test` that takes an `IContext` and returns a boolean. True means the file loads.
- A method `codec` that returns the `MapCodec` of the condition's own class.
- A nested type `IContext` with two constants, `EMPTY` and `TAGS_INVALID`. Our conditions never read the context, and the GameTests only pass these constants in. On Fabric the two can be the same object.

An `ICondition` must also be a Fabric `ResourceCondition`, so that Fabric API can run it. When Fabric asks for the answer, it gets the answer of `test`. When Fabric asks for the condition's type, it gets the type that `ForgeweaveFabricConditions` registered for that condition's codec.

## `ForgeweaveFabricConditions`

`ForgeweaveFabric` calls the static method `register()` once at startup, before any datapack loads. Afterwards Fabric API knows these four condition types. In a data file they sit in the `fabric:load_conditions` list, and the field `condition` holds the id.

| Id | Other fields | Passes when |
| --- | --- | --- |
| `forgeweave:item_registered` | `value`: an item id | An item with that id exists |
| `forgeweave:common_tag_filled` | `tags`: a list of item tag ids, at least one | An installed mod puts an existing item in any of the tags |
| `forgeweave:compat_toggle` | `toggle`: the name of a config option | The option is on |
| `forgeweave:tag_empty` | `tag`: an item tag id | The tag has no items, or does not exist |

The first three exist already as shared classes, each with a `CODEC` constant that reads the fields above. Only `tag_empty` needs code here.

`tag_empty` runs while recipes and advancements load. At that point the game has read the tag files but has not filled the tags, and asking a tag for its items throws an exception. `PendingItemTags.isEmpty(id)` gives the right answer at that time. Fabric's `fabric:tags_populated` is not a substitute: it counts a tag that has a file and no items as populated, and we ship such files.

A condition that is asked for its type before `register()` ran is a programming error and should fail with a clear message.

## `ForgeweaveFabricLoot`

`ForgeweaveFabric` calls the static method `register()` once at startup. Afterwards these vanilla tables also give what our table gives:

| Vanilla table | Our table |
| --- | --- |
| `minecraft:chests/desert_pyramid` | `forgeweave:chests/hard_spaghetti` |
| `minecraft:chests/jungle_temple` | `forgeweave:chests/hard_spaghetti` |
| `minecraft:chests/stronghold_crossing` | `forgeweave:chests/hard_spaghetti` |
| `minecraft:entities/wither_skeleton` | `forgeweave:inject/wither_skeleton` |

- Each time the vanilla table is rolled, our table is rolled once, in addition to everything the vanilla table gives.
- Our own table holds the chances and conditions, so nothing about them belongs here.
- It applies whichever pack supplies the vanilla table, including a datapack that replaces it.
- No other table changes.

Fabric API's `LootTableEvents` is the way in. The class keeps the pairs in a package-private static map named `ADDED`, from the vanilla table's `ResourceKey<LootTable>` to ours, because `ForgeweaveFabricLootTest` compares it with the files in `src/main/resources/data/forgeweave/loot_modifiers`.

## `MaskedFluidItemModel`

An item model type with the id `forgeweave:masked_fluid`. It draws one flat layer of an item: a fluid's texture, in the shape of a mask image.

```json
{
  "type": "forgeweave:masked_fluid",
  "fluid": "forgeweave:molten_iron",
  "mask": "forgeweave:item/mask/bucket_fluid"
}
```

- `fluid`: the id of a registered fluid. Required.
- `mask`: a texture on the item atlas, named as in any item model. Required.

`FabricResources` writes this into the 180 bucket item files as the second model of a `minecraft:composite`. The first is vanilla's `minecraft:item/bucket`.

What it must do:

- Draw the fluid's still texture wherever the mask pixel is not fully transparent, and nothing elsewhere. The mask's own color is never seen. Texture pixels line up with the item's 16 by 16 grid, so the fluid pixel at a position is the one the still texture has there.
- Multiply the texture by the fluid's tint. The still texture and the tint both come from the fluid model registered for that fluid. Without a tint, the texture keeps its own colors. Our fluids all have a constant tint, so no world or position is needed.
- Animate when the still texture is animated.
- Show the layer in front of the bucket from both sides, with no flicker against the bucket's own surface at any distance.
- Use the same position, size and rotation as vanilla's flat items (`minecraft:item/generated`) in the inventory, in a hand, on the ground and in an item frame.
- Draw the enchantment glint when the stack has one, as vanilla items do.
- Give the fluid's texture for item particles, never the white mask.
- Work for any mask the item atlas holds, not only the bucket's.

Fluid models may not be ready while item models are being baked. A model that reads them too early draws the missing texture, so check that case after pressing F3+T as well.

Take two details from pictures of the NeoForge build, not from this page: how opaque the fluid looks, and how bright a molten bucket looks in the dark. `scripts/screenshots-headless.sh` makes such pictures. If Fabric cannot match one of them simply, write the difference under "Decisions players would notice" in `docs/fabric-port.md`.

Other files use two names: the constant `ID`, and the `MapCodec` constant `Unbaked.MAP_CODEC`. `ForgeweaveFabricClient` registers the codec under the id.

## What must pass

| Check | Covers |
| --- | --- |
| `./gradlew :fabric:build` | Everything compiles with the shared sources, and `ForgeweaveFabricLootTest` and `FabricResourcesTest` pass |
| `./gradlew runFabricGameTest` | The shared GameTests, with the ones that ask our conditions directly |
| `scripts/compat/loaders/run_loaders.sh <neoforge jar> <fabric jar>` | All four conditions and the four loot tables, on real servers. It must end with 0 problems and no new line in `differences.txt` |
| `scripts/fabric-client-headless.sh` | `BucketModelClientGameTest` leaves `buckets.png`: the masked lava bucket matches vanilla's inside the opening, molten iron is dark red and blazing blood is yellow |

The server check has numbers to compare with. With Forgeweave alone, both servers load 85 materials, 3,667 casting recipes, 928 recipes and 945 advancements. With every partner item present, they load 258 materials and 12,365 casting recipes. With the content toggles off, 905 advancements load.

## Other files by the same writer

These were also written after reading NeoForge's source. They do not stand in for a NeoForge class. Whoever decides on the four files above should decide on these too.

- `FabricResources` in `fabric/src/convert` and its test: they translate NeoForge's documented JSON fields to Fabric's, as the table in `docs/fabric-data.md` lists.
- `PendingItemTags` and `MappedRegistryMixin`: when the game prepares a tag reload, they note which item tags got at least one item.
