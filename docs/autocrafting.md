# Autocrafting with the Casters

Applied Energistics 2 and Refined Storage 2 can order from a Seared Caster or an Alloy Caster, or from a Caster Hub, which passes each order on to one of the Casters in its wall. Both mods are optional. On Minecraft 26.1.2 Forgeweave works with Applied Energistics 2 from 26.1.10-beta on, and with Refined Storage from 3.0.0 on. Refined Storage numbers its builds for this Minecraft version 3.x, and this page means those where it says Refined Storage 2.

| | Applied Energistics 2 | Refined Storage 2 |
| --- | --- | --- |
| Tells the Caster what it wants | Yes | No, only the items it gives |
| The Caster uses | The cast and the alloy that make the pattern's result | The only cast that fits the items, or the default cast if several fit |
| Recipes for one Caster | Many | Many, as long as only one cast fits each |
| Results go back | Into the Pattern Provider | Into an Interface, or out through an Importer |
| A pattern that asks for more than comes out | Isn't taken | Is taken, and the task waits for the rest |

## Setting up Applied Energistics 2

1. Build the Caster into the wall of a smeltery or Seared Furnace, put the casts on its rack and give it fuel.
2. Put an ME Pattern Provider against the Caster's front.
3. Open the Caster's side settings and set the front to In and out. Push stays on, as it is by default.
4. Encode processing patterns and put them in the provider.

The provider needs a side that takes items in, so Input or In and out. Results leave through a side set to Output or In and out. On a side set to Input the orders work too, but the results go wherever the Caster's Output sides push them, and you have to bring them back into the network yourself.

## Setting up Refined Storage 2

1. Build the Caster into the wall of a smeltery or Seared Furnace, put the casts on its rack and give it fuel.
2. Put an Autocrafter against the Caster's front, facing the Caster. Set the front to Input.
3. Put an Interface with nothing set in it against a side set to Output, and connect it to the network. An Importer on that side works too.
4. Encode processing patterns and put them in the Autocrafter.

An Autocrafter gives the Caster the items of a pattern and doesn't say what they are for. The Caster looks for casts that make something of them:

- If one cast fits, it uses that one, whatever the default is.
- If several fit, it uses the default cast. 4 iron ingots with an ingot and a gear cast on the rack are such a case.
- If several fit and the default cast isn't one of them, it doesn't take the items.
- The built-in basin is a cast too. It fits anything worth a block or more, so 9 iron ingots fit both an ingot cast and the basin.

So give each recipe that fits several casts an Autocrafter and a Caster of its own, with only the cast it needs on the rack or with that cast as the default. An Alloy Caster tells alloys apart by their metals. If two alloys are made of the same metals, it makes the one picked on its screen.

## Ordering through a Caster Hub

A Pattern Provider or an Autocrafter against a Caster Hub reaches every Caster in the same multiblock. The setup is the same as at a Caster, and the Hub's front is already In and out. The results of all the Casters come out of the Hub's Output and In and out sides.

- One Caster gets the whole order. Set to Evenly, the Hub asks the least busy one first. Set to Fill first, it asks them from the top of the wall down. Either way it goes on to the next one if a Caster can't take the order.
- Applied Energistics 2 can use every cast in the wall. A gear pattern goes to a Caster with a gear cast, whichever that is.
- Refined Storage 2 doesn't say what it wants, so the topmost Caster that can use the items picks the cast for all of them. If the top one has an ingot cast as its default, 4 iron ingots come out as ingots, also when a Caster further down makes gears by default.
- Metals that make an alloy together always go to an Alloy Caster. While there is none, their items stay in the network.
- A Caster in a chunk that isn't loaded gets no orders. Casters added later take part as soon as they are in the wall.

## What to write on a pattern

Write what your core gives. The same ore gives a different amount on each core, and ingots always give the same.

| 2 raw iron on a | Give |
| --- | --- |
| Standard Core, or in a Seared Furnace | 3 iron ingots |
| Nether Core | 4 iron ingots |
| End Core | 5 iron ingots |
| Deep Core | 6 iron ingots |

- The result can be anything a cast on the rack makes, or a block from the built-in basin.
- For an alloy, put the metals in and the alloy out: 2 raw cobalt and 2 raw ardite give 3 manyullyn ingots on a Standard Core. That takes an Alloy Caster. Metal the alloy has no use for comes back out as the items it went in as.
- Patterns use items only. A Caster takes no fluid.
- Crafting table patterns go to a Molecular Assembler or to the Autocrafter itself, not to a Caster.

## When an order isn't taken

A Caster takes all the items of a pattern or none. While it takes none, they stay in the network, the crafting job waits and you can cancel it. It takes none when:

- no cast on the rack fits,
- less comes out than the pattern says, or one of its results never comes out (Applied Energistics 2 only),
- the smeltery is cold, or its fuel isn't hot enough for the metal,
- the output has no room, or the input is full,
- the smeltery is broken, or a redstone signal pauses the Caster,
- the Caster casts from the tank, or is switched off in the config,
- the items are metals of an alloy and only a Seared Caster is there (Refined Storage 2 only).

The job goes on by itself once the reason is gone.

## After an upgrade

A better core gives more than an old pattern says. The pattern keeps working, and the network stores the extra. It still uses as much ore as before, though: a job for 64 ingots on a pattern for 3 orders 22 crafts, so on a Nether Core you get 88 ingots. Encode the pattern again to use less ore.

With a weaker core, a pattern for the better one asks for more than comes out. With Applied Energistics 2 the Caster stops taking it, and the job waits until you cancel it and encode the pattern again. Refined Storage 2 can't be told: the Caster makes what it can, and the task waits for the rest until you cancel it.

## When something goes wrong halfway

The Caster keeps what it has already taken, and nothing is lost.

| What happens | What the order does |
| --- | --- |
| The fuel runs out | Waits in the Caster and goes on when there is fuel again. |
| Someone takes the cast off the rack | Waits, and so does metal that has already melted. The Caster says which cast is missing and works on other orders meanwhile. |
| The network is full | The results wait in the Caster's output. |
| The wall is broken | Waits until the wall is whole again. |
| The Caster is broken | Drops its items and keeps molten metal inside the block. The job can't finish without them, so cancel it and order again. |
| The Caster Hub is broken | The Casters finish what they have and keep the results. Put the Hub back and they come out. |

## Turning it off

Set `ae2Autocrafting` or `refinedStorageAutocrafting` to false in `config/forgeweave/compat-server.toml`. A Pattern Provider or an Autocrafter then treats a Caster like a chest: it puts the items in, and they go to the default cast.
