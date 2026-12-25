# Forgeweave and CC:Tweaked

With [CC:Tweaked](https://modrinth.com/mod/cc-tweaked) 1.113.1 or newer installed, computers and turtles can run a smeltery. CC:Tweaked is optional, and its 1.122.0 release needs NeoForge 21.1.265 or newer. Put a wired modem against a block and right-click the modem, or place the computer or turtle next to the block.

## What CC:Tweaked gives you already

CC:Tweaked adds its [inventory](https://tweaked.cc/generic_peripheral/inventory.html), [fluid_storage](https://tweaked.cc/generic_peripheral/fluid_storage.html) and [energy_storage](https://tweaked.cc/generic_peripheral/energy_storage.html) methods to any block that holds items, fluid or energy. Transfers follow the same rules as hoppers and pipes.

| Block | Methods | What it moves |
| --- | --- | --- |
| Smeltery cores | inventory, fluid_storage | Meltable items, 1 per slot. `pushFluid` into a core pours over it, which is how a core changes tier. It does not fill the smeltery, and `tanks()` on a core is empty. |
| Seared chute | inventory | The core's slots, while the smeltery is formed. |
| Seared drain | fluid_storage | The smeltery's or reservoir's fluids, while it is formed. |
| Seared duct | inventory, fluid_storage | The inventory is the filter slot. Only the fluid in the filter container passes, and nothing passes while the slot is empty. |
| Seared Caster | inventory, fluid_storage | Slots 1 to 9 take items the selected cast can cast, and slots 10 to 18 give the results. `tanks()` is the leftover fluid, which `pushFluid` empties. The side settings don't apply to a computer: it can do all of this even with every side set to Off. A computer can't select another cast. |
| Alloy Caster | inventory, fluid_storage | The same slots as the Seared Caster. Slots 1 to 9 take only what the picked alloy is made of, and a computer can't pick the alloy or the cast. `tanks()` is the fluid the alloy at work has no use for, which `pushFluid` empties. The fluids it does use stay out of reach. |
| Caster Hub | inventory, fluid_storage | Slot 1 takes items for every Caster in the same multiblock and always looks empty, because the items go straight into a Caster. The slots after it give the results, 9 for each Caster, from the top of the wall down. `tanks()` is the leftover fluid of all of them, which `pushFluid` empties. The side settings don't apply to a computer. |
| Seared tank | fluid_storage | Any fluid. |
| Energized tank | fluid_storage, energy_storage | A fuel sample. CC:Tweaked can read energy but not move it. |
| Casting table and basin | inventory, fluid_storage | Slot 1 takes a cast or part, slot 2 gives the result. The cast in slot 1 stays, and nothing moves while there is fluid in the block. |
| Seared furnace controller | inventory | Items to smelt, up to 16 per slot. Results come out of the same slot. |
| Pattern Chest and Part Chest | inventory | What the chest accepts by hand. |

The Seared Reservoir's controller has no methods of its own. Use a drain in its wall.

A drain, duct or chute loses these methods while its smeltery is broken and gets them back within about a second of the repair. The duct's filter slot stays. A wired modem switches itself off when nothing it touches has methods any more, so right-click a drain's or chute's modem again after the repair.

## What Forgeweave adds

None of these take arguments. Where a value does not exist, such as the size of an unformed smeltery, the method returns `nil`.

A smeltery core of any tier also has the type `forgeweave:smeltery`:

| Method | Returns |
| --- | --- |
| `isFormed()` | Whether the structure is complete. A gap in the top wall layer only makes the smeltery shorter, so `getSize()` shows it and `isFormed()` does not. |
| `getTier()` | `"standard"`, `"nether"`, `"end"` or `"deep"`. Works on an unformed core. |
| `getSize()` | `{ width, depth, height, capacity }`: the interior in blocks and the tank in mB. |
| `getFuel()` | `{ name, amount, temperature }`, as on the fuel gauge. `temperature` is 0 when the fluid is not a fuel. While an energized tank is on the gauge the table also has `energy` and `energyCapacity`. |
| `getFluids()` | A list of `{ name, amount }` from the bottom up. A drain pours the first one. |
| `getItems()` | A table from slot number to `{ name, count, progress, stalled }`. `progress` runs from 0 to 1. `stalled` means the item has melted but the tank is full. |

A faucet, type `forgeweave:faucet`:

| Method | Returns |
| --- | --- |
| `isPouring()` | Whether it is pouring. |
| `pour()` | Starts a pour. Returns whether the faucet is pouring, so `false` means an empty source or a target that takes nothing. Calling it during a pour changes nothing. |
| `stop()` | Ends a pour once the current 144 mB has landed. Returns `false` if there was none. |

A casting table or basin, both with the extra type `forgeweave:casting`:

| Method | Returns |
| --- | --- |
| `getCoolingProgress()` | 0 to 1 while the cast cools, otherwise `nil`. |

## Example

This keeps a smeltery loaded from a chest and casts ingots whenever there is iron to pour. It needs a core, a chest, a faucet and a casting table on one wired network, with an ingot cast in the table.

```lua
local core = peripheral.find("forgeweave:smeltery")
local faucet = peripheral.find("forgeweave:faucet")
local casting = peripheral.find("forgeweave:casting_table")
local chest = peripheral.find("minecraft:chest")

while true do
  if core.isFormed() then
    for slot in pairs(chest.list()) do
      chest.pushItems(peripheral.getName(core), slot)
    end

    local bottom = core.getFluids()[1]
    if bottom and bottom.name == "forgeweave:molten_iron" and bottom.amount >= 144 then
      faucet.pour()
    end
  else
    print("The smeltery is not formed")
  end

  casting.pushItems(peripheral.getName(chest), 2)
  sleep(1)
end
```

The chest takes the ingots back, so use a second chest if you do not want them melted again.

## Turtles and pocket computers

A turtle can use every method above on a block it touches, and it can carry Forgeweave tools. It cannot equip them: `turtle.equipLeft()` refuses, because CC:Tweaked equips only items with a `turtle_upgrade` entry. A datapack can add an entry, but Forgeweave ships none. The entry names an item and not a material, and CC:Tweaked by default does not wear a turtle's tool down, so the cheapest pickaxe would dig forever.

A pocket computer has no block next to it. Have it talk to a computer over `rednet`.

## Turning methods off

Forgeweave has no option for this. Add `forgeweave:smeltery`, `forgeweave:faucet` or `forgeweave:casting` to `disabled_generic_methods` in CC:Tweaked's server config.
