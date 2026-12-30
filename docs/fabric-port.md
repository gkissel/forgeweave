# The Fabric port

This branch, `fabric/1.21.1`, is cut from `master` and targets Minecraft 1.21.1 on Java 21. The layout comes from `fabric/26.4.1`, the first of the Fabric branches. The study behind it is issue #1492.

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
| `fabric/src/gametest/` | What the shared GameTests need on Fabric, and tests for what only Fabric has. |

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
- A block model that has to know where its block stands extends `BlockModelWrapper` or implements `IDynamicBakedModel`. Fabric's renderer then draws it, with vanilla's own light.
- A mixin both loaders need goes in the root's `forgeweave.vanilla.mixins.json`, which both mods list. One that names a NeoForge class needs a Fabric version at the same path, as `ItemStackExtensionMixin` has.
- Mod id, registry ids and saved formats are the same on both loaders.

### Fluids and energy at the border with other mods

An ingot of molten metal is 144 mB inside the mod, as on NeoForge. Other Fabric mods count a ninth of a bucket (9,000 droplets) to an ingot, so `StorageAdapters` trades metals by the ingot: 144 mB of ours for 9,000 droplets of theirs. By volume, an ingot melted here would be worth almost 1.3 ingots in another mod's caster. Every other fluid crosses by volume, 1,000 mB to the bucket.

Which fluids are metals comes from the fluid tag `forgeweave:ingot_metals`. The Fabric build writes it from the casting recipes, and a pack can add to it. Our own buckets of molten metal hold 1,000 mB for the player and just under seven ingots for other mods (`MetalBuckets`). The smallest amount of metal that crosses is 2 mB.

Fabric API has no energy storage. Mods there share Team Reborn's Energy API (MIT), so the jar carries it and players download nothing. One unit of it is one FE.

### Transactions

Other Fabric mods move items, fluids and energy inside a transaction that can still be called off. Our own stores have NeoForge 1.21.1's simulate and execute calls and know nothing of that. While a transaction is open, `Transactions.Pending` writes down each move, answers later questions as if it had happened, and repeats the moves on the store once the outermost transaction commits.

### Names in the built jar

Minecraft 1.21.1 ships with scrambled names. Loom compiles against Mojang's names, as NeoForge does, and translates the jar to Fabric's intermediary names at the end. A class or method name inside a plain string is not translated. Mixins may name them in `method`, `target` and `targets`, but not in `args`; use `@Definition` and `@Expression` for a type. Reflection on the game's fields by name fails outside the development setup. `scripts/compat/loaders/run_loaders.sh` starts the built jar on a real server and finds such mistakes in server code.

## Building and testing

Loom 1.20 needs Gradle 9.9 on Java 25. `gradle/gradle-daemon-jvm.properties` picks Java 25 for the daemon whatever `java` is on the path.

| Task | NeoForge | Fabric |
| --- | --- | --- |
| Build | `./gradlew :build` | `./gradlew :fabric:build` |
| Client | `./gradlew runClient` | `./gradlew runFabricClient` |
| Server | `./gradlew runServer` | `./gradlew runFabricServer` |
| GameTests | `./gradlew runGameTestServer` | `./gradlew runFabricGameTest` |
| Pictures from a real client | `scripts/screenshots-headless.sh` | `scripts/fabric-client-headless.sh` |
| The survival loop on the built jar | | `scripts/compat/play/play.py survival --guest` |

`./gradlew build` builds and unit-tests NeoForge alone. The Fabric module joins the build only when a task name says so, with `-Pfabric`, or in an IDE import (`settings.gradle`), so that a NeoForge build never waits for Fabric's maven. The Fabric jar is `fabric/build/libs/forgeweave-fabric-<version>.jar`, and the NeoForge one stays in `build/libs`. `runFabricServer` needs `eula=true` in `fabric/run/server/eula.txt`.

`-PwithMods=sodium:<version>` puts mods from Modrinth next to ours in any of the runs. The screenshot harness takes the root's `-Pharness...` switches on Fabric too, and writes to `fabric/build/screenshots`.

`-PfwTests='forgeweave:hookparitygametests.*'` picks GameTests by name on Fabric, with `*` for anything and commas between patterns. NeoForge 1.21.1 has no such switch and always runs them all.

## Status

Counted on 2026-12-29, for the second beta. The GameTests and the rows that name the third beta are from 2026-12-30. The rows about the whole loop, the tier change, the 278 pictures, the 50 mods, CC: Tweaked and Refined Storage are from the first one.

