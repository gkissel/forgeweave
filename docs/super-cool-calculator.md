# Forgeweave and Super Cool Calculator

With [Super Cool Calculator](https://www.curseforge.com/minecraft/mc-mods/scc-super-cool-calculator) (SCC) 1.7.3 or newer installed, an SCC network can order casts and alloys from a Seared Caster and an Alloy Caster, or from all of them through a Caster Hub. SCC is optional.

## Setting it up

1. Put the Caster in the wall of a finished smeltery or Seared Furnace that has fuel or energy.
2. Put the casts on the Caster's rack. It holds 8, and the basin is always there.
3. Place a Processing Calculator that faces the Caster and is connected to the network.
4. On the Caster's screen, open the side settings and set the side that touches the calculator to In and out.

Then order from the terminal as usual.

## What the network can order

| Order | Needs |
| --- | --- |
| An ingot, nugget, plate, gear or tool part | A Seared Caster with that cast on its rack |
| A block | Any Seared Caster. It uses the built-in basin |
| An alloy ingot, or anything else cast from an alloy | An Alloy Caster with that cast on its rack |
| An alloy block | Any Alloy Caster |

An order names its cast and its alloy. The default cast and the alloy picked on the screen stay as they are, and hoppers keep using them.

Ore gives as much as the core allows: 1.5 times its metal under a Standard Core or in a Seared Furnace, 2 times under a Nether Core, 2.5 times under an End Core and 3 times under a Deep Core. SCC plans with the core the Caster has.

The network makes whole casts only, so it can make a few more than you asked for. 3 blocks of gold from raw gold under a Nether Core come out as 4, because 9 raw gold make exactly 2 blocks.

Orders use ores, raw ores, dusts, ingots, nuggets, gems and blocks, and items like sand that have no such form. SCC never melts tools, armor, doors, anvils or anything else that was made from a metal. You can still melt those by hand or with a hopper.

## Ordering through a Caster Hub

A Processing Calculator facing a Caster Hub reaches every Caster in the same multiblock. The Hub's front is already In and out. The results of all the Casters come out of the Hub's sides that are set to Output or to In and out.

The network sees one machine that has the casts from every rack. An order is a number of runs, and each run goes to one Caster that has the cast. Set to Evenly, the Hub picks the least busy one. Set to Fill first, it goes from the top of the wall down. An alloy goes to an Alloy Caster.

SCC works on one order at a time at each machine, and the whole Hub is one machine to it. For two orders at the same time, put a second Hub with its own Processing Calculator in the wall. Both reach the same Casters.

If you break a Caster in the middle of an order, the smeltery has a hole in its wall and stands still. Put a Caster or a brick there and the other Casters go on. The items it was melting drop where it stood, and the network sends as many again to a Caster with that cast.

## When an order doesn't run

| What SCC says or does | Why |
| --- | --- |
| Missing: 1x Gear Cast in a Seared Caster | No Caster on the network has that cast on its rack. A cast in the network's storage doesn't count. |
| The order starts, but no machine takes it | The smeltery is too cold or out of fuel, the Caster casts from the tank, or its side is set to Off or Output, or a redstone signal stops it. Nothing goes into the Caster until that is fixed, and then the order goes on. |
| The order stops halfway | The Caster's screen says why. If somebody took the cast off the rack, put it back. |
| Results stay in the Caster | The network's storage is full, or the side is set to Input. |
| A slow order uses more items than it should, or fails near the end | SCC waits 1 minute for the next result and then takes the rest for lost, so it sends more. That happens when one melt takes longer, like a block of emerald over lava. Set a longer Order patience at the Calculator Controller, or use a hotter fuel. |

If you break a Caster in the middle of an order, the items it was melting and its casts drop. If you break a Hub, the Casters finish what they have and keep the results until the Hub is back. SCC may call the order failed by then, but the results still go to the network. Metal that had already melted stays in the block you pick up.

## What it doesn't do

- SCC can't order molten metal from a smeltery. Its API has no way to describe a recipe that gives a fluid.
- SCC doesn't pour at a casting table or basin, because it leaves the cast in the table and can't find it for the next order. It doesn't make casts either. Pour those by hand.
- A calculator can't take a Caster's leftover fluid, since it belongs to the casts still to come. A pipe can.

## Materials

SCC's metals make parts too. They work with the orders turned off, and only exist while SCC is installed.

| Material | From | How | Tools get | Armor gets |
| --- | --- | --- | --- | --- |
| Stellar Steel | Stellar Steel Ingot | Cast. Needs Molten Magma or hotter | Energized II | Star Hull |
| Stellar Neutronium | Neutronium | Cast. Needs Molten Brimspar or hotter | Kinetic II | Heavy |
| Stellar Dark Matter | Dark Matter | Cast. Needs Molten Pyrealloy | Soul Rend III | Voidward II |
| Star Shard | Star Shard | Part Builder | Keen Edge | No armor |

Star Hull takes 5% off fire and explosion damage per piece, 20% for a full set. A full set also takes no fall damage under the open sky at night.

A Stellar Exo piece, Blade, Drill or Bow melts into 288 mB of Molten Stellar Steel, which is 2 ingots. The netherite, the star tier and the modules in it are lost. An order from the network never melts one.

Stellar Modules don't go on Forgeweave armor. SCC has no way for another mod's armor to take them.

## Turning it off

Set `sccOrders` to `false` in `config/forgeweave/compat-server.toml`. The Casters then treat a calculator like a hopper: everything goes into the default cast. Restart the game afterwards, or SCC won't read Forgeweave's melting and casting recipes from JEI or EMI again.
