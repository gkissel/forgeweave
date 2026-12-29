# Repository guidance

## Agent skills

### Issue tracker

Issues are tracked in GitHub Issues for `gkissel/forgeweave`. See `docs/agents/issue-tracker.md`.

### Triage labels

The repository uses the standard `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, and `wontfix` labels. See `docs/agents/triage-labels.md`.

### Domain docs

This is a single-context repository. See `docs/agents/domain.md`.

## Agent worktree hygiene

Worktrees under `.claude/worktrees/` are ~250 MB–1.4 GB each and pile up fast. **After merging an agent's PR, the coordinating session removes that agent's worktree** (`git worktree remove --force .claude/worktrees/agent-<id> && git worktree prune`). Removal criterion for sweeps: working tree clean AND the branch's PR is merged (check `gh pr list --state merged --head <branch>`). This repo squash-merges, so `git merge-base --is-ancestor` can NEVER prove a branch merged — don't use it. Keep dirty or PR-less worktrees and report them instead.

## Upstream reference code

Real Tinkers' Construct source (MIT) is available for reading while implementing Forgeweave. Local read-only clones:

| Path | Branch | Pinned commit | Use for |
| --- | --- | --- | --- |
| `~/development/minecraft/references/tinkers-1.12` | `1.12` | `c01173c0408352c50a2e8c5017552323ce42f5b4` | **Feature target.** Gameplay behavior, stat math, traits, station flows, and M1 asset derivation all follow this generation. |
| `~/development/minecraft/references/tinkers-1.20` | `1.20.1` | `b98c7867f7fcb66d3f60a90d30deeeae26ec032f` | Modern API idioms only: registries, data components, networking, datagen, GameTests on recent Forge — adapt patterns, not features. |
| `~/development/minecraft/references/mantle-1.12` | `1.12` | `340a386af51a97efaac0e71a3f1ff87fb267efe9` | **The 1.12 book engine.** [Mantle](https://github.com/SlimeKnights/Mantle), MIT, the SlimeKnights library `GuiBook` and its chrome art live in; the guide book's geometry, navigation, and `derived/gui/book/{book,bookfront}.png` follow it (issue #430). NOTICE.md rows per derived file, same rules as the Tinkers' clones. |
| `~/development/minecraft/references/tool-leveling-1.12` | `master` | `5d7a2c96801fc539397e94bd9da671aa293b484e` | **Feature target for M7.** [Tinkers' Tool Leveling](https://github.com/SlimeKnights/TinkerToolLeveling) by boni/SlimeKnights, **MIT — direct port allowed**, `NOTICE.md` rows per derived file (code and the `sounds/chime.ogg` asset alike), same rules as the Tinkers' clones. Tools gain XP from intended use; each level grants a modifier slot. Note it has **no armor code** — M7's armor leveling is original Forgeweave design, not derived from here (docs/SCOPE.md § Milestone 7, D-M7-2). |
| `~/development/minecraft/references/spartan-weaponry-1.12.2` | `1.12.2` | `af87ea162cc043f1ea4236e5da5e723c600001ed` | **Not Tinkers'. Historical only.** [Spartan Weaponry](https://github.com/ObliviousSpartan/SpartanWeaponry), **Apache-2.0, not MIT.** Issue #375 derived the katana and scimitar blade art from it; the 16px Forged batch (2026-09-05) replaced every one of those files with original art, so nothing ships from this clone any more and nothing new may derive from it. `licenses/APACHE-2.0-SpartanWeaponry.txt` stays as the record. |
| `~/development/minecraft/references/taiga-1.12` | `master` | `4ba49b23a3683146e0164a55df0a11f4dfc1abf5` | **Inspiration only — GPL-3.0, never derive code or assets.** [TAIGA](https://somegit.dev/TAIGA/TAIGA) ore/alloy/trait roster, M6 sizing reference (see `docs/research/tic2-addon-ecosystem.md`). |
| `~/development/minecraft/references/plustic-1.12` | `1.12` | `107f2b7196961b87b7a4db559ff0c703b68067a9` | **Inspiration only — Apache-2.0, not derivation-eligible under ADR-0003.** [PlusTiC](https://github.com/TeamDman/PlusTiC) conditional per-mod material registration and modded-metal stat presets (M6/M8). |
| `~/development/minecraft/references/moar-tinkers-1.12` | `master` | `afdb44afd1a753b66339ca5c1a893cbda4714105` | **Inspiration only — license unresolved, treat as all-rights-reserved.** [Moar Tinkers](https://github.com/MinecraftModDevelopmentMods/MoarTinkers) ~63 cross-mod material roster and per-mod gating (M6/M8). |
| `~/development/minecraft/references/tinkers-evolution-1.12` | `1.12.2` | `bcdabe00b58b2eed49f074a0bd8c57c3af4d8a8a` | **Inspiration only — MIT text plus a "Good, not Evil" clause (JSON-license pattern), so not plain MIT and not derivation-eligible under ADR-0003.** [Tinkers' Evolution](https://github.com/phantamanta44/tinkers-evolution) 97-material / 30-mod integration roster and trait catalogue (M6/M8). |

Rules (see ADR-0003 and CONTEXT.md):

- Forgeweave is a **new independent implementation** whose feature set stays close to the 1.12.2 generation. The 1.20 branch never sets feature scope.
- The 1.20 pin moved on 2026-09-18 from `de26560d26c15edf93e6078520202d1c0518394e` to the commit in the table, to pick up upstream's armor stand preview and current Modifier Worktable. `NOTICE.md` rows written before that date keep the old hash: a row names the commit its file was derived from, which is not always the current pin.
- Reading upstream code is always fine. Any file **derived** from either Tinkers' branch (code or asset) gets a `NOTICE.md` row — Forgeweave path, upstream path, pinned commit above, MIT — in the same PR.
- No shipped file derives from the Spartan Weaponry clone any more (see its row). Deriving from it again would need a maintainer decision, a `NOTICE.md` row *and* an entry in the modification notice in `licenses/APACHE-2.0-SpartanWeaponry.txt`, because Apache-2.0 unlike MIT requires shipping the license text and marking modified files.
- The TAIGA, PlusTiC, Moar Tinkers, and Tinkers' Evolution clones are **inspiration-only**: read the designs, then write our own code, text, and art. Nothing is ever derived from them — no NOTICE.md rows exist for them because no file may need one. Same rule as Construct's Armory (LGPL, never cloned).
- All identifiers, file names, and player-facing text use Forgeweave vocabulary; never "tinker"/"tic" (CONTEXT.md avoided terminology).
- If the clones are missing, re-create them: `git clone --depth 1 --branch <branch> https://github.com/SlimeKnights/TinkersConstruct.git <path>` (or `.../SlimeKnights/Mantle.git` for the Mantle row, `.../SlimeKnights/TinkerToolLeveling.git` for the tool-leveling row) and checkout the pinned commit.

