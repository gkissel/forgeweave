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
| `fabric/src/gametest/` | What the shared GameTests need on Fabric, and the client tests that take pictures. |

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

An addon that registers tools, traits or modifiers from Java names a `Runnable` under the `forgeweave` entry point in its `fabric.mod.json`. It runs before the registration window closes, which is what depending on Forgeweave does on NeoForge.

### Rules for the Fabric side

- A stand-in has the NeoForge class's simple name and lives below `dev.gkissel.forgeweave.fabric`, never in a `net.neoforged` package. Other mods look for those packages to find out which loader they are on.
- Prefer Fabric API and vanilla inside a stand-in. Fabric API is the only dependency a player needs besides the loader.
- When a shared file is nothing but NeoForge wiring, leave it out of `sources.txt` and write the Fabric counterpart under `fabric/`.
- Edit a shared file only when neither of those works. The edit must leave NeoForge as it was.
- Mod id, registry ids and saved formats are the same on both loaders.
- A metal ingot is 144 mB inside the mod. Convert at the border with other mods, whose Fabric ingot is a ninth of a bucket.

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
| GameTests | `./gradlew runGameTestServer` | `./gradlew runFabricGameTest` |
| Pictures from a real client | `scripts/screenshots-headless.sh` | `scripts/fabric-client-headless.sh` |

`./gradlew build` builds and unit-tests both. The Fabric jar is `fabric/build/libs/forgeweave-fabric-<version>.jar`, and the NeoForge one stays in `build/libs`. The server and GameTest runs need `eula=true` in `fabric/run/<run>/eula.txt`.

## Status

| Piece | State |
| --- | --- |
| Build for both loaders | Works |
<<<<<<< HEAD
| Shared code on Fabric | 608 of the root's files outside the GameTests, and 246 GameTest files, compile for Fabric |
| Dedicated server | Boots with no warning or error of ours: 84 materials, 3,026 recipes, all 12 datapack registries |
| Shared GameTests | Running on Fabric, results below as they are worked through |
| Client | Boots with the mod |
=======
| Empty mod on a Fabric server, client and GameTest server | Works |
| Stand-ins for loading, config, registration, networking, menus, attachments, fluids, items and energy | Written, not run yet |
| Shared sources on Fabric | Two files. With all 577 listed files switched on, 650 compile errors are left, mostly events (`fabric.event`), stack-aware item methods (`fabric.item`) and client rendering |
| Data and assets | A Fabric server loads the same recipes, materials, loot, advancements and ores as a NeoForge one (`docs/fabric-data.md`) |
| Stations, tools, traits, smeltery | Not started |
>>>>>>> origin/fabric/data

## Decisions players would notice

None yet.
