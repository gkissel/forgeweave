# Autocrafting with the Casters

Applied Energistics 2 can order from a Seared Caster or an Alloy Caster. It says what it wants, and the Caster picks the cast that makes it, and the alloy if it is one. The default cast doesn't matter, so one Caster can serve many patterns.

Applied Energistics 2 is optional. Forgeweave works with 19.2.17 or newer.

## Setting it up

1. Build the Caster into the wall of a smeltery or Seared Furnace, put the casts on its rack and give it fuel.
2. Put an ME Pattern Provider against the Caster's front.
3. Open the Caster's side settings and set the front to In and out. Push stays on, as it is by default.
4. Encode processing patterns and put them in the provider.

The provider needs a side that takes items in, so Input or In and out. Results leave through a side set to Output or In and out. On a side set to Input the orders work too, but the results go wherever the Caster's Output sides push them, and you have to bring them back into the network yourself.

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
- Crafting table patterns go to a Molecular Assembler, not to a Caster.

## When an order isn't taken

A Caster takes all the items of a pattern or none. While it takes none, they stay in the network, the crafting job waits and you can cancel it. It takes none when:

- the cast isn't on the rack,
- less comes out than the pattern says, or one of its results never comes out,
- the smeltery is cold, or its fuel isn't hot enough for the metal,
- the output has no room, or the input is full,
- the smeltery is broken, or a redstone signal pauses the Caster,
- the Caster casts from the tank, or is switched off in the config.

The job goes on by itself once the reason is gone.

## After an upgrade

A better core gives more than an old pattern says. The pattern keeps working, and the network stores the extra. It still uses as much ore as before, though: a job for 64 ingots on a pattern for 3 orders 22 crafts, so on a Nether Core you get 88 ingots. Encode the pattern again to use less ore.

With a weaker core, a pattern for the better one asks for more than comes out. The Caster stops taking it, and the job waits until you cancel it and encode the pattern again.

## When something goes wrong halfway

The Caster keeps what it has already taken, and nothing is lost.

| What happens | What the order does |
| --- | --- |
| The fuel runs out | Waits in the Caster and goes on when there is fuel again. |
| Someone takes the cast off the rack | Waits, and so does metal that has already melted. The Caster says which cast is missing and works on other orders meanwhile. |
| The network is full | The results wait in the Caster's output. |
| The wall is broken | Waits until the wall is whole again. |
| The Caster is broken | Drops its items and keeps molten metal inside the block. The job can't finish without them, so cancel it and order again. |

## Turning it off

Set `ae2Autocrafting` to false in `config/forgeweave/compat-server.toml`. A Pattern Provider then treats a Caster like a chest: it puts the items in, and they go to the default cast.
