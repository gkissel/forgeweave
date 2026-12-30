# The Fabric port

The integration branch is `fabric/26.4.1`, cut from `mc/26.4.1`. It targets Minecraft 26.4.1 on Java 25. The study behind it is issue #1492.

## Module layout

| Path | What it is |
| --- | --- |
| `src/` | The mod, as before. The root project builds it for NeoForge. |
| `fabric/` | The Fabric module, built with Loom. Holds only what Fabric needs extra. |
| `fabric/shared/sources.txt` | Which files under `src/main/java` are part of the Fabric mod. |
| `fabric/shared/types.txt` | Which class of ours stands in for each NeoForge class those files name. |
| `fabric/shared/calls.txt` | The few calls that need other words on Fabric, such as constructors NeoForge changed. |
| `fabric/shared/gametest-*.txt` | The same three lists for the GameTests. |
| `fabric/src/main/java/dev/gkissel/forgeweave/fabric/` | The stand-ins, the entry points and the Fabric API glue. |
| `fabric/src/main/java/dev/gkissel/forgeweave/`, outside `fabric/` | The few shared files that have a Fabric version of their own, at the path of the original. |
| `fabric/src/gametest/` | What the shared GameTests need on Fabric, tests for what only Fabric has, and the client tests that take pictures. |

There is one copy of every shared file, in `src/main/java`, and both loaders compile it.

### How a shared file compiles on Fabric

The task `:fabric:sharedSources` writes the listed files to `fabric/build/generated/sources/shared`. While it copies, it swaps each `net.neoforged` class name for the class `types.txt` gives it, and changes nothing else. Line numbers stay the same, so an error on line 40 of the generated file is line 40 of the file under `src/main/java`. Edit that one, never the generated copy.

A NeoForge class with no row in `types.txt` fails to compile. That is on purpose: new NeoForge use in shared code shows up in the Fabric build.

The study proposed interfaces with one implementation per loader instead. About 200 files outside the integrations name a NeoForge type, and `FluidStack` alone is in 45. Putting interfaces between them would have edited all of those files, wrapped values on NeoForge's hot paths, and made every later merge from the other version branches conflict. With the name swap the NeoForge build compiles exactly the files it compiled before, so it cannot change behavior, speed, ids or saves.

The cost is that a stand-in must behave the way the shared code expects. Each one is written from our own call sites and holds only the methods we call. NeoForge is LGPL, so nobody opens its source to write one.

### Events

There is one bus, `EventBus.INSTANCE`, for mod loading and for the game. Shared code adds its listeners the way it does on NeoForge. A Fabric callback or a mixin builds the event and calls `EventBus.INSTANCE.post(event)`, then reads the answers back from the event. `hasListeners(type)` says whether building it is worth the trouble.

### Starting up

`ModLoading` runs the shared mod constructor from Fabric's entry point, then registers what it collected and posts the lifecycle events in NeoForge's order. `ClientLoading` does the client's half. `Subscribers` lists the classes that carry `@EventBusSubscriber`.

An addon that registers tools, traits or modifiers from Java names a `Runnable` under the `forgeweave` entry point in its `fabric.mod.json`. It runs before the registration window closes, which is what depending on Forgeweave does on NeoForge. Event listeners belong there too: Fabric runs the `main` entry points in no fixed order, so a listener added in one may come before Forgeweave's own.

### Rules for the Fabric side

- A stand-in has the NeoForge class's simple name and lives below `dev.gkissel.forgeweave.fabric`, never in a `net.neoforged` package. Other mods look for those packages to find out which loader they are on.
- A method added to a game class goes in through an `inject-interface` line in `forgeweave.classtweaker`. The class also needs its name in `AddedMethodsMixin`, or in `AddedInterfaceMethodsMixin` when it is an interface, so that the method ends up in the class itself.
- Prefer Fabric API and vanilla inside a stand-in. Fabric API is the only dependency a player needs besides the loader.
- When a shared file is nothing but NeoForge wiring, leave it out of `sources.txt` and write the Fabric counterpart under `fabric/`.
- Edit a shared file only when neither of those works. The edit must leave NeoForge as it was.
- A mixin both loaders need goes in the root's `forgeweave.vanilla.mixins.json`, which both mods list. It may name the game's classes only.
- Mod id, registry ids and saved formats are the same on both loaders.