| Piece | State |
| --- | --- |
| Build for both loaders | Works, in CI too |
| Shared code | 695 of the root's 766 Java files outside the GameTests, from one copy. The other 71 are datagen, the screenshot harness (part of the test mod), and integrations with no Fabric build or with a stand-in |
| Only for Fabric | 291 Java files, 14,800 lines, 78 of them mixins |
| GameTests | 2,077 pass on Fabric, 2,076 on NeoForge. Fabric leaves out 11 that ask NeoForge for its biome modifiers, its crafting event or Ponder, and has 12 of its own |
| Dedicated server | The built jar starts on a real Fabric server and logs no problem. It loads the same 85 materials, 928 recipes, loot, advancements and tags as the NeoForge jar, with every difference explained in `scripts/compat/loaders/differences.txt` |
| Saves | A world with a melting smeltery and the 85 items of the save fixtures went from a NeoForge server to a Fabric one and back, with nothing changed |
| CC: Tweaked | A computer and a turtle run the compat matrix's rig (`play.py computer`), without the methods CC: Tweaked's Fabric build does not have |
| Refined Storage | The compat matrix's rig passes its 14 checks on the built jar: Autocrafters order ingots, gears, blocks and alloys from casters in 4 networks, and no metal is lost or made |
| EMI, WTHIT, Mod Menu | `play.py pages`: EMI opens our 17 pages with the amounts as on NeoForge, WTHIT shows our lines on a basin, a drying rack, an ore and a core, and Mod Menu's button opens the config screen and its sections |
| The whole loop | `play.py survival --guest` played it on the built jar, from an empty inventory, on a dedicated server with a second player: stations, stone tools, a smeltery laid by hand, clay casts, an iron pickaxe, boots, haste and a tool level. Then 3 rejoins, 5 deaths, the Nether and the End, a smeltery left melting in an unloaded chunk, an hour of game time and a server restart. Nothing was lost |
| Tier change, crossbow, swimming | `play.py recast` on both loaders: the pictures look alike, a crossbow let go at once loads 6 times out of 6, and a player covers the same distances in blood, molten iron and water |
| Pictures | The harness takes the same 278 pictures as on NeoForge, without its 11 of Ponder, and its own checks pass. The pairs that differ most were looked at side by side: only the player's skin, the order of JEI's pages and the test mod's extra materials differ |
| 50 popular mods | `play.py modpack` with `packs/fabric-popular.txt`: passes, `docs/fabric-hooks.md` has the details |
| Sodium and Iris | `play.py shaders`, with and without the BSL shader pack: smeltery glass, molten metal, the tier change, armor and held weapons come out right |
| Moving bricks | `play.py bricks` on both loaders, and on Fabric beside Sodium, Sodium Extra, Continuity, and Iris with the BSL shader pack. The bricks move, the option stops them, and so does Sodium Extra's switch for all animations |
| What 1.3.4 brought | `play.py news` on both loaders: 20 sets of worn armor, light, heavy and trimmed, are the same pixel for pixel, and so are the charge of the energized tanks, the raw blocks, the Tool Forge and what the Part Builder says |
| Worlds of the second beta, for the third beta | `play.py upgrade` as below, with dropped parts and tools on the ground too: 42 of 42 blocks, stands and drops as they were, and the player has everything |
| What 1.3.5 adds, for the third beta | `play.py news` on both loaders: a part that is given is there once, and a dropped one can be taken again. A Dusk Cage shows the name of its mob. The wall that two smelteries share keeps the look of the older one |
| Worlds of the first beta | `play.py upgrade`: the published first beta makes a world with every save fixture, a smeltery at work, tanks, worn stands and a player in our gear, and the new jar opens it with everything as it was |
| Better Combat, Tensura: Reincarnated | `play.py reads`: both read our weapons' damage off the item. An Aura Slash takes as much as the weapon's own number. `play.py rig --step tensura` melts and casts Tensura's silver |
| Speed | `play.py speed`, two runs of each loader in the same world. The server spends as long on a tick with a large smeltery at work (0.07 to 0.08 ms of CPU time). A frame takes 2.1 to 2.2 ms beside that smeltery, 3.0 to 4.0 on NeoForge; 2.2 to 2.3 beside 20 fighting mobs, 2.0 to 2.1 on NeoForge; and 1.7 on open ground on both |

## What is missing

- No person has played it. A bot has, and the tests cover what we thought of.
- The longest session was about 35 minutes, with two players.
- KubeJS has no Fabric build for 1.21.1, so scripts cannot define traits there.
- The small differences in gameplay events are in `docs/fabric-hooks.md`.

## Decisions players would notice

Each one is the closest we get to the NeoForge version.

- Molten metal trades with other mods by the ingot, as described above. A bucket of our molten metal is worth just under seven ingots to them, and never nine.
- The config screen opens from Mod Menu. Without Mod Menu, players edit the files, which are the same files as on NeoForge.
- Materials and features that need a mod without a Fabric build do not load. `docs/fabric-data.md` lists what is left.
- Outside of slots, only our own items get long tooltip lines wrapped. NeoForge does it for every item.
- Knockback resistance in the lines a tooltip lists under "When on Feet" is vanilla's number there, such as +0.13. NeoForge prints the same amount as 1.25%.
- A computer from CC: Tweaked cannot move fluids or read energy through its general `tanks`, `pushFluid`, `pullFluid` and `getEnergy` methods. CC: Tweaked's Fabric build has them for no mod. Forgeweave's own methods, such as `getFluids` on a core, work.
- A datapack cannot change where our ores generate. NeoForge has biome modifiers for that. Fabric API on 1.21.1 takes such changes from code only, so the jar reads its own files once at the start. The config switch for the ores works on both.
