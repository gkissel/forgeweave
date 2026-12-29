**This is a beta for Fabric.** Back up your world before you add it, and report what breaks on [GitHub](https://github.com/gkissel/forgeweave/issues).

It has the content of Forgeweave 1.3.3. You need Fabric Loader and Fabric API. Ids and saved data are the same as in the NeoForge version.

What is missing or different compared with NeoForge:

- Materials and features that need a mod with no Fabric version are not there, such as those for Mekanism, Draconic Evolution or Applied Energistics 2. The materials that need no other mod all are.
- The config screen opens from [Mod Menu](https://modrinth.com/mod/modmenu). Without it, edit the config files. They are the same files as on NeoForge.
- JEI shows Forgeweave's crafting recipes on a server only if the server has JEI too.
- A computer from CC: Tweaked cannot move fluids in or out of our tanks. It can read and control the smeltery, the faucet and the casting tables.
- When another mod pumps molten metal, it trades by the ingot: 144 mB in Forgeweave for a ninth of a bucket outside.
- With a graves mod such as Universal Graves, a soulbound tool goes into the grave with your other items. It comes back whole when you open the grave.
- Tooltips give knockback resistance the vanilla way, such as +0.13 where NeoForge says 1.25%.