### Fluids and energy at the border with other mods

An ingot of molten metal is 144 mB inside the mod, as on NeoForge. Other Fabric mods count a ninth of a bucket (9,000 droplets) to an ingot, so `StorageAdapters` trades metals by the ingot: 144 mB of ours for 9,000 droplets of theirs. By volume, an ingot melted here would be worth almost 1.3 ingots in another mod's caster. Every other fluid crosses by volume, 1,000 mB to the bucket.

Which fluids are metals comes from the fluid tag `forgeweave:ingot_metals`. The Fabric build writes it from the casting recipes, and a pack can add to it. Our own buckets of molten metal hold 1,000 mB for the player and just under seven ingots for other mods (`MetalBuckets`). The smallest amount of metal that crosses is 2 mB.

Fabric API has no energy storage. Mods there share Team Reborn's Energy API (MIT), so the jar carries it and players download nothing. One unit of it is one FE.

### Moving in a fluid

NeoForge 26.4.1 lets players, mobs and dropped items move in our fluids as in water. The game alone moves players and mobs in any fluid but water as in lava, and lets items sink in it. Fabric API asks each fluid about that, and forbids sprinting in it unless the fluid says otherwise. `BaseFlowingFluid` answers as NeoForge does. `FluidMovementGameTests` compares every step with water on both loaders, and `play.py recast` measures sprinting and diving with a client's keys.

### The tier change

`TierSpread` hears of a new block state through `IBlockExtension.onBlockStateChange`. On Fabric the method is called `forgeweave$onBlockStateChange`, and `calls.txt` renames it. `AddedMethods` leaves it out of `Block`: a method in the class would win over the one in `TierSpread.Wearer`, and nothing would play.

### Attributes other mods read

`StoredAttributes` answers a read of a stack's attribute component with the numbers of our gear, but without its reach on entities. On NeoForge the game takes another way to the same numbers, which `ItemStackExtensionMixin` keeps as it was. On Fabric the game's own `ItemStack.forEachModifier` reads the component, so `ItemHooks.attributes` looks at what is really stored. `EquippedAttributesGameTests` equips a sword and a set on both loaders and finds each number once.

### The moving bricks

`IdleBricks` and `IdleModel` are shared. On Fabric, `ModelManagerMixin` stands in for `ModelEvent.ModifyBakingResult` and `TextureAtlasMixin` for `TextureAtlasStitchedEvent`. `DelegateBlockStateModel` wraps a block's model and hears where the block is, from which the strip is picked. `play.py bricks` films the same wall on both loaders. Fabric runs fewer strips, 124 against 139, because its renderer never asks for faces nobody can see. The same pixels move.

### Packages and who owns them

| Package | Contents | Branch |
| --- | --- | --- |
| `fabric.event` | Stand-ins for the gameplay events. The bus itself (`IEventBus`, `EventBus`, `EventPriority`, `Event`, `ICancellableEvent`, `NeoForge`) is there already | `fabric/hooks` |
| `fabric.item` | Stack-aware item and block methods, item abilities | `fabric/hooks` |
| `fabric.mixin`, `forgeweave.mixins.json` | Mixins | `fabric/hooks` |
| Resources in `fabric/build.gradle` and `fabric/src/main/resources`, except `fabric.mod.json` | Shared assets and data, load conditions, models | `fabric/data` |
| `fabric.data` | Load conditions and loot | `fabric/data` |
| `forgeweave.classtweaker` | Access to private members, and the interfaces that add NeoForge's methods to the game's classes. Everyone adds the lines they need | shared |
| Everything else in `fabric/` | Registration, config, networking, menus, attachments, item/fluid/energy access, client registration | `fabric/26.4.1` |

## Building and testing

