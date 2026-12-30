# Forgeweave wiki

The player wiki, built with [Astro](https://astro.build) and [Starlight](https://starlight.astro.build). It is not part of the mod: nothing here reaches the jar.

## Build it

You need Node 22.23.4 or newer and pnpm.

```sh
cd wiki
pnpm install --frozen-lockfile
pnpm tags     # fetches the release tags the pages are made from
pnpm dev      # http://localhost:4321/forgeweave/
pnpm build    # writes dist/
```

## Where the pages come from

- `scripts/extract.mjs` finds the newest `mc<version>-v<version>` tag of every Minecraft version, unpacks the mod's data from those tags and writes `src/data/generated/`. It never reads the working tree, so the site shows what is released.
- `scripts/icons.mjs` draws every picture from the mod's textures. A model that asks for a texture of another namespace gets no picture, so no Mojang texture gets in.
- `src/pages/` has the generated pages: materials, traits, modifiers, tools, armor, smeltery, levels, config and compatible mods. Their longer texts are the guide book's, read by lang key.
- `src/content/docs/` has the pages written by hand: home, getting started, tool planner, addons, Fabric, FAQ, download and credits.
- `scripts/check.mjs` runs after the build and checks every link, anchor and picture.

The build stops when a name, a tag text, a trait number, a config default, a cost or a load condition is missing or no longer reads the same way. The message names what to fix.

When a material has other numbers on one Minecraft version, its page shows both. When a shared recipe differs, such as a fuel, the build prints a warning and shows the reference version.

## Files to edit by hand

- `src/data/names.json`: names of vanilla items that differ from their id, of tags and of other mods.
- `src/data/settings.json`: the reference version (the one with the most content), the recipes shown, and modifiers whose lang bullets do not state levels or slots.

A new Minecraft version shows up by itself once it has a release tag.

## Address

`astro.config.mjs` reads `WIKI_SITE` and `WIKI_BASE`, and falls back to `https://gkissel.github.io` and `/forgeweave`. For an own domain build with `WIKI_SITE=https://<domain> WIKI_BASE=/`. No page contains the address, so links do not change.

## Publishing

`.github/workflows/wiki.yml` builds and publishes the site at https://gkissel.github.io/forgeweave/:

- after the `Release` workflow finishes, so new numbers appear without anyone touching the wiki;
- when a change under `wiki/` lands on `master`;
- by hand from the Actions tab.

A pull request that touches `wiki/` builds the site and publishes nothing. A change under `wiki/` alone skips the mod's own CI. If a build fails, the site that is online stays as it was.
