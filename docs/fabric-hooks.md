# Gameplay hooks on Fabric

Most traits and modifiers run on events and item methods that NeoForge adds to the game. This page lists the ones Forgeweave uses, where the Fabric build gets each one, and what differs. `docs/fabric-port.md` explains how shared code compiles for Fabric.

Shared code does not know about any of this. It listens on `NeoForge.EVENT_BUS` and overrides methods such as `damageItem`, and on Fabric those names are classes under `fabric.event` and `fabric.item`. The NeoForge build has not changed.

## How the order was found

NeoForge is LGPL, so nobody read its patches. Its event classes document when each event is meant to fire. Everything finer, such as which event comes first and what number a listener reads, was measured: `HookParityGameTests` plays about 200 small scenes and writes down each event with its numbers. The answers in that file were recorded on NeoForge 26.4.1.5-beta. Both loaders run the same file and have to give the same answers.

```
./gradlew :runGameTestServer -PfwTests='forgeweave:hookparitygametests.*'
./gradlew :fabric:runFabricGameTest -PfwTests='forgeweave:hookparitygametests.*'
```

When NeoForge changes an answer in a later version, the NeoForge run fails first. Record the new answer, then make the mixin match.

## Events

"Step" is where vanilla is when the event fires.

| Event | What our handlers read or change | Step | Fabric route |
| --- | --- | --- | --- |
| `LivingIncomingDamageEvent` | Amount, cancel, armor reduction, cooldown length (`CombatSeams`, `SpearThrust`) | `hurtServer`, after the immunity checks, before the shield | Mixin |
| `LivingShieldBlockEvent` | Damage blocked (`BlockingXpSeam`, `ToolItem`) | In `applyItemBlocking`, before the shield wears or an axe disables it. Also fires with 0 for a blow from behind | Mixin |
| Armor reduction functions | Armor penetration and armor past vanilla's cap | Around `CombatRules.getDamageAfterAbsorb`. The result cannot go below 0 | Mixin |
| `LivingDamageEvent.Pre` | Damage after armor, Resistance and Protection | In `actuallyHurt`, before absorption | Mixin, in `LivingEntity` and `Player` |
| `LivingKnockBackEvent` | Strength, direction, cancel | Start of `knockback`, before resistance | Mixin |
| `LivingDeathEvent` | Kill credit, experience ledger | Start of `die`, after the knockback of the same blow | Mixin, in `LivingEntity`, `Player` and `ServerPlayer` |
| `LivingExperienceDropEvent` | Amount | Inside the death drops, before `LivingDropsEvent` | Mixin |
| `LivingDropsEvent` | Adds and removes drops (soulbound, cognizant dust) | After everything is gathered, before any of it is in the world | Mixin |
| `LivingDamageEvent.Post` | On-hit effects that have not run yet | End of `hurtServer`, after death and drops. Also for a fully blocked blow | Mixin |
| `LivingHealEvent` | Amount | Start of `heal` | Mixin |
| `LivingFallEvent` | Distance, multiplier, cancel | Start of `causeFallDamage` | Mixin |
| `LivingJumpEvent` | Adds speed (slime blocks), ends a double jump | End of the jump | Mixin, in 5 classes |
| `LivingVisibilityEvent` | Multiplies how visible a wearer is | Before the final clamp to 0 to 10 | Mixin |
| `LivingEntityUseItemEvent.Tick` | Cancel, ticks left | Before each tick of use | Mixin |
| `LivingEntityUseItemEvent.Stop` | Tells the server of a loaded crossbow | Before the item hears that it was let go of | Mixin |
| `LivingEquipmentChangeEvent` | Shield attributes | When the change is noticed | Fabric API `EQUIPMENT_CHANGE` |
| `AttackEntityEvent` | Swing charge | Start of `Player.attack`, before `onLeftClickEntity` | Mixin |
| `CriticalHitEvent` | Multiplier | When vanilla decides on a critical hit | Mixin |
| `PlayerEvent.BreakSpeed` | Speed, with the block's position | After everything vanilla counts | Mixin |
| `BreakBlockEvent` | Area mining | Before the block goes | Fabric API `PlayerBlockBreakEvents.BEFORE` |
| `BlockDropsEvent` | Drops and experience | Block gone, nothing spawned yet | Mixin |
| `PlayerXpEvent.PickupXp`, `XpChange` | Orb value, points | Before the orb is taken; start of `giveExperiencePoints` | Mixin |
| `ProjectileImpactEvent` | Cancel (battlesign) | Before the hit is handled. A refused hit ends an arrow's flight for that tick | Mixin, in 7 classes |
| `EntityTeleportEvent` | Cancel (enderference), fall reset | After vanilla has found a safe spot | Mixin, in 7 classes |
| `EndermanAngerEvent` | Cancel (guarded gaze) | After the check for a pumpkin | Mixin |
| `ItemExpireEvent` | Extra life (slime channels) | When a dropped item's time is up | Mixin |
| `EntityJoinLevelEvent` | Copies what was set on a dropped tool or part, or cancels an empty one (`IndestructibleItemEntity`) | Before the entity that takes a dropped item's place enters the level, and only for that one | Posted in `FabricCallbacks` |
| `EnchantmentLevelSetEvent` | Closes the enchanting table | For each of the 3 rows | Mixin |
| `RightClickBlock`, `RightClickItem`, `EntityInteract` | Cancel, leave out the block or the item | Before the block, the item or the entity hears of the click | Mixin, client and server |
| `PlayerTickEvent.Pre`, `Post` | | Start and end of `Player.tick` | Mixin |
| `EntityTickEvent.Pre` | Reflected tridents | Before both halves of an entity's tick | Mixin |
| `LevelTickEvent.Post` | Tree felling | End of a level's tick | Fabric API `END_LEVEL_TICK` |
| `EntityEvent.EntityConstructing` | Slime channel swimming | End of the `Entity` constructor | Mixin |
| `PlayerLoggedInEvent`, `PlayerLoggedOutEvent`, `Clone` | Saved health, soulbound, guide book | | Fabric API `JOIN`, `LEAVE`, `COPY_FROM` |