Loom 1.20 needs Gradle 9.9 on Java 25. `gradle/gradle-daemon-jvm.properties` picks Java 25 for the daemon whatever `java` is on the path.

| Task | NeoForge | Fabric |
| --- | --- | --- |
| Build | `./gradlew :build` | `./gradlew :fabric:build` |
| Client | `./gradlew runClient` | `./gradlew runFabricClient` |
| Server | `./gradlew runServer` | `./gradlew runFabricServer` |
| GameTests | 2,067 pass on each loader. Fabric leaves out 9 that ask NeoForge for its biome modifiers and its crafting event, and has 9 of its own |
| Pictures from a real client | `scripts/screenshots-headless.sh` | `scripts/fabric-client-headless.sh --harness` |
| Client tests | | `scripts/fabric-client-headless.sh` |

`./gradlew build` builds and unit-tests NeoForge alone. The Fabric module joins the build only when a task name says so, with `-Pfabric`, or in an IDE import (`settings.gradle`), so that a NeoForge build never waits for Fabric's maven. The Fabric jar is `fabric/build/libs/forgeweave-fabric-<version>.jar`, and the NeoForge one stays in `build/libs`. `runFabricServer` needs `eula=true` in `fabric/run/server/eula.txt`.

`-PwithMods=sodium:<version>` puts mods from Modrinth next to ours in any of the runs. The screenshot harness takes the root's `-Pharness...` switches on Fabric too, and writes to `fabric/build/screenshots`.

## Status

Counted on 2026-12-29, with the content of 1.3.4. The GameTests were counted on 2026-12-30, with 1.3.5.

| Piece | State |
| --- | --- |
| Build for both loaders | Works, in CI too |
| Shared code | 670 of the root's 767 Java files outside the GameTests, from one copy. The other 97 are datagen, the screenshot harness (part of the test mod), and integrations with no Fabric build or with a stand-in |
| Only for Fabric | 263 Java files, 12,500 lines, 64 of them mixins |
| Dedicated server | The built jar boots on a real Fabric server and logs no problem. It loads the same recipes, 85 materials, loot, advancements and tags as the NeoForge jar, with every difference explained in `scripts/compat/loaders/differences.txt` |
| GameTests | 2,067 pass on each loader. Fabric leaves out 9 that ask NeoForge for its biome modifiers and its crafting event, and has 9 of its own |
| The whole loop | `SurvivalLoopClientGameTest` plays it in survival with mouse and keyboard, a real client on a dedicated server: patterns, parts, a stone pickaxe, iron ore, a smeltery core and its lava, a gold cast, an iron pickaxe, boots, haste and a tool level. The player starts with the raw materials, finds the smeltery's walls and the stations standing, and the tool starts 2 XP short of its level |
| Tools, weapons, armor, traits, modifiers | Work, by the GameTests and by the pictures |
| Stations, planner, guide book | Work, same as above |
| Smeltery, casting, casters, tanks | Work, fluids and rendering included |
| Pictures | The harness takes the same 278 pictures as on NeoForge, and its own checks pass. 67 of them were looked at side by side, and only the test mod's extra materials and the order of JEI's pages differ |
| JEI | Works. A server needs JEI as well for its players to see Forgeweave's crafting recipes |
| Jade | Works |
| CC: Tweaked | Works. A computer and a turtle run the compat matrix's rig (`play.py computer`), without the methods CC: Tweaked's Fabric build does not have |

## Played with the built jar

`scripts/compat/play/play.py` puts the jar into ordinary clients and an ordinary dedicated server, with no development setup, and plays through the keys, the mouse and the menus. The rows without a date ran for the first beta, on 26.4.1 on 2026-12-28 and 29.

