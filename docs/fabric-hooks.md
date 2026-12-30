# Gameplay hooks on Fabric

Most traits and modifiers run on events and item methods that NeoForge adds to the game. This page lists the ones Forgeweave uses, where the Fabric build gets each one, and what differs. `docs/fabric-port.md` explains how shared code compiles for Fabric.

Shared code does not know about any of this. It listens on `NeoForge.EVENT_BUS` and overrides methods such as `damageItem`, and on Fabric those names are classes under `fabric.event` and `fabric.item`. The NeoForge build has not changed.

## How the order was found

NeoForge is LGPL, so nobody read its patches. Its event classes document when each event is meant to fire. Everything finer, such as which event comes first and what number a listener reads, was measured: `HookParityGameTests` plays 38 scenes, makes 260 checks and writes down each event with its numbers. The answers in that file were recorded on NeoForge 21.1.248. Both loaders run the same file and have to give the same answers.

```
./gradlew :runGameTestServer    # all GameTests, NeoForge 1.21.1 cannot pick some
./gradlew :fabric:runFabricGameTest -PfwTests='forgeweave:hookparitygametests.*'
```

When NeoForge changes an answer in a later version, the NeoForge run fails first. Record the new answer, then make the mixin match.

## Events

"Step" is where vanilla is when the event fires.

| Event | What our handlers read or change | Step | Fabric route |
| --- | --- | --- | --- |
| `LivingIncomingDamageEvent` | Amount, cancel, armor reduction, cooldown length (`CombatSeams`, `SpearThrust`) | `hurt`, after the immunity checks, before the shield | Mixin |
| `LivingShieldBlockEvent` | Damage blocked (`BlockingXpSeam`, `ToolItem`) | In `hurt`, for every blow worth more than nothing, with whether a shield covers it. Before the shield wears. A listener that blocks less does not make the shield wear less | Mixin |
| Armor reduction functions | Armor penetration and armor past vanilla's cap | Around `CombatRules.getDamageAfterAbsorb`. Listeners can see a result below 0, and the game then takes 0 | Mixin |
| `LivingDamageEvent.Pre` | Damage after armor, Resistance and Protection | In `actuallyHurt`, before absorption | Mixin, in `LivingEntity` and `Player` |
| `LivingKnockBackEvent` | Strength, direction, cancel | Start of `knockback`, before resistance | Mixin |
| `LivingDeathEvent` | Kill credit, experience ledger | Start of `die`, last of the blow | Mixin, in `LivingEntity`, `Player` and `ServerPlayer` |
| `LivingExperienceDropEvent` | Amount | Inside the death drops, before `LivingDropsEvent` | Mixin |
| `LivingDropsEvent` | Adds and removes drops (soulbound, cognizant dust) | After everything is gathered, before any of it is in the world | Mixin |
| `LivingDamageEvent.Post` | On-hit effects that have not run yet | End of `actuallyHurt`, before the knockback and the death. Its number is what health lost, without absorption. Also for a fully blocked blow | Mixin |
| `LivingHealEvent` | Amount | Start of `heal` | Mixin |
| `LivingFallEvent` | Distance, multiplier, cancel | Start of `causeFallDamage` | Mixin |
| `LivingJumpEvent` | Adds speed (slime blocks), ends a double jump | End of the jump | Mixin, in 5 classes |
| `LivingVisibilityEvent` | Multiplies how visible a wearer is | Before the final clamp to 0 to 10 | Mixin |
| `LivingEntityUseItemEvent.Tick` | Cancel, ticks left | Before each tick of use | Mixin |
| `LivingEntityUseItemEvent.Stop` | Tells the server of a loaded crossbow | Before the item hears that it was let go of | Mixin |
| `LivingBreatheEvent` | Swimming in a slime channel | In `baseTick`, after the entity knows its fluids and before air is counted | Mixin |
| `LivingEquipmentChangeEvent` | Shield attributes | When the change is noticed | Fabric API `EQUIPMENT_CHANGE` |
| `AttackEntityEvent` | Swing charge | Start of `Player.attack`, before `onLeftClickEntity` | Mixin |
| `CriticalHitEvent` | Multiplier | When vanilla decides on a critical hit | Mixin |
| `PlayerEvent.BreakSpeed` | Speed, with the block's position | After everything vanilla counts | Mixin |
| `BlockEvent.BreakEvent` | Area mining | Before the block goes | Fabric API `PlayerBlockBreakEvents.BEFORE` |
| `BlockDropsEvent` | Drops and experience | Block gone, nothing spawned yet | Mixin |
| `PlayerXpEvent.PickupXp`, `XpChange` | Orb value, points | Before the orb is taken; start of `giveExperiencePoints` | Mixin |
| `ProjectileImpactEvent` | Cancel (battlesign) | Before the hit is handled. A refused hit ends an arrow's flight for that tick | Mixin, in 7 classes |
| `EntityTeleportEvent` | Cancel (enderference), fall reset | Before vanilla looks for a safe spot, with the target it wants | Mixin, in 7 classes |
| `ItemExpireEvent` | Extra life (slime channels) | When a dropped item's time is up | Mixin |
| `EntityJoinLevelEvent` | Copies what was set on a dropped tool or part, or cancels an empty one (`IndestructibleItemEntity`) | Before the entity that takes a dropped item's place enters the level, and only for that one | Posted in `FabricCallbacks` |
| `RightClickBlock`, `RightClickItem`, `EntityInteract`, `EntityInteractSpecific` | Cancel, leave out the block or the item | Before the block, the item or the entity hears of the click | Mixin, client and server |
| `PlayerTickEvent.Pre`, `Post` | | Start and end of `Player.tick` | Mixin |
| `EntityTickEvent.Pre` | Reflected tridents | Before both halves of an entity's tick | Mixin |
| `LevelTickEvent.Post` | Tree felling | End of a level's tick | Fabric API `END_WORLD_TICK` |
| `EntityEvent.EntityConstructing` | Slime channel swimming | End of the `Entity` constructor | Mixin |
| `PlayerLoggedInEvent`, `PlayerLoggedOutEvent`, `Clone` | Saved health, soulbound, guide book | | Mixin in `PlayerList`; Fabric API `COPY_FROM` |

