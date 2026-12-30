**This is a beta for Fabric.** Back up your world before you add it, and report what breaks on [GitHub](https://github.com/gkissel/forgeweave/issues).

It has the content of Forgeweave 1.3.5. You need Fabric Loader and Fabric API. Ids and saved data are the same as in the NeoForge version, and worlds from the earlier betas open as they are.

New since the second beta:

- Forgeweave is in Brazilian Portuguese: items, screens, tooltips and the whole guide book. Simplified Chinese has every text again. Most config descriptions are still in English.
- A filled Dusk Cage shows the mob's own name when it has one, such as "Dusk Cage (Fred)". The tooltip still says what kind of mob it is.
- Tool handles made of Murkiron give 2 traits they were missing. Duskgrasp puts 5 seconds of Darkness on what you hit. Dusksnare catches a mob that is not a boss in a Dusk Cage when a sneaking hit leaves it at 15% health or less. Tools you already have get both.
- A full set of heavy armor gives all the armor its pieces add up to. Many sets gain 1 armor: iron goes from 20 to 21 and diamond from 27 to 28. No set loses any.
- When 2 smelteries of different tiers share a wall, the shared blocks keep the look of the smeltery that formed first. They used to change back and forth.
- Dropped tools and parts keep their owner, pickup delay and position.
- The text of the `oreToIngotRatio` option says what the number does. Yields are the same.

What is missing or different compared with NeoForge:

- Materials and features that need a mod with no Fabric version for 1.21.1 are not there, such as those for Mekanism, Create or Applied Energistics 2. The 85 materials that need no other mod all are, and so are the ones for The Aether, Psi, Powah, Tech Reborn and a few others.
- The config screen opens from [Mod Menu](https://modrinth.com/mod/modmenu). Without it, edit the config files. They are the same files as on NeoForge.
- A datapack cannot change where Forgeweave's ores generate.
- A computer from CC: Tweaked cannot move fluids in or out of our tanks. It can read and control the smeltery, the faucet and the casting tables.
- When another mod pumps molten metal, it trades by the ingot: 144 mB in Forgeweave for a ninth of a bucket outside.
- Tooltips give knockback resistance the vanilla way, such as +0.13 where NeoForge says 1.25%.
