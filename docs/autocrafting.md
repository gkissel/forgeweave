# Autocrafting with the Casters

Applied Energistics 2 and Refined Storage 2 can order from a Seared Caster or an Alloy Caster, or from a Caster Hub, which passes each order on to one of the Casters in its wall. Both mods are optional. On Minecraft 26.1.2 Forgeweave works with Applied Energistics 2 from 26.1.10-beta on, and with Refined Storage from 3.0.0 on. Refined Storage numbers its builds for this Minecraft version 3.x, and this page means those where it says Refined Storage 2.

| | Applied Energistics 2 | Refined Storage 2 |
| --- | --- | --- |
| Tells the Caster what it wants | Yes | No, so the Caster looks it up in the Autocrafter's patterns |
| The Caster uses | The cast and the alloy that make the pattern's result | The same, unless two patterns turn the same items into different things |
| Results go back | Into the Pattern Provider | Into an Interface, or out through an Importer |

A Caster has every cast built in, so one Caster can make all of your patterns. The cast selected on its screen doesn't matter for them, with the one exception under Refined Storage 2.

## Setting up Applied Energistics 2

1. Build the Caster into the wall of a smeltery or Seared Furnace and give it fuel.
2. Put an ME Pattern Provider against the Caster's front.
3. Open the Caster's side settings and set the front to In and out. Push stays on, as it is by default.
4. Encode processing patterns and put them in the provider.

The provider needs a side that takes items in, so Input or In and out. Results leave through a side set to Output or In and out. On a side set to Input the orders work too, but the results go wherever the Caster's Output sides push them, and you have to bring them back into the network yourself.

## Setting up Refined Storage 2

1. Build the Caster into the wall of a smeltery or Seared Furnace and give it fuel.
2. Put an Autocrafter against the Caster's front, facing the Caster. Set the front to Input.
3. Put an Interface with nothing set in it against a side set to Output, and connect it to the network. An Importer on that side works too.
4. Encode processing patterns and put them in the Autocrafter.

An Autocrafter gives the Caster the items of a pattern and doesn't say what they are for. So the Caster looks for the pattern that takes just those items, in this Autocrafter and in all that are chained to it, and makes that pattern's result.

If two of these patterns take the same items and want different things, the Caster can't tell which one is meant. Then the cast selected on its screen decides for both. 4 iron ingots for a gear in one pattern and 4 iron ingots for 36 nuggets in another are such a case. Put the two in different Autocrafters that don't face each other, and each gets its own result. Both can stand against the same Caster, on two of its sides.

When the selected cast decides, an Alloy Caster still knows the alloy from its metals. If two alloys are made of the same ones, it makes the alloy picked on its screen. Metals of an alloy never come out as an ingot of each.

A new version of Refined Storage 2 may keep its patterns in a way the Caster can't read. It then writes one line in the log and uses the selected cast for every order. The metals of an alloy may then stay in the network, because on Minecraft 26.1.2 the Autocrafter hands over one kind of item at a time and the Caster can't tell what else is coming.

## Ordering through a Caster Hub

A Pattern Provider or an Autocrafter against a Caster Hub reaches every Caster in the same multiblock. The setup is the same as at a Caster, and the Hub's front is already In and out. The results of all the Casters come out of the Hub's Output and In and out sides.

- One Caster gets the whole order. Set to Evenly, the Hub asks the least busy one first. Set to Fill first, it asks them from the top of the wall down. Either way it goes on to the next one if a Caster can't take the order.
- A Seared Caster can take every pattern for a single metal, and an Alloy Caster every pattern for an alloy.
- If Refined Storage 2 has two patterns that the Caster can't tell apart, the topmost Caster that can use the items decides with its selected cast. The others then make the same, whatever they have selected.
- Metals that make an alloy together wait in the network while there is no Alloy Caster.
- A Caster in a chunk that isn't loaded gets no orders. Casters added later take part as soon as they are in the wall.

## Several networks at once

Applied Energistics 2, Refined Storage 2 and [Super Cool Calculator](super-cool-calculator.md) can all order from the same Caster or through the same Hub at the same time. The Caster notes which network each order came from. That network gets the results, and the others neither see nor get them, even if two have ordered the same ingots.

- Give each network a side of its own that lets items out: the Pattern Provider's side, one with a Refined Storage 2 Interface or Importer, and the calculator's side. Results for a network with no such side stay in the Caster.
- A chest, a hopper or a pipe next to the block belongs to no network and takes whatever comes out, so don't put one on an Output side.
- Whatever a hopper or a player put in belongs to nobody, and goes to the first side that takes it.
- Two networks of the same mod count as one. Give them Casters in different walls.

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
- Crafting table patterns go to a Molecular Assembler or to the Autocrafter itself, not to a Caster.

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

Set `ae2Autocrafting` or `refinedStorageAutocrafting` to false in `config/forgeweave/compat-server.toml`. A Pattern Provider or an Autocrafter then treats a Caster like a chest: it puts the items in, and they go to the selected cast.