Fabric API also has `ALLOW_DAMAGE`, `AFTER_DAMAGE`, `UseBlockCallback` and `UseItemCallback`. They do not fit: the damage ones cannot change a number, and a click refused on the client either never reaches the server or swings the arm.

## Item and block methods

These are added to `Item`, `ItemStack`, `Block` and `BlockState`. The mixins ask only items whose class overrides one of them (`ItemHooks.answers`). Every other item, from vanilla or another mod, stays on vanilla's path.

| Method | Used for | Fabric route |
| --- | --- | --- |
| `damageItem` | Durability loss, never breaking | Mixin in `ItemStack.hurtAndBreak` |
| `getDefaultAttributeModifiers` | Attack, armor and speed from the stack. A stack's own component wins | Mixin in `ItemStack.forEachModifier` |
| `getEnchantmentLevel`, `getAllEnchantments` | Enchantments a modifier grants, in play and in loot tables | Mixin in `EnchantmentHelper` and `MatchTool` |
| `supportsEnchantment` | Table and anvil | Fabric API `ALLOW_ENCHANTING` |
| `isRepairable` | No repair in the crafting grid or grindstone | Mixin |
| `canPerformAction` | Sweeping; cutting like shears in loot tables | Mixin |
| `getSweepHitBox` | The glaive's sweep, which also reaches as far as the player can hit | Mixin |
| `onLeftClickEntity`, `onItemUseFirst`, `onStopUsing` | Draconic area damage, dousing campfires, lowering a shield | Mixin |
| `hasCustomEntity`, `createEntity` | Dropped tools that cannot be destroyed | Mixin in `ServerLevel` |
| `makesPiglinsNeutral` | Gilded armor | Mixin |
| `isEnderMask` | Guarded gaze | Mixin |
| `canDisableShield` | Which weapons take a raised shield down | Mixin |
| `canElytraFly`, `elytraFlightTick` | Gliding with a chestplate | Fabric API `EntityElytraEvents` |
| `onEntitySwing` | The spear's own arm movement | Mixin |
| `getArmorTexture` | Armor drawn from its materials | Mixin |
| `shouldCauseReequipAnimation`, `shouldCauseBlockBreakReset` | No arm dip or restart when durability changes | Fabric API, `FabricItem` |
| `getBeaconColorMultiplier`, `isStickyBlock`, `canConnectRedstone` | Clear glass, coloured slime, redstone beside our blocks | Mixin |
| `getToolModifiedState` | What a hoe, a shovel and an axe make of a block, for the mattock and area tools | Vanilla's own lists, which Fabric API adds to |

Whether a tool can harvest a block is a vanilla method on 1.21.1 and needs no hook. Forgeweave's worn effects run on `PlayerTickEvent` and vanilla's `inventoryTick`.

## Fluids

On NeoForge 1.21.1 our fluids carry whatever is in them the way water does. Players and mobs wade, sink and swim up at water's speeds, and dropped items float. Vanilla knows only water and lava, so on Fabric our fluids are in two fluid tags, and mixins in `fabric.platform.mixin` have vanilla's water code answer for them.