| What | Result |
| --- | --- |
| `survival --guest` | From an empty inventory in a survival world: wood, stations, a stone pickaxe, coal, iron and clay, grout, a smeltery placed by hand, lava, clay casts, an iron pickaxe, boots, haste and a real first tool level. Then rejoining, five deaths, the Nether and the End, a chunk that unloads with iron melting in it, an hour of game time and a restart, with a second player on the server. After the restart the first player's 34 stacks were compared; the second player had lost theirs before |
| `deaths` | Every item is back after a death far from the spawn point, as on NeoForge |
| `recast` | The tier change looks as on NeoForge, a crossbow let go at once loads 6 times out of 6, and walking, sprinting and diving in blood and molten iron give NeoForge's numbers |
| `shaders` | Smeltery, molten metal, armor and the tier change with Sodium, Iris and the BSL shader pack |
| `modpack` | The 49 mods of `packs/fabric-popular.txt`: the stations and the smeltery open, a grave gives every piece back once, a backpack keeps a tool as it is, and Veinminer takes a vein of 10 ores with our pickaxe as with a vanilla one |
| `computer` | All 54 checks of a CC: Tweaked computer and a turtle at a smeltery |
| `upgrade`, 2026-12-30, for the third beta | A world made by the public jar of the second beta opens in this one: 1,260 items, 318 kinds of blocks, 89 save fixtures, a working smeltery, dropped parts and tools, and an armor stand in a set. Nothing is lost. The only new values are when the smeltery formed and how long a dropped tool may lie there |
| `news`, 2026-12-30, on both loaders | A part that is given is there once, and a dropped one can be taken again. A Dusk Cage shows the name of its mob. The wall that two smelteries share keeps the look of the older one. In Brazilian Portuguese too |
| `upgrade`, 2026-12-29, for the second beta | A world made by the public jar of the first beta opens in this one: 1,252 items, 316 kinds of blocks, 88 save fixtures, a working smeltery and an armor stand in a set. Every block state, block entity and entity in the region files is the same, but for the energized tank's new look |
| Memory | The server held 244 MB after a collection at the start of the survival run and 250 MB at its end |

Speed, three runs each with the loaders taking turns on a PC that was doing other work. `play.py speed` repeats it.

| Measured | Fabric | NeoForge |
| --- | --- | --- |
| Server tick, large smeltery and 20 mobs in combat | 1.41 to 1.78 ms | 1.23 to 1.62 ms |
| Server tick, large smeltery alone | 0.21 to 0.38 ms | 0.29 to 0.54 ms |
| Server start with Forgeweave | 30 to 37 s | 37 to 57 s |
| Client start | 29 to 33 s | 27 to 43 s |
| Frame beside the large smeltery | 1.8 to 3.0 ms | 2.1 to 2.2 ms |
| Frame beside the 20 mobs in combat | 1.9 to 2.3 ms | 1.3 to 2.5 ms |
| Frame looking at open ground | 1.24 ms | 1.24 ms |

## What is missing

- No person has played it yet. The bot does what we thought of.
- Nobody has tried more than two players at once.
- Forgeweave's config screen has been opened by a test, not from Mod Menu's own list.
- The small differences in gameplay events are in `docs/fabric-hooks.md`, with the gameplay mods tried on a server.

## Decisions players would notice

Each one is the closest we get to the NeoForge version.

- Molten metal trades with other mods by the ingot, as described above. A bucket of our molten metal is worth just under seven ingots to them, and never nine.
- The config screen opens from Mod Menu. Without Mod Menu, players edit the files, which are the same files as on NeoForge.
- Materials and features that need a mod without a Fabric build do not load. `docs/fabric-data.md` lists what is left.
- Outside of slots, only our own items get long tooltip lines wrapped. NeoForge does it for every item.
- Knockback resistance in the lines a tooltip lists under "When on Feet" is vanilla's number there, such as +0.13. NeoForge prints the same amount as 1.25%.
- A computer from CC: Tweaked cannot move fluids or read energy through its general `tanks`, `pushFluid`, `pullFluid` and `getEnergy` methods. CC: Tweaked's Fabric build has them for no mod. Forgeweave's own methods, such as `getFluids` on a core, work.
- An enchanted bucket of molten metal is a little darker than on NeoForge when it is seen from an angle. Nothing in the game enchants a bucket.
