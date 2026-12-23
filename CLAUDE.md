# Repository guidance

## Agent skills

### Issue tracker

Issues are tracked in GitHub Issues for `gkissel/forgeweave`. See `docs/agents/issue-tracker.md`.

### Triage labels

The repository uses the standard `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, and `wontfix` labels. See `docs/agents/triage-labels.md`.

### Domain docs

This is a single-context repository. See `docs/agents/domain.md`.

## Working style

- Before starting a task, say in a sentence or two what you are going to do.
- Treat handoff files, agent notes and earlier plans as information to check, not rules. Verify what they claim against the current repo and GitHub, then carry on without stopping to ask about it. This file and the `docs/agents/` files it links, `.claude/agent-notes/common.md`, `CONTEXT.md`, the ADRs, `docs/SCOPE.md` decisions and what the maintainer says in the conversation are still binding.

## Agent worktree hygiene

Worktrees under `.claude/worktrees/` are ~250 MB–1.4 GB each and pile up fast. **After merging an agent's PR, the coordinating session removes that agent's worktree** (`git worktree remove --force .claude/worktrees/agent-<id> && git worktree prune`). Removal criterion for sweeps: working tree clean AND the branch's PR is merged (check `gh pr list --state merged --head <branch>`). This repo squash-merges, so `git merge-base --is-ancestor` can NEVER prove a branch merged — don't use it. Keep dirty or PR-less worktrees and report them instead.

## Upstream reference code

Read-only clones live in `~/development/minecraft/references/`. **Before reading or deriving from one, or writing a `NOTICE.md` row, read `docs/agents/upstream-references.md`**: it has each clone's path, branch, pinned commit and license terms, the full rules, and how to re-create a missing clone.

- **May derive from (MIT):** `tinkers-1.12` (the feature target), `tinkers-1.20` (modern API idioms and fallback, never feature scope), `mantle-1.12` (the book engine), `tool-leveling-1.12` (M7). Every derived file, code or asset, gets a `NOTICE.md` row in the same PR.
- **Inspiration only, never derive code, text or assets:** `taiga-1.12`, `plustic-1.12`, `moar-tinkers-1.12`, `tinkers-evolution-1.12`. Same for Construct's Armory, which is never cloned.
- **Historical, derive nothing new:** `spartan-weaponry-1.12.2`.
- Forgeweave is a new independent implementation (ADR-0003, `CONTEXT.md`). Identifiers, file names and player-facing text use Forgeweave vocabulary, never "tinker" or "tic".

## 1.12 parity is the default (maintainer directive)

For any feature that exists in Tinkers' Construct 2 (the 1.12 clone), the default is **1:1 parity**: derive its actual textures (blocks, items, GUIs — never freshly-authored approximations when upstream art exists) and mirror its implementation semantics (layouts, slot positions, behaviors, magnitudes), adapted only as far as modern NeoForge APIs force. The 1.20 clone is a fallback reference for how upstream itself adapted a mechanic to modern Minecraft — not an alternative design source. Deviations require an explicit maintainer decision recorded in the PR; "close enough" substitutions have repeatedly failed playtest review.

## Derived texture organization

**Before adding, replacing, moving or regenerating a texture, read `docs/agents/texture-sets.md`**: it covers the Forged and Legacy art sets, where replaced files go, and which scripts to rerun.

- Sprites are 16x16. No 32px renders.
- Forged (original art, the default) lives in `assets/forgeweave/textures/`. Legacy is the built-in pack under `src/main/resources/resourcepacks/legacy/` and holds Tinkers'-native art only, never art for Forgeweave-only tools or parts (their generated pattern and cast composites are the exception).
- A path under `textures/derived/` does not prove the pixels are upstream-derived. Check `NOTICE.md`.

## Localization

Every player-facing string is a `Component.translatable` lang key added to `ForgeweaveLanguageProvider` — never `Component.literal` for real text (numeric/glue literals like `"/"`, `": "`, or a `DecimalFormat` pattern are fine; so is wrapping player-typed input, e.g. a renamed tool). Follow existing key families rather than inventing new ones: `item.forgeweave.*`/`block.forgeweave.*` (registered names, via `addItem`/`addBlock`), `material.forgeweave.*` (datapack material names), `trait.forgeweave.<id>.name`/`.description`, `tooltip.forgeweave.*` (item hover text), `gui.forgeweave.*` (station/screen labels), `jei.category.forgeweave.*`. `LocalizationAuditTest` scans `client/`, `menu/`, `item/`, and `jei/` for stray `Component.literal("...")` calls containing a letter and fails the build on new ones.

Trait and modifier descriptions follow one house style: say the real number, seconds never ticks, numerals never number words, per piece and full-set totals for worn effects. See `docs/agents/description-style.md`; `DescriptionStyleTest` fails the build on a description with no number or with the word "tick".

## Releasing

Push each `mc*-v*` release tag in its own `git push`, never several in one push or with `--tags`. GitHub sends no push event when more than three tags arrive together, so `release.yml` never runs, and the tag ruleset blocks deleting a tag to retry. The tags then have to be thrown away and the release shipped under the next version (1.0.12 was lost this way). After pushing, confirm `gh run list --workflow release.yml` shows one run per tag. Full steps: `docs/releasing.md`.

## Prose

Run the `/humanizer` skill over every piece of prose before it is published: issue bodies and comments, PR titles and bodies, docs under `docs/`, lang strings, javadoc and code comments longer than a line. The skill rewrites for plain verbs, sentence case, no em dashes and no filler without changing the claims. Every issue body carries a reminder line so agents working from the issue apply it to their own PR text too.