| Tag | Fluids | Current | Swimming, drowning | Mobs |
| --- | --- | --- | --- | --- |
| `forgeweave:moves_like_water` | Blood, deep blood, molten dragon breath, blue and purple slime | As strong as water's | Both, and what breathes under water drowns too | Swim up |
| `forgeweave:moves_like_lava` | The molten ones | As strong as lava's | Neither. Lost breath does not come back in it | Sink |

A fall ends softly in all of them, as in lava. `movingInMoltenMetal` and `movingInBlood` compare the paths of an item, a cow and a player with NeoForge's to 4 decimals. A player walks 0.63 blocks in the first 10 ticks on both. `BootGameTests` checks that each fluid is in the tag its type asks for.

## Known differences

- A critical hit reports vanilla's 1.5 to listeners even when another mod changes that constant. The damage dealt is right, but Forgeweave's flat bonuses are then worked out against 1.5.
- Canceling `BlockDropsEvent` does not hold back what a block spawns besides items and experience, such as an infested block's silverfish. Forgeweave never cancels it.
- `EntityTickEvent` skips entities that ride another one.
- `BlockEvent.BreakEvent` fires on the server only, and not for a break vanilla refuses. NeoForge fires it already canceled then, and our handler ignores those.
- A listener cannot move the target of an ender pearl.
- An item that wants its own entity gets it at the end of the tick it was dropped in. Owner, thrower, pickup delay, position and stack are read then, as on NeoForge.
- `ItemEntity.lifespan` is a field on NeoForge. Here `ItemLifespan` holds the number, and `calls.txt` rewrites the lines that name the field. `DroppedItemLifeGameTests` compares the two.
- A blow of infinite damage kills on Fabric, as in vanilla. On NeoForge 21.1.248 it does nothing to a target without armor.
- Vanilla's own hoe does not till a block from below. On NeoForge it does.

On 1.21.1 `LivingHealEvent` fires for all healing, food and time included, since vanilla has a single method for it.

## Living with other mods

The mixins use MixinExtras and never `@Overwrite` or `@Redirect`. Where two mods wrap the same call, both run. Where a hook has nothing to say, the value passes through as it came.


The built jar was started on a dedicated server with the 50 mods of `scripts/compat/packs/fabric-popular.txt` on 2026-12-28, among them Lithium, Veinminer, Carry On, Universal Graves, Traveler's Backpack, Waystones and Polymer. All mixins applied.

A client then played on that server with the same mods (`play.py modpack`). Every station and the smeltery open and look right beside JEI, Jade, Sodium, Iris and the inventory mods. With Universal Graves a soulbound tool stays with the player and the grave gives every other piece back once. A tool stays as it is in a Traveler's Backpack, and Carry On moves a Tool Station. With Veinminer, one of our iron pickaxes takes a vein of 10 ores as vanilla's does.

What to expect from the mods most likely to meet these hooks:

| Mod | Where we meet | What happens |
| --- | --- | --- |
| Better Combat | `Player.attack`, `isSweepAttack`, `knockback` | It calls `Player.attack` for each target, so every trait runs for each. Vanilla-style sweeps are off for swords by its own setting |
| Mods on Puzzles Lib, Collective or Balm | Nearly all the same methods | Both sides run. Puzzles Lib gathers drops and pays ore experience in its own way, so drops are held from `playerDestroy` and `dropAllDeathLoot` on, at the point where they enter the world |
| Pufferfish's Attributes and Skills | Armor, healing, mining speed, experience | Both apply. Which one goes first depends on mixin load order |
| Mods that change damage after Protection, such as Passive Shield | `actuallyHurt` | Their change comes after ours. The health loss is right, but on-hit effects and tool experience read the number before it |
| Mods that stop a death, such as Hardcore Revival | `die` | `die` never runs, so no kill effect and no soulbound handling, as it should be |
| Graves | `dropAllDeathLoot`, some at the start of `die` | They take the inventory before it is dropped. `SoulboundMixin` holds the soulbound pieces out of it until `die` is over, so they stay with the player |

Methods that Forgeweave adds to vanilla classes can share a name with another mod's. For `Item`, `ItemStack`, `Block` and `BlockState` the mixins put real methods in the class, because two mods that each add only a default interface method of one shape crash the game when it is called. The same goes for the interfaces added straight from `forgeweave.classtweaker`: `AddedMethods`, a mixin plugin, writes their methods into the classes when they load, and `AddedMethodsGameTests` checks that none is left out. If another mod's mixin adds a method of the same name and shape, one of the two is kept and both mods call it. Porting Lib is the library most likely to use the same names.