Fabric API also has `ALLOW_DAMAGE`, `AFTER_DAMAGE`, `UseBlockCallback` and `UseItemCallback`. They do not fit: the damage ones cannot change a number, and a click refused on the client either never reaches the server or swings the arm.

## Item and block methods

These are added to `Item`, `ItemStack`, `Block` and `BlockState`. The mixins ask only items whose class overrides one of them (`ItemHooks.answers`). Every other item, from vanilla or another mod, stays on vanilla's path.

| Method | Used for | Fabric route |
| --- | --- | --- |
| `damageItem` | Durability loss, never breaking | Mixin in `ItemStack.hurtAndBreak` |
| `getDefaultAttributeModifiers` | Attack, armor and speed from the stack. A stack's own component wins | Mixin in `ItemStack.forEachModifier` |
| `getEnchantmentLevel`, `getAllEnchantments` | Enchantments a modifier grants, in play and in loot tables | Mixin in `EnchantmentHelper` and `MatchTool` |
| `supportsEnchantment` | Table and anvil | Fabric API `ALLOW_ENCHANTING` |
| `isCombineRepairable` | No repair in the crafting grid or grindstone | Mixin |
| `canPerformAction` | Sweeping; cutting like shears in loot tables | Mixin |
| `getSweepHitBox` | The glaive's sweep, which also reaches as far as the player can hit | Mixin |
| `onLeftClickEntity`, `onItemUseFirst`, `onStopUsing` | Draconic area damage, dousing campfires, lowering a shield | Mixin |
| `hasCustomEntity`, `createEntity` | Dropped tools that cannot be destroyed | Fabric API `ALLOW_LOAD` |
| `makesPiglinsNeutral` | Gilded armor | Mixin |
| `shouldCauseReequipAnimation`, `shouldCauseBlockBreakReset` | No arm dip or restart when durability changes | Fabric API, `FabricItem` |
| `getBeaconColorMultiplier`, `isStickyBlock`, `getBounceRestitution` | Clear glass, coloured slime, congealed slime | Mixin |

Whether a tool can harvest a block, and how long an axe hit disables a shield, are vanilla methods and components on 26.4.1 and need no hook. Forgeweave has no elytra item, and its worn effects run on `PlayerTickEvent` and vanilla's `inventoryTick`.

## Known differences

