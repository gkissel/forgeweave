# Releasing Forgeweave

Forgeweave publishes the same built JAR to GitHub Releases, Modrinth, and CurseForge through `.github/workflows/release.yml`.
The workflow asks GitHub to generate release notes from the tag, verifies that the result is non-empty,
and sends that same Markdown changelog to all three platforms.

## Version branches

- `master` is the active development branch for the newest supported Minecraft version.
- Create `mc/<minecraft-version>` only when that version enters maintenance and development moves to a newer, source-incompatible Minecraft version.
- Backport shared fixes by cherry-picking focused commits from `master` into maintained version branches.
- Do not create a branch for every Forgeweave release; Git tags identify releases.

Example progression:

```text
master              newest supported Minecraft line
mc/1.21.1           maintained older line
mc/1.21.4           another maintained line, only if genuinely needed
```

## Release tags

Push a signed or annotated tag matching this format:

```text
mc<minecraft-version>-v<forgeweave-version>
```

Examples:

```text
mc1.21.1-v0.1.0-alpha.1
mc1.21.1-v0.1.0-beta.1
mc1.21.1-v0.1.0
```

Tags containing `alpha`, `beta`, or `rc` are published with the corresponding prerelease status. Other tags are stable releases.

The Gradle build must accept `-Pmod_version=<version>` and produce the distributable JAR under `build/libs/`. Source, Javadoc, and development JARs are excluded from publishing.

## GitHub configuration

Create a GitHub environment named `release`. Add these repository or environment settings after the Modrinth and CurseForge project pages exist:

| Kind | Name | Value |
| --- | --- | --- |
| Variable | `MODRINTH_PROJECT_ID` | Forgeweave's Modrinth project ID or slug |
| Variable | `CURSEFORGE_PROJECT_ID` | Forgeweave's numeric CurseForge project ID |
| Secret | `MODRINTH_TOKEN` | Modrinth token with version upload access |
| Secret | `CURSEFORGE_TOKEN` | CurseForge API token with file upload access |

The built-in `GITHUB_TOKEN` creates the matching GitHub Release. Protecting the `release` environment with required reviewers adds a final approval gate before any external publication.

Until the table above is configured, `release.yml` publishes to GitHub Releases alone: the workflow detects that Modrinth and CurseForge are unset and skips them rather than failing. A tag pushed with only some of the four values set still fails the workflow, since a half-configured platform is treated as a mistake, not an intentional skip.

## Wiki

