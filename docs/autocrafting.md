# Autocrafting with the Casters

Applied Energistics 2 can order from a Seared Caster or an Alloy Caster, or from a Caster Hub, which passes each order on to one of the Casters in its wall. The mod is optional. On Minecraft 26.3 Forgeweave works with Applied Energistics 2 from 26.3.1-alpha on. From 26.3.2-alpha on, Applied Energistics 2 itself needs NeoForge 26.3.0.100 or newer. On NeoForge 26.3.0.99 use Applied Energistics 2 26.3.1-alpha with GuideME 26.3.6-alpha.

The Pattern Provider tells the Caster what it wants. The Caster uses the cast and the alloy that make the pattern's result, and the results go back into the provider.

A Caster has every cast built in, so one Caster can make all of your patterns. The cast selected on its screen doesn't matter for them.

## Setting up Applied Energistics 2

1. Build the Caster into the wall of a smeltery or Seared Furnace and give it fuel.
2. Put an ME Pattern Provider against the Caster's front.
3. Open the Caster's side settings and set the front to In and out. Push stays on, as it is by default.
4. Encode processing patterns and put them in the provider.

The provider needs a side that takes items in, so Input or In and out. Results leave through a side set to Output or In and out. On a side set to Input the orders work too, but the results go wherever the Caster's Output sides push them, and you have to bring them back into the network yourself.

## Ordering through a Caster Hub

A Pattern Provider against a Caster Hub reaches every Caster in the same multiblock. The setup is the same as at a Caster, and the Hub's front is already In and out. The results of all the Casters come out of the Hub's Output and In and out sides.

- One Caster gets the whole order. Set to Evenly, the Hub asks the least busy one first. Set to Fill first, it asks them from the top of the wall down. Either way it goes on to the next one if a Caster can't take the order.
- A Seared Caster can take every pattern for a single metal, and an Alloy Caster every pattern for an alloy.
- Metals that make an alloy together wait in the network while there is no Alloy Caster.
- A Caster in a chunk that isn't loaded gets no orders. Casters added later take part as soon as they are in the wall.

## Hoppers and other networks

The Caster notes which items a network ordered, and gives them to that network only.

- A chest, a hopper or a pipe next to the block takes whatever comes out, so don't put one on an Output side.
- Whatever a hopper or a player put in belongs to nobody, and goes to the first side that takes it.
- Two ME networks count as one. Give them Casters in different walls.

## What to write on a pattern

Write what your core gives. The same ore gives a different amount on each core, and ingots always give the same.

| 2 raw iron on a | Give |
| --- | --- |
| Standard Core, or in a Seared Furnace | 3 iron ingots |
| Nether Core | 4 iron ingots |
| End Core | 5 iron ingots |
| Deep Core | 6 iron ingots |

- The result can be anything a cast makes, or a block from the basin.
- For an alloy, put the metals in and the alloy out: 2 raw cobalt and 2 raw ardite give 3 manyullyn ingots on a Standard Core. That takes an Alloy Caster. Metal the alloy has no use for comes back out as the items it went in as.
- Patterns use items only. A Caster takes no fluid.
- Crafting table patterns go to a Molecular Assembler, not to a Caster.

## When an order isn't taken

A Caster takes all the items of a pattern or none. While it takes none, they stay in the network, the crafting job waits and you can cancel it. It takes none when:

- no cast makes the result, or less comes out than the pattern says,
- the smeltery is cold, or its fuel isn't hot enough for the metal,
- the output has no room, or the input is full,
- the smeltery is broken, or a redstone signal pauses the Caster,
- the Caster casts from the tank, or is switched off in the config,
- the pattern is for an alloy and only a Seared Caster is there.

The job goes on by itself once the reason is gone.

## After an upgrade

A better core gives more than an old pattern says. The pattern keeps working, and the network stores the extra. It still uses as much ore as before, though: a job for 64 ingots on a pattern for 3 orders 22 crafts, so on a Nether Core you get 88 ingots. Encode the pattern again to use less ore.

With a weaker core, a pattern for the better one asks for more than comes out. The Caster stops taking it, and the job waits until you cancel it and encode the pattern again.

## When something goes wrong halfway

The Caster keeps what it has already taken, and nothing is lost.

| What happens | What the order does |
| --- | --- |
| The fuel runs out | Waits in the Caster and goes on when there is fuel again. |
| The network is full | The results wait in the Caster's output. |
| The wall is broken | Waits until the wall is whole again. |
| The Caster is broken | Drops its items and keeps molten metal inside the block. The job can't finish without them, so cancel it and order again. |
| The Caster Hub is broken | The Casters finish what they have and keep the results. Put the Hub back and they come out. |

## Turning it off

Set `ae2Autocrafting` to false in `config/forgeweave/compat-server.toml`. A Pattern Provider then treats a Caster like a chest: it puts the items in, and they go to the selected cast.
