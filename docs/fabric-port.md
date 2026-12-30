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

Players and mobs move in our fluids as in water, on every version and both loaders. NeoForge 26.1 to 26.3 needs `SmelteryFluidType` for that, because it leaves anything alive stuck in a mod's fluid. On Fabric `LivingFluidMovementMixin` does it. `FluidMovementGameTests` checks both.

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

### The tier change

`TierSpread` hears of a new block state through `IBlockExtension.onBlockStateChange`. On Fabric the method is called `forgeweave$onBlockStateChange`, and `calls.txt` renames it. `AddedMethods` leaves it out of `Block`: a method in the class would win over the one in `TierSpread.Wearer`, and nothing would play.

### The brick animation

The mortar of a smeltery's blocks moves through the shared `IdleBricks` and `IdleModel`. The Fabric side is a `DelegateBlockStateModel` whose parts depend on the block's place, a `MutableQuad` that moves a quad to another sprite, and two hooks. `ModelManagerMixin` posts `ModelEvent.ModifyBakingResult` once every block model is made, after what other mods change through Fabric API. `TextureAtlasMixin` posts `TextureAtlasStitchedEvent` once an atlas is on the graphics card. The shared `mixin.TextureAtlasMixin` does the rest on both loaders.

### Attributes other mods read

`StoredAttributes` answers a read of a stack's attribute component with the numbers of our gear, but without its reach on entities. On NeoForge the game takes another way to the same numbers, which `ItemStackExtensionMixin` keeps as it was. On Fabric the game's own `ItemStack.forEachModifier` reads the component, so `ItemHooks.attributes` looks at what is really stored. `EquippedAttributesGameTests` equips a sword and a set on both loaders and finds each number once.

## Building and testing

Loom 1.20 needs Gradle 9.9 on Java 25. `gradle/gradle-daemon-jvm.properties` picks Java 25 for the daemon whatever `java` is on the path.

| Task | NeoForge | Fabric |
| --- | --- | --- |
| Build | `./gradlew :build` | `./gradlew :fabric:build` |
| Client | `./gradlew runClient` | `./gradlew runFabricClient` |
| Server | `./gradlew runServer` | `./gradlew runFabricServer` |
| GameTests | `./gradlew :runGameTestServer` | `./gradlew :fabric:runFabricGameTest` |
| Pictures from a real client | `scripts/screenshots-headless.sh` | `scripts/fabric-client-headless.sh --harness` |
| Client tests | | `scripts/fabric-client-headless.sh` |

`./gradlew build` builds and unit-tests NeoForge alone. The Fabric module joins the build only when a task name says so, with `-Pfabric`, or in an IDE import (`settings.gradle`), so that a NeoForge build never waits for Fabric's maven. The Fabric jar is `fabric/build/libs/forgeweave-fabric-<version>.jar`, and the NeoForge one stays in `build/libs`. `runFabricServer` needs `eula=true` in `fabric/run/server/eula.txt`.

`-PwithMods=sodium:<version>` puts mods from Modrinth next to ours in any of the runs. The screenshot harness takes the root's `-Pharness...` switches on Fabric too, and writes to `fabric/build/screenshots`.

## Status

On 2026-12-29, for Minecraft 26.3, with the content of Forgeweave 1.3.4. A row that names no date ran for the first beta.

| Piece | State |
| --- | --- |
| Build for both loaders | Works, with the unit tests |
| GameTests | 2,065 pass on Fabric, 2,064 on NeoForge |
| Dedicated server, 2026-12-29 | The built jars of both loaders load the same content on real servers. `scripts/compat/loaders/differences.txt` explains every difference |
| A real client | Two players with the built jar on a dedicated server. One played from an empty inventory to a smeltery, an iron pickaxe, boots, haste and a first tool level. Leaving, dying, other dimensions, an hour of game time and a server restart lost nothing |
| The tier change, swimming, crossbows | The tier change looks as on NeoForge. Walking, sprinting, swimming and diving in blood and molten iron cover the same distances as there. A crossbow that is let go at once loads. Another player sees a swimmer in blood lie flat and tilt with their view, as on NeoForge |
| Other mods | Every screen opens next to Sodium, Iris, Lithium, JEI and Jade |
| Shader pack | With Iris and the BSL pack, the smeltery and its molten metal, the tier change, a held sword and worn armor look right (`play.py shaders`) |
| CC: Tweaked | A computer and a turtle pass the 54 checks of the compat matrix's rig on a Fabric server (`play.py computer`) |
| Moving bricks | `play.py bricks` films all moving blocks in the four tiers on both loaders, and on Fabric beside Sodium, Sodium Extra and Continuity, and beside Iris with the BSL shader pack. They look as on NeoForge. Nothing runs with the option off, out of view or after the blocks are gone |
| What 1.3.4 adds, 2026-12-29 | `play.py news` in a client: a diamond and a wooden set carved and worn, the Tool Forge page, worn finishes on light and heavy sets, the energized tank's coil, and arrows that learn from a kill and refill the stack when picked up |
| A world of the second beta, 2026-12-30 | A world made by the public jar of the second beta opens in this one: 1,254 items, 318 kinds of blocks, 89 save fixtures, a working smeltery, dropped parts and tools, and an armor stand in a set. Nothing is lost. The only new values are when the smeltery formed and how long a dropped tool may lie there |
| A world of the first beta, 2026-12-29 | `play.py upgrade` makes one with the public jar and opens it with this one: 1,252 items, 316 kinds of blocks and 88 save fixtures, with nothing lost |

Not tried here: the long mod pack in `scripts/compat/packs/fabric-popular.txt`, and the screenshot harness.

## Decisions players would notice

Each one is the closest we get to the NeoForge version.

- Molten metal trades with other mods by the ingot, as described above. A bucket of our molten metal is worth just under seven ingots to them, and never nine.
- The config screen opens from Mod Menu. Without Mod Menu, players edit the files, which are the same files as on NeoForge.
- Materials and features that need a mod without a Fabric build do not load. `docs/fabric-data.md` lists what is left.
- Outside of slots, only our own items get long tooltip lines wrapped. NeoForge does it for every item.
- Knockback resistance in the lines a tooltip lists under "When on Feet" is vanilla's number there, such as +0.13. NeoForge prints the same amount as 1.25%.
- A computer from CC: Tweaked cannot move fluids or read energy through its general `tanks`, `pushFluid`, `pullFluid` and `getEnergy` methods. CC: Tweaked's Fabric build has them for no mod. Forgeweave's own methods, such as `getFluids` on a core, work.
- An enchanted bucket of molten metal is a little darker than on NeoForge when it is seen from an angle. Nothing in the game enchants a bucket.