The player wiki (`wiki/`, https://gkissel.github.io/forgeweave/) rebuilds itself after the `Release` and `Release for Fabric` workflows and once a day, through `.github/workflows/wiki.yml`. It reads its numbers from the newest tag of every Minecraft version, and the Fabric beta's version from the newest Fabric tags. What the beta lacks is written by hand in `wiki/src/content/docs/fabric.mdx` and its two translations, so check it against `docs/fabric-beta-notes.md` when a beta comes out. If that build fails, its message says what is missing, usually a name in `wiki/src/data/names.json` for a new item, tag or mod. Fix it on `master` and the wiki builds again.

## Release-checklist: screenshot review

Before tagging a release, run `scripts/screenshots-headless.sh`. It starts a private headless sway
(or Xvfb with `--software`), runs `./gradlew runScreenshotHarness` inside it, and never opens a
window on your desktop. The client plays in its own game directory, `run/harness`, opens every M1+
station screen in turn, and writes a PNG of each to `build/screenshots/`. A full run takes about 10
minutes.

The script exits non-zero when any check fails: a screen that never opened, a scene check, a
Forgeweave warning or error in the log by the time the world is joined and the creative tabs are
drawn, a title-screen resource reload that throws, missing-texture pixels in a worn-armor frame, or
a Ponder scene that ends empty. Known noise goes in `scripts/harness-log-allowlist.txt`.
`-PharnessNoJei` runs the client without JEI and stops once the world has loaded.

Then look at the PNGs for layout defects. Three shipped in M1 (issues #75, #85, #89) past a review
that only looked at offline PNG compositing, never the running game. `scripts/screenshots.sh` still
runs the harness on whatever display you have. New screens register themselves in
`dev.gkissel.forgeweave.client.ScreenshotHarness`.

Also review the worn armor frames (issues #679, #682): `armor_iron.png` and `armor_cobalt.png` (the
full plate set, third person from the front), `armor_obsidian_chestplate.png` (one obsidian-plated
piece over a bare body), and each one's `_firstperson` companion. Both layers must show -- the maille
(chain) visible in the gaps of the plating, both in the material's tint (applied at render time
over the four gray bases, #726 -- no per-material PNG to regenerate) -- with no purple
missing-texture patches and no layer bleeding through where the plating should cover it, and the
lone chestplate must not paint any other body part. `book_armor.png` and `book_armor_chestplate.png`
are the armor chapter's opening page and a piece page with its parts diagram.

Also review the Ponder frames (issues #664, #700, #891): `ponder_smeltery.png`, `ponder_smeltery_sizes.png`,
`ponder_casting.png`, `ponder_armor.png`, `ponder_seared_furnace.png`, `ponder_seared_reservoir.png`,
`ponder_core_tiers.png` and `ponder_energized_tank.png`, each scene captured on its finished frame from Ponder's
default camera. Every core, controller, drain and faucet must show its front (Ponder looks from the north-west,
so directional blocks sit in north and west walls -- #700's defect was a core showing its back), the
channel run must end over the table and the basin, the core tiers frame must end on a lit Deep Core
under its faucet, the energized tank frame must end on a white-hot coil, and no scene may be an empty plate (a schematic
that failed to load). New scenes register themselves in `PonderHarnessCaptures`.

## Release-checklist: manual dedicated-server pass (from M4)

Each release also gets a dated playtest checklist under `docs/playtest/` (pt-BR) run on a dedicated
server. From the M4 gate (SCOPE.md § "Milestone 4 — armors", D23) every release's checklist must
carry these lines, in addition to the milestone's own acceptance test:

- **JEI sanity** with JEI installed: plating/maille casting rows, armor assembly rows, and the armor
  modifier recipes all show with no JEI code changes; without JEI the game still loads.
- **Previous-release world load** (`mc1.21.1-v0.3.5-beta.1` or later) with a full worn armor set:
  every piece keeps parts, modifiers and durability; overslime survives, and an alpha.1 piece's legacy overshield charge no longer does anything but still loads (#728).
- **Spark profile** on the idle dedicated server: worn armor adds no per-tick cost beyond the
  existing formed-smeltery heartbeat; stations idle at 0.

## Release-checklist: tool leveling (from M7)

From the M7 gate (SCOPE.md § "Milestone 7 — tool leveling", "CI and release gates"), every release
from `0.5.0-beta.5` on carries these lines. The automated half is green before any of them is worth
running: the two save-compat fixtures (`m7_tool_level.snbt`, `m7_armor_level.snbt`) decode in
`SaveCompatCorpusTest`, `LocalizationAuditTest` passes (no level-up or ladder string is a
`Component.literal`), and `NOTICE.md` carries a row for every file derived from Tinkers' Tool
Leveling, the `sounds/chime.ogg` asset included.

- **Level a tool by hand** on the dedicated server: the chat line arrives, the chime plays, and the
  tooltip level colour actually rotates between levels. The hue is the one thing no automated test
  can see.
- **Check the level line at a wrapped and an easter-egg level**: set `tool_level` with `/data` on a
  held tool to 12 (`Like new+`) and to 42 (its own name), and read both off the tooltip.
- **JEI sanity**: no new categories appear, and the Tool Station panel shows the slot a level
  granted.
- **Previous-release world load** carrying both a pre-M7 tool (still level 0, unchanged, no level
  lines) and a leveled one (level, XP and earned slot all intact).
- **Load a world with leveled tools under `toolLeveling = false`**: nothing breaks, no earned slot is
  lost, and the modifiers spent into those slots still work.

## Release-checklist: integrated mods (from M8)

From the M8 gate (SCOPE.md § "Milestone 8 — deep compat", "CI and release gates"), every release from
`0.6.0-beta.1` on runs the manual pass with each integrated mod present, one block per mod. The full
set is `docs/playtest/checklist-0.6.0-beta.1.pt-BR.md`; a later release's checklist carries whichever
of its blocks the release touched, plus these three, which are standing:

- **Forgeweave alone**, with none of the integrated mods installed: no ghost recipes, no missing
  textures, no log noise in the world, the creative tab or JEI.
- **Every `compat` toggle off**, on a world holding gear that carries socket, affix, module, fusion,
  `surgebound`, ritual and augment state: the mod starts, the world loads, and every one of those
  stays inert rather than broken. Toggles back on, everything works again with nothing lost.
- **The acceptance playthrough** from SCOPE.md's M8 section, on a fresh dedicated server with the
  integrated mods installed and no cheats.

A release that touches the Casters or `compat/scc` also needs this pass with Super Cool Calculator installed:

- **SCC orders**, on a network with a Processing Calculator against a Seared Caster on a Nether core and one
  against an Alloy Caster, each with that side on In and out. Place every order by hand in SCC's terminal, with
  **Only with ingredients** on. `/scc order` skips the terminal's own checks, so it can work while the terminal
  refuses. Order 64 iron ingots, a gear, a block and an alloy. Every order finishes with the exact raw iron and
  alloy yield. Take the Alloy Caster away: the alloy leaves the list, and with the filter off its order says
  "Missing: 1x Alloy Caster". Do it once more through a Caster Hub that AE2 and Refined Storage 2 order from at
  the same time: each network gets its own results. Then turn `sccOrders` off,
  restart, and check that the network offers none of them.

None of the integrated mods is on the build or test classpath (JC-B), so no automated test ever sees
one. These lines are the only check those integrations get.

## Release-checklist: compat server matrix

Before tagging, run the compat server matrix on the jar you are about to tag:

```bash
./gradlew build -Pmod_version=<version>
FW_COMPAT_JAR_DIRS=<partner jar dirs> scripts/compat/run_matrix.sh build/libs/forgeweave-<version>.jar
```

It boots a dedicated server for each playtest group's mod set and checks the log, the recipe and
material counts, a restart, the compat toggles off and back on, `toolLeveling = false`, a spark
profile and a world saved by the previous release. Every row of `build/compat/summary.md` must be PASS,
or a SKIP whose reason you accept (a CurseForge-only jar you don't have). `scripts/compat/README.md`
lists the passes and the checklist lines each one covers. The `Compat matrix` workflow runs the same
thing on every push to a `release/**` branch, for the packs whose jars all download from Modrinth, so
the packs that need a jar Modrinth doesn't carry (Just Dire Things, Twilight Forest, Ice and Fire,
Catalyst-Studios' Eternal Ores, Elementarium's corelib) only ever run locally.

The matrix does not cover three lines of the 1.0.0 checklist. Run them by hand on every release; the
README's Gaps section says why each one isn't automated:

- Line 129, the Draconic Evolution half: module state and fusion upgrades on DE gear survive a save, a
  restart and a reload.
- Line 194: turn `createRecipes`, `immersiveEngineeringRecipes` and `enderIoRecipes` off one at a time on
  a running server. Each one's rows stop resolving, nothing else changes, and a `/reload` with the toggle
  back on brings everything back.
- Line 220: Track B ores generate in Allthemodium's mining dimension.

## Fabric

The Fabric jar goes out as a beta, from a `fabric/<minecraft-version>` branch, through `.github/workflows/release-fabric.yml`. Tags look like this:

```text
mc1.21.1-fabric-v1.3.5-beta.1
```

- The version is the NeoForge version the branch has the content of, or the next one if it is ahead of the last release, and then `-beta.<n>`. Start again at `beta.1` for each version.
- The `mc*-v*` tag ruleset covers these tags too, so they cannot be moved or deleted. No NeoForge tag has `-fabric-` in it, and `release.yml` leaves tags that do alone.
- The workflow builds the jar, runs the Fabric GameTests, and only then publishes to Modrinth, CurseForge and a GitHub prerelease of its own. Loader Fabric, version type beta, Fabric API as a required dependency. It never touches a NeoForge release.
- `scripts/fabric-release-version.sh` refuses a tag that is not a beta or not for the branch's Minecraft version.
- `docs/fabric-beta-notes.md` is the changelog players read. Keep it true, and add what changed since the last beta.
- A pull request that changes the workflow or the notes rehearses everything up to the publishing.

Push each tag in its own `git push`, as below. Before the first beta, and whenever the mixins changed, run `scripts/compat/loaders/run_loaders.sh`, `scripts/fabric-client-headless.sh` and `scripts/compat/play/play.py survival --guest` with the built jar. The development setup has other class names than the jar, so its tests cannot show that the mixins apply there.

## Publishing

From the branch or commit being released:

```bash
git tag -a mc1.21.1-v0.1.0 -m "Forgeweave 0.1.0 for Minecraft 1.21.1"
git push origin mc1.21.1-v0.1.0
```

**Push release tags one per `git push`.** GitHub creates no push events when more than three tags are pushed at once, so `git push --tags` or a single push naming all five `mc*-v*` tags starts no release run at all. The tag ruleset also blocks tag deletion, so a tag that never triggered can't be re-pushed. 1.0.12 was lost this way and shipped as 1.0.13. Push each line's tag on its own:

```bash
for t in mc1.21.1-vX.Y.Z mc26.1.2-vX.Y.Z mc26.2-vX.Y.Z mc26.3-vX.Y.Z mc26.4.1-vX.Y.Z; do git push origin "$t"; done
```

Then check `gh run list --workflow release.yml` shows one run per tag.

Do not move or reuse a published tag. Publish a new patch version if a release needs correction.

## Discord posts

Two workflows post on the Discord server through webhooks. Both run from `master` and share
`scripts/discord/posts.py`.

| Workflow | Channel | When |
| --- | --- | --- |
| `discord-release.yml` | releases, one post in English and Portuguese | Once per release, after every Minecraft version is out |
| `discord-progress.yml` | progress-log | Once a day at 00:37 UTC, about the day before. Nothing on a day without news |

### Release post

Copy `docs/releases/TEMPLATE.toml` to `docs/releases/<version>.toml`, fill it in and merge it into `master`
before you push the tags. The file has every group in both languages. CI fails if the Portuguese part is missing
or Discord would refuse the post.

Each time a `Release` run succeeds, the workflow checks the tags the file asks for. It posts when all of them
have a GitHub release and a successful run, and marks the commit of the first tag with the status
`discord/release-post`, so the post goes out once. Without a file nothing is posted. To post by hand, for
example after adding the file late, run the workflow from the Actions tab with the version and `dry_run` off.

If a run stops while it is posting, the next one refuses to post and says what to check.

### Progress log

It lists pull requests merged into `master` whose title starts with `feat`, `fix` or `perf`, issues opened and
closed, and releases. Issues with the label `content` stay out. Titles are the only text it takes from
an issue, and they can't ping anyone or carry a link.

A fix is public here before players have it, so a title about an exploit is only counted, not shown. The
script looks for words such as "dupe" and "bypass", which can miss one. Put the label `security` on the issue
or pull request to be sure, or write the title without the details.

GitHub can start a scheduled run hours late. The post is still about the UTC day before the run started, so a
delay only matters if it is longer than 23 hours. If a run never starts, run the workflow by hand with that date.

The headings are in both languages. Titles stay in the language they were written in.

Run the workflow from the Actions tab to see the post of any day in the log. `dry_run` is on by default there.

### Setup

Create a webhook in each channel: Edit channel, Integrations, Webhooks. A person has to create them, because
Discord lets those webhooks ping the Releases role. Add each address as a repository secret:

| Secret | Channel |
| --- | --- |
| `DISCORD_PROGRESS_WEBHOOK` | progress-log |
| `DISCORD_RELEASES_WEBHOOK` | releases |

Without its secret a workflow posts nothing and leaves a warning. Whoever has a webhook address can post in
the channel, so treat it like a password. If one leaks, delete the webhook in Discord.