- A critical hit reports vanilla's 1.5 to listeners even when another mod changes that constant. The damage dealt is right, but Forgeweave's flat bonuses are then worked out against 1.5.
- Canceling `BlockDropsEvent` does not hold back what a block spawns besides items and experience, such as an infested block's silverfish. Forgeweave never cancels it.
- `EntityTickEvent` skips entities that ride another one.
- `BreakBlockEvent` fires on the server only, and not for a break vanilla refuses. NeoForge fires it already canceled then, and our handler ignores those.
- A listener cannot move the target of an ender pearl.
- An item that wants its own entity gets it at the end of the tick it was dropped in. Owner, thrower, pickup delay, position and stack are read then, as on NeoForge.
- `ItemEntity.lifespan` is a field on NeoForge. Here `ItemLifespan` holds the number, and `calls.txt` rewrites the lines that name the field. `DroppedItemLifeGameTests` compares the two.

On NeoForge 26.4.1, `LivingHealEvent` does not fire for healing from food, from feeding a mob or over time. Vanilla moved that to a method of its own, `healNaturally`, and the Fabric event keeps to the same rule. Grievous Wound and Mendward reach that healing through `LivingEntityHealMixin`, which is in the root's `forgeweave.vanilla.mixins.json` and runs on both loaders. `NaturalHealingGameTests` checks the numbers on both.

## Living with other mods

The mixins use MixinExtras and never `@Overwrite` or `@Redirect`. Where two mods wrap the same call, both run. Where a hook has nothing to say, the value passes through as it came.


The parity GameTests were also run with other mods in `fabric/run/gametest/mods`, on 2026-12-28:

| Mods | Result |
| --- | --- |
| Better Combat 3.2.2, its Minecraft 26.3 build made to load on 26.4.1 (it has no build for that yet) | 29 of 30 tests pass. It switches off vanilla's sword sweep, and that is the difference |
| Pufferfish's Attributes and Skills, Puzzles Lib with Better Tridents, Cut Through, Universal Enchants and Mutant Monsters, Collective with Passive Shield, Balm with Hardcore Revival, Universal Graves, Veinminer, Carry On, Axes Are Weapons, Lithium | 27 of 30 pass. The rest are what those mods are for: a player is knocked out where they would die, a shield in the off hand takes some damage off, and more items sweep |

All mixins applied in both runs. To repeat one, put the jars in that folder and run the parity tests. The differences show up as "got" and "want" lines.

What to expect from the mods most likely to meet these hooks:

| Mod | Where we meet | What happens |
| --- | --- | --- |
| Better Combat | `Player.attack`, `isSweepAttack`, `knockback` | It calls `Player.attack` for each target, so every trait runs for each. Vanilla-style sweeps are off for swords by its own setting |
| Mods on Puzzles Lib, Collective or Balm | Nearly all the same methods | Both sides run. Puzzles Lib gathers drops and pays ore experience in its own way, so drops are held from `playerDestroy` and `dropAllDeathLoot` on, at the point where they enter the world |
| Pufferfish's Attributes and Skills | Armor, healing, mining speed, experience | Both apply. Which one goes first depends on mixin load order |
| Mods that change damage after Protection, such as Passive Shield | `actuallyHurt` | Their change comes after ours. The health loss is right, but on-hit effects and tool experience read the number before it |
| Mods that stop a death, such as Hardcore Revival | `die` | `die` never runs, so no kill effect and no soulbound handling, as it should be |
| Graves | `dropAllDeathLoot`, some at the start of `die` | They take the inventory before it is dropped. `SoulboundMixin` holds the soulbound pieces out of it until `die` is over, so they stay with the player |
| Additional Entity Attributes 2.2.5 | None | With the second set of mods it crashed the test world while refreshing attributes. No Forgeweave code was involved, and without it the crash was gone. It is left out of the table above |

Methods that Forgeweave adds to vanilla classes can share a name with another mod's. For `Item`, `ItemStack`, `Block` and `BlockState` the mixins put real methods in the class, because two mods that each add only a default interface method of one shape crash the game when it is called. The same goes for the interfaces added straight from `forgeweave.classtweaker`: `AddedMethods`, a mixin plugin, writes their methods into the classes when they load, and `AddedMethodsGameTests` checks that none is left out. If another mod's mixin adds a method of the same name and shape, one of the two is kept and both mods call it. Porting Lib is the library most likely to use the same names, and has no build for 26.4.1.