## 1.12 parity is the default (maintainer directive)

For any feature that exists in Tinkers' Construct 2 (the 1.12 clone), the default is **1:1 parity**: derive its actual textures (blocks, items, GUIs — never freshly-authored approximations when upstream art exists) and mirror its implementation semantics (layouts, slot positions, behaviors, magnitudes), adapted only as far as modern NeoForge APIs force. The 1.20 clone is a fallback reference for how upstream itself adapted a mechanic to modern Minecraft — not an alternative design source. Deviations require an explicit maintainer decision recorded in the PR; "close enough" substitutions have repeatedly failed playtest review.

## Derived texture organization

All upstream-derived art lives under `assets/forgeweave/textures/derived/` (`derived/item/`, `derived/tools/`, `derived/block/`, `derived/gui/`), one `NOTICE.md` row per file. Freshly-authored/original art lives in the standard `textures/item|block|gui` folders alongside it.

**Issue #796 changed what "M9 executes by replacing/emptying the `derived/` tree" means.** Forgeweave now ships two art sets: **Forged** (new original art by the maintainer's designer, the default) and **Legacy** (the art Forgeweave shipped before #796, mostly 1.12-derived plus a few Spartan Weaponry files, available as a built-in resource pack -- see `ForgeweaveResourcePacks` -- under `src/main/resources/resourcepacks/legacy/assets/forgeweave/...`, mirroring `assets/forgeweave/...`'s own paths so it overrides by path). A file under `assets/forgeweave/textures/derived/...` is no longer a reliable signal that the shipped pixels are upstream-derived: as each Forged sprite lands, it overwrites the file at its normal default path, and the old derived file it replaced moves to the same relative path under the Legacy pack instead (its `NOTICE.md` row moves with it -- see that file's `#796` rows for the pattern). The `derived/` folder name and path stay put for every file regardless of which set currently owns the pixels there, so the folder now means "this path is where a licensing note would go if the currently-shipping pixels needed one" rather than "these pixels are derived." M9 (the original-asset rewrite) is superseded by this per-file, incremental Forged rollout -- see the M9 row in `docs/SCOPE.md`'s milestone table, dated 2026-08-28.

