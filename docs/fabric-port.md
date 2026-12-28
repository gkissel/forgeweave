# The Fabric port

This is `fabric/26.3`, cut from `mc/26.3`, for Minecraft 26.3 on Java 25. The port was written on `fabric/26.4.1` and each older version starts from the next newer one. The study behind it is issue #1492.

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

### Moving in our fluids

Up to 26.3 the game only knows how things move in water and in lava, and takes any other fluid for air. NeoForge adds that knowledge through `FluidType`. On Fabric, `FluidType` is a class of ours, and `FluidMovementMixin`, `LivingFluidMovementMixin` and `ItemFluidMovementMixin` do the rest: currents push, falls are slowed, breath runs out in the bloods and slimes, items float, and players swim. `FluidPhysicsGameTests` holds both loaders to the numbers NeoForge gives.

Mobs and players are the exception. On NeoForge 26.3.0.99 and 26.3.0.119 nothing alive moves at all inside another mod's fluid, Forgeweave's included: it keeps its speed and stays where it is. Turning our own fluid tracking off changes nothing, so this is NeoForge's. The Fabric build does not copy it. There, a living thing moves in our fluids the way Minecraft 26.4 moves it, and `LivingInFluidGameTests` checks that.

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
| GameTests | 1,981 pass on Fabric, 1,984 on NeoForge. Fabric leaves out 9 that ask NeoForge for its biome modifiers and its crafting event, and has 6 of its own |
| Pictures from a real client | `scripts/screenshots-headless.sh` | `scripts/fabric-client-headless.sh --harness` |
| Client tests | | `scripts/fabric-client-headless.sh` |

`./gradlew build` builds and unit-tests NeoForge alone. The Fabric module joins the build only when a task name says so, with `-Pfabric`, or in an IDE import (`settings.gradle`), so that a NeoForge build never waits for Fabric's maven. The Fabric jar is `fabric/build/libs/forgeweave-fabric-<version>.jar`, and the NeoForge one stays in `build/libs`. `runFabricServer` needs `eula=true` in `fabric/run/server/eula.txt`.

`-PwithMods=sodium:<version>` puts mods from Modrinth next to ours in any of the runs. The screenshot harness takes the root's `-Pharness...` switches on Fabric too, and writes to `fabric/build/screenshots`.

## Status

Counted on 2026-12-28.

| Piece | State |
| --- | --- |
| Build for both loaders | Works, in CI too |
| Shared code | 650 of the root's 745 Java files outside the GameTests, from one copy. The other 95 are datagen, the screenshot harness (part of the test mod), and integrations with no Fabric build or with a stand-in |
| Only for Fabric | 257 Java files, 12,000 lines, 60 of them mixins |
| Dedicated server | The built jar boots on a real Fabric server and logs no problem. It loads the same 3,026 recipes, 84 materials, loot, advancements and tags as the NeoForge jar, with every difference explained in `scripts/compat/loaders/differences.txt` |
| GameTests | FABRICTESTS pass on Fabric, NEOTESTS on NeoForge. Fabric leaves out 9 that ask NeoForge for its biome modifiers and its crafting event, and has 6 of its own |
| The whole loop | `SurvivalLoopClientGameTest` plays it in survival with mouse and keyboard, a real client on a dedicated server: patterns, parts, a stone pickaxe, iron ore, a smeltery core and its lava, a gold cast, an iron pickaxe, boots, haste and a tool level. The player starts with the raw materials, finds the smeltery's walls and the stations standing, and the tool starts 2 XP short of its level |
| Tools, weapons, armor, traits, modifiers | Work, by the GameTests and by the pictures |
| Stations, planner, guide book | Work, same as above |
| Smeltery, casting, casters, tanks | Work, fluids and rendering included |
| Pictures | The harness takes the same 278 pictures as on NeoForge, and its own checks pass. 67 of them were looked at side by side, and only the test mod's extra materials and the order of JEI's pages differ |
| JEI | Works. A server needs JEI as well for its players to see Forgeweave's crafting recipes |
| Jade | Works |
| CC: Tweaked | Works. A computer and a turtle run the compat matrix's rig (`play.py computer`), without the methods CC: Tweaked's Fabric build does not have |

## What is missing

- Nobody has played it. The tests cover what we thought of.
- The survival loop on a dedicated server ran with one player. Nobody has tried several at once, or a long session.
- Sodium, Iris, Lithium, Mod Menu, JEI and Jade run next to it, and the pictures come out right. Iris ran without a shader pack. `docs/fabric-hooks.md` lists the gameplay mods tried on a server.
- Speed has not been measured against the NeoForge build.
- `release.yml` does not publish the Fabric jar, and the jar has not run in a client outside the development setup.
- Forgeweave's config screen has been opened by a test, not from Mod Menu's own list.
- The small differences in gameplay events are in `docs/fabric-hooks.md`.

## Decisions players would notice

Each one is the closest we get to the NeoForge version.

- Molten metal trades with other mods by the ingot, as described above. A bucket of our molten metal is worth just under seven ingots to them, and never nine.
- The config screen opens from Mod Menu. Without Mod Menu, players edit the files, which are the same files as on NeoForge.
- Materials and features that need a mod without a Fabric build do not load. `docs/fabric-data.md` lists what is left.
- Outside of slots, only our own items get long tooltip lines wrapped. NeoForge does it for every item.
- Knockback resistance in the lines a tooltip lists under "When on Feet" is vanilla's number there, such as +0.13. NeoForge prints the same amount as 1.25%.
- A computer from CC: Tweaked cannot move fluids or read energy through its general `tanks`, `pushFluid`, `pullFluid` and `getEnergy` methods. CC: Tweaked's Fabric build has them for no mod. Forgeweave's own methods, such as `getFluids` on a core, work.
- An enchanted bucket of molten metal is a little darker than on NeoForge when it is seen from an angle. Nothing in the game enchants a bucket.
