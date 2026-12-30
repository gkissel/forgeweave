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
- `scripts/icons.mjs` puts the pictures of tools, armor and materials together from the mod's textures.
- `public/items/` has pictures of items and blocks taken in the running game, vanilla ones included. `src/data/pictures.json` lists where each one comes from. No Mojang texture file goes into the repository.
- `src/pages/` has the generated pages: materials, traits, modifiers, tools, armor, smeltery, levels, config and compatible mods. Their longer texts are the guide book's, read by lang key.
- `src/content/docs/` has the pages written by hand: home, getting started, tool planner, addons, Fabric, FAQ, download and credits.
- `scripts/check.mjs` runs after the build and checks every link, anchor and picture.

The build stops when a name, a tag text, a trait number, a config default, a cost or a load condition is missing or no longer reads the same way. The message names what to fix.

When a material has other numbers on one Minecraft version, its page shows both. When a shared recipe differs, such as a fuel, the build prints a warning and shows the reference version.

## Languages

The wiki is in English, Brazilian Portuguese (`/pt-br/`) and Simplified Chinese (`/zh-cn/`). `src/i18n/languages.json` lists them.

- Names and descriptions come from the mod's language files, `pt_br.json` and `zh_cn.json`. The build takes them from the release tag, plus newer lines from the checkout when the English text they translate has not changed. So a new translation shows up when it lands on `master`, without a release.
- A text the mod has no translation for stays in English, and its page shows Starlight's notice.
- The site's own phrases are in `src/i18n/<language>.json`, by their English text. The build stops when a page uses a phrase without a translation.
- Pages written by hand have a copy in `src/content/docs/<language>/`. A missing copy falls back to English with the notice.
- `src/data/names.<language>.json` has the game's own names of vanilla items and mobs.
- Config option texts are English in the mod's files, so that page stays partly in English.

## Files to edit by hand

- `src/data/names.json`: names of vanilla items that differ from their id, of tags and of other mods.
- `src/data/settings.json`: the reference version (the one with the most content), the recipes shown, which items stand for a tag such as `minecraft:logs`, the extra item pictures of the home page, and modifiers whose lang bullets do not state levels or slots.

A new Minecraft version shows up by itself once it has a release tag.

## Pictures of items

When a page shows an item that has no picture yet, the build prints a warning, and the page shows our own texture or the name instead. To take the missing pictures, run this on a machine with Java and `sway` or `xvfb-run`:

```sh
pnpm pictures   # about 4 minutes, opens no window
```

It starts the mod's screenshot harness, draws every item the way an inventory slot does, and fills `public/items/` again. Commit the result.

## Address

`astro.config.mjs` reads `WIKI_SITE` and `WIKI_BASE`, and falls back to `https://gkissel.github.io` and `/forgeweave`. For an own domain build with `WIKI_SITE=https://<domain> WIKI_BASE=/`. No page contains the address, so links do not change.

## Publishing

`.github/workflows/wiki.yml` builds and publishes the site at https://gkissel.github.io/forgeweave/:

- after the `Release` and `Release for Fabric` workflows finish, so new numbers appear without anyone touching the wiki;
- once a day, in case GitHub did not report a release;
- when a change under `wiki/` or to a language file of the mod lands on `master`;
- by hand from the Actions tab.

A pull request that touches `wiki/` builds the site and publishes nothing. A change under `wiki/` alone skips the mod's own CI. If a build fails, the site that is online stays as it was.