**Two constraints on the art sets (maintainer directive, 2026-09-05).** The sprite standard is **16x16** and is not changing: no 32px renders, whatever the designer's source resolution. And the Legacy pack is **Tinkers'-native art only**, from either clone: it may override a file only where the pre-Forged pixels came from Tinkers' Construct itself. Forgeweave-only tools and parts (the katana, scimitar and warmace, plus `curved_blade`/`war_mace_head`) always use Forgeweave's own art and never appear in the Legacy pack; only their generated composites (pattern, cast, clay cast) do, because those recompose over the Legacy pack's own Tinkers'-native blank. `LegacyResourcePackTest#legacyShipsNothingForForgeweaveOnlyTools` enforces the second rule.

Adding the next Forged sprite: drop the new file at its normal default path, copy the file it replaced into the Legacy pack at the same relative path, and rerun `scripts/generate_pattern_textures.py`, `generate_cast_textures.py`, `generate_clay_cast_textures.py` and `derive_broken_art.py` (each one's `main()` regenerates both sets -- see `scripts/sprite_sets.py`'s module docstring). Commit whatever those scripts write to the Legacy pack tree alongside the default tree's changes, and update the `NOTICE.md` rows (and, for Spartan Weaponry-sourced files, `licenses/APACHE-2.0-SpartanWeaponry.txt`'s modification notice) for any file that just became fully original at its default path -- its row moves to the Legacy pack path, the same way this PR's rows did.

**Worn armor's finish.** Tools and loose parts have a baked sprite per material; worn armor has none. `client/WornMaterials` puts a gray armor sheet, the pattern of the material's family and the material's color together the first time somebody wears it. After adding a material, or moving one to another family in `scripts/preview_material_families.py`, run `python3 scripts/generate_worn_finishes.py` as well as `generate_material_finishes.py`: it writes the patterns (`textures/entity/equipment/*/finishes/`) and the list of materials (`worn_finishes.json`). A pattern may use any step between the darkest and the lightest its tools have, and none past them. Flint takes the stone tools' colors and has a pattern of its own. A box added to `HeavyArmorModel` needs it too. The flat tint stays for materials from datapacks, with the Legacy set on, and on a sheet that a resource pack redrew, unless that pack ships the pattern as well. `WornMaterialsTest` checks all of this, and `scripts/screenshots-headless.sh -PharnessWornFinishOnly` takes the pictures.

## Localization

Every player-facing string is a `Component.translatable` lang key added to `ForgeweaveLanguageProvider` — never `Component.literal` for real text (numeric/glue literals like `"/"`, `": "`, or a `DecimalFormat` pattern are fine; so is wrapping player-typed input, e.g. a renamed tool). Follow existing key families rather than inventing new ones: `item.forgeweave.*`/`block.forgeweave.*` (registered names, via `addItem`/`addBlock`), `material.forgeweave.*` (datapack material names), `trait.forgeweave.<id>.name`/`.description`, `tooltip.forgeweave.*` (item hover text), `gui.forgeweave.*` (station/screen labels), `jei.category.forgeweave.*`. `LocalizationAuditTest` scans `client/`, `menu/`, `item/`, and `jei/` for stray `Component.literal("...")` calls containing a letter and fails the build on new ones.

Trait and modifier descriptions follow one house style: say the real number, seconds never ticks, numerals never number words, per piece and full-set totals for worn effects. See `docs/agents/description-style.md`; `DescriptionStyleTest` fails the build on a description with no number or with the word "tick".

## Releasing

Push each `mc*-v*` release tag in its own `git push`, never several in one push or with `--tags`. GitHub sends no push event when more than three tags arrive together, so `release.yml` never runs, and the tag ruleset blocks deleting a tag to retry. The tags then have to be thrown away and the release shipped under the next version (1.0.12 was lost this way). After pushing, confirm `gh run list --workflow release.yml` shows one run per tag. Full steps: `docs/releasing.md`.

## Prose

Run the `/humanizer` skill over every piece of prose before it is published: issue bodies and comments, PR titles and bodies, docs under `docs/`, lang strings, javadoc and code comments longer than a line. The skill rewrites for plain verbs, sentence case, no em dashes and no filler without changing the claims. Every issue body carries a reminder line so agents working from the issue apply it to their own PR text too.
