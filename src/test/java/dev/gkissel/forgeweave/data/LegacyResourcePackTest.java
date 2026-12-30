package dev.gkissel.forgeweave.data;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

/**
 * Guards Forgeweave's built-in Legacy resource pack (issue #796) against the failure modes its own
 * issue -- and issue #807, filed after one slipped through -- call out: a file it ships that
 * overrides nothing real (an orphan -- a stray leftover, a typo'd path, or a sprite swap that got
 * reverted without cleaning up), the inverse mistake of a pack file that is actually byte-identical
 * to what the default Forged tree already ships (dead weight -- see
 * {@code scripts/sprite_sets.py}'s dedup contract, which every generator script is supposed to
 * uphold), and issue #807's own miss: pre-#796 art still shipping somewhere in the *default* tree,
 * at a path a Forged sprite swap did not touch. A plain filesystem walk and byte comparison, no
 * resource-pack loading, the same "fast, catches drift without a running client" shape
 * {@link TextureReferenceAuditTest} uses.
 */
class LegacyResourcePackTest {

    /**
     * Upstream's longsword and rapier reused the broadsword's handle and guard art, so when the
     * Forged 16px batch retired their layers to the Legacy pack, these default-tree siblings kept the
     * same pre-Forged pixels on purpose: they are other tools' layers, not the retired tool's.
     */
    private static final Map<String, Set<String>> INTENTIONAL_UNSWAPPED_SIBLINGS = Map.of(
            "derived/tools/longsword_handle.png", Set.of(
                    "derived/tools/broadsword_handle.png",
                    "derived/tools/cleaver_handle.png",
                    "derived/tools/frying_pan_handle.png"),
            "derived/tools/rapier_binding.png", Set.of(
                    "derived/item/cross_guard.png"),
            "derived/tools/rapier_handle.png", Set.of(
                    "derived/tools/broadsword_handle.png",
                    "derived/tools/cleaver_handle.png",
                    "derived/tools/frying_pan_handle.png"));

    /** Where every modifier overlay lives; see {@link #isDonatedOverlay}. */
    private static final String OVERLAY_DIR = "derived/tools/mods/";

    /**
     * One upstream overlay can serve several tools: the three bows share a few. Retiring one tool's copy
     * to the Legacy pack leaves the others' in use, so only the retired tool's own files count as stale.
     */
    private static boolean isDonatedOverlay(String retiredPath, String relative) {
        return retiredPath.startsWith(OVERLAY_DIR) && relative.startsWith(OVERLAY_DIR)
                && !overlayTool(retiredPath).equals(overlayTool(relative));
    }

    /** The tool id's first word, which is enough to tell the tools that share overlays apart. */
    private static String overlayTool(String path) {
        String name = path.substring(OVERLAY_DIR.length());
        return name.substring(0, name.indexOf('_'));
    }

    /**
     * Maintainer constraint (2026-09-05): the Legacy pack is only ever Tinkers'-native art, from
     * either clone. Forgeweave-only tools -- the katana, scimitar, warmace and spear, and their parts --
     * always render with Forgeweave's own art, so no file of theirs may ship in the pack. Composites
     * (a pattern, cast or clay cast) are exempt: their base is the Legacy pack's own Tinkers'-native
     * blank, the generator scripts recompose them for both sets, and only the base differs.
     */
    private static final List<String> FORGEWEAVE_ONLY_STEMS = List.of(
            "katana_", "scimitar_", "warmace_", "war_mace_", "curved_blade",
            "glaive_", "halberd_", "spear_", "trident_");

    /**
     * The eight form suffixes {@code scripts/generate_material_forms.py} writes, mirroring that
     * script's {@code ALL_FORMS}. See {@link #legacyShipsNoMaterialFormSprites}.
     */
    private static final List<String> MATERIAL_FORM_SUFFIXES = List.of(
            "_dust.png", "_small_dust.png", "_tiny_dust.png",
            "_plate.png", "_double_plate.png", "_rod.png", "_gear.png", "_wire.png");

    private static Path projectRoot() {
        Path dir = Path.of("").toAbsolutePath();
        for (Path candidate = dir; candidate != null; candidate = candidate.getParent()) {
            if (Files.exists(candidate.resolve("settings.gradle"))) {
                return candidate;
            }
        }
        throw new AssertionError("could not locate project root (no settings.gradle found above " + dir + ")");
    }

    private static Path legacyRoot() {
        return projectRoot().resolve("src/main/resources/resourcepacks/legacy");
    }

    private static Path legacyTextures() {
        return legacyRoot().resolve("assets/forgeweave/textures");
    }

    private static Path defaultTextures() {
        return projectRoot().resolve("src/main/resources/assets/forgeweave/textures");
    }

    /**
     * Every file the Legacy pack ships must actually override something: a same-relative-path file
     * that exists in the default (Forged) tree. A path with nothing to override is a stray file --
     * either a typo, or a leftover from a sprite swap that never got cleaned up.
     */
    @Test
    void everyLegacyFileOverridesAnExistingDefaultPath() throws IOException {
        List<String> orphans = new ArrayList<>();
        Path legacy = legacyTextures();
        try (Stream<Path> files = Files.walk(legacy)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                Path relative = legacy.relativize(file);
                Path defaultCounterpart = defaultTextures().resolve(relative);
                if (!Files.isRegularFile(defaultCounterpart)) {
                    orphans.add(relative + " has no default-tree counterpart at " + defaultCounterpart);
                }
            }
        }
        assertTrue(orphans.isEmpty(), "Legacy pack files that override nothing real:\n" + String.join("\n", orphans));
    }

    /**
     * The other half of the contract {@code scripts/sprite_sets.py#save_legacy_if_different}
     * upholds: every file the Legacy pack ships must actually differ from its default-tree
     * counterpart, or it is not really an override -- just a byte-identical duplicate bloating the
     * pack and muddying which files a licensing audit needs to look at twice.
     */
    @Test
    void everyLegacyFileActuallyDiffersFromTheDefault() throws IOException {
        List<String> duplicates = new ArrayList<>();
        Path legacy = legacyTextures();
        try (Stream<Path> files = Files.walk(legacy)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                Path relative = legacy.relativize(file);
                Path defaultCounterpart = defaultTextures().resolve(relative);
                if (Files.isRegularFile(defaultCounterpart)
                        && Files.mismatch(file, defaultCounterpart) == -1) {
                    duplicates.add(relative.toString());
                }
            }
        }
        assertTrue(duplicates.isEmpty(),
                "Legacy pack files byte-identical to the Forged default (should not ship at all):\n"
                        + String.join("\n", duplicates));
    }

    /**
     * Issue #807: a Forged sprite that replaces a part's *item icon* does not automatically replace
     * a byte-identical *tool layer* at a different path and different file name -- {@code #796}'s
     * first batch swapped {@code derived/item/katana_blade.png} but missed that
     * {@code derived/tools/katana_head.png} carried the exact same pre-#796 pixels under a name that
     * does not match, so the old art kept shipping in the default tree under a name nobody thought to
     * check. Every file the Legacy pack carries is, by definition, pre-#796/pre-Forged art that a
     * sprite swap was supposed to retire from the default tree entirely. If any *other* file in the
     * default tree still carries those exact bytes, some sibling of the swapped file was missed the
     * same way {@code katana_head.png} was.
     *
     * <p>This does not fire on legitimately shared art: an unswapped part (say {@code large_plate.png})
     * whose item icon and tool layer are still identical today has no Legacy-pack entry at all -- it
     * was never overridden, so its hash never enters the comparison set below. Only a file that some
     * Forged sprite *has* replaced (and therefore has a Legacy-pack row) can trigger this check, and
     * only when a *different* default-tree file -- not its own already-verified-different counterpart
     * above -- still carries its exact retired bytes.
     *
     * <p>Issue #809: the comparison hashes decoded pixel data, not raw file bytes. A raw-byte hash
     * missed {@code derived/item/arrow_shaft.png}'s sibling, {@code derived/tools/arrow_shaft.png} --
     * both are the same upstream pixels, but were saved through different code paths with different
     * PNG encodings, so their file bytes never matched even though every pixel did. This is the same
     * decode-before-comparing contract {@code scripts/sprite_sets.py#save_legacy_if_different} already
     * uses when it decides whether a Legacy override differs from the Forged default -- this test now
     * checks retirement the same way production decides replacement.
     */
    @Test
    void noOtherDefaultFileStillCarriesRetiredLegacyBytes() throws IOException {
        Map<String, List<String>> legacyHashToPaths = new HashMap<>();
        Path legacy = legacyTextures();
        try (Stream<Path> files = Files.walk(legacy)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String relative = legacy.relativize(file).toString();
                legacyHashToPaths.computeIfAbsent(pixelHash(file), key -> new ArrayList<>()).add(relative);
            }
        }

        List<String> staleCopies = new ArrayList<>();
        Path defaultRoot = defaultTextures();
        try (Stream<Path> files = Files.walk(defaultRoot)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String relative = defaultRoot.relativize(file).toString();
                List<String> retiredPaths = legacyHashToPaths.get(pixelHash(file));
                if (retiredPaths == null) {
                    continue;
                }
                for (String retiredPath : retiredPaths) {
                    Set<String> intentionalSiblings = INTENTIONAL_UNSWAPPED_SIBLINGS
                            .getOrDefault(retiredPath, Set.of());
                    if (!retiredPath.equals(relative) && !intentionalSiblings.contains(relative)
                            && !isDonatedOverlay(retiredPath, relative)) {
                        staleCopies.add(relative + " still carries the bytes retired at " + retiredPath);
                    }
                }
            }
        }
        assertTrue(staleCopies.isEmpty(),
                "Default-tree files that still carry pre-Forged/Legacy bytes a sprite swap should have retired:\n"
                        + String.join("\n", staleCopies));
    }

    /**
     * Hashes a PNG's decoded ARGB pixel data (plus its dimensions) rather than its raw file bytes, so
     * two PNGs encoding the exact same image differently (palette vs. truecolor, different compressor,
     * stray metadata) still compare equal -- see issue #809's javadoc note above. Non-PNG files under
     * the textures tree (an animation `.mcmeta` sidecar, for instance) are not images to decode, so
     * they fall back to a plain byte hash -- the same comparison this test used everywhere before.
     */
    private static String pixelHash(Path file) throws IOException {
        if (!file.toString().endsWith(".png")) {
            return sha256(file);
        }
        BufferedImage image = ImageIO.read(file.toFile());
        if (image == null) {
            throw new IOException("could not decode PNG: " + file);
        }
        int width = image.getWidth();
        int height = image.getHeight();
        int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);
        ByteBuffer buffer = ByteBuffer.allocate(8 + pixels.length * 4);
        buffer.putInt(width).putInt(height);
        for (int pixel : pixels) {
            buffer.putInt(pixel);
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(buffer.array()));
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError("SHA-256 must be available on every JVM", e);
        }
    }

    private static String sha256(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(Files.readAllBytes(file)));
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError("SHA-256 must be available on every JVM", e);
        }
    }

    /** See {@link #FORGEWEAVE_ONLY_STEMS}: a Forgeweave-only tool never has Legacy art. */
    @Test
    void legacyShipsNothingForForgeweaveOnlyTools() throws IOException {
        List<String> offenders = new ArrayList<>();
        Path legacy = legacyTextures();
        try (Stream<Path> files = Files.walk(legacy)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String name = file.getFileName().toString();
                boolean composite = name.startsWith("pattern_") || name.startsWith("cast_") || name.startsWith("clay_cast_");
                if (!composite && FORGEWEAVE_ONLY_STEMS.stream().anyMatch(name::startsWith)) {
                    offenders.add(legacy.relativize(file).toString());
                }
            }
        }
        assertTrue(offenders.isEmpty(),
                "Legacy pack files for Forgeweave-only tools (the pack is Tinkers'-native art only):\n"
                        + String.join("\n", offenders));
    }

    /**
     * Issue #1049: the material forms {@code scripts/generate_material_forms.py} writes (dust, small
     * dust, tiny dust, plate, double plate, rod, gear, wire, one flat hue-recolor per material) are
     * Forgeweave's own invention -- there is no Tinkers' plate/gear/wire family to derive from -- so
     * they hit the same maintainer rule {@link #FORGEWEAVE_ONLY_STEMS} enforces for the Forgeweave-only
     * tools: nothing Forgeweave made ever ships in the Legacy pack (2026-09-18). Checked by filename
     * suffix under {@code textures/item/} (the flat, non-{@code derived/} path every form sprite writes
     * to) rather than a fixed material list, so a newly added material is covered automatically; scoped
     * to that one directory because {@code derived/item/} carries genuinely Tinkers'-derived parts whose
     * names end the same way, such as {@code tough_tool_rod.png} and {@code large_plate.png}.
     */
    @Test
    void legacyShipsNoMaterialFormSprites() throws IOException {
        List<String> offenders = new ArrayList<>();
        Path legacyItem = legacyTextures().resolve("item");
        if (!Files.isDirectory(legacyItem)) {
            return;
        }
        try (Stream<Path> files = Files.list(legacyItem)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String name = file.getFileName().toString();
                if (MATERIAL_FORM_SUFFIXES.stream().anyMatch(name::endsWith)) {
                    offenders.add("item/" + name);
                }
            }
        }
        assertTrue(offenders.isEmpty(),
                "Legacy pack files for material form sprites (Forgeweave's own invention, never Tinkers'-native):\n"
                        + String.join("\n", offenders));
    }

    /** The pack needs valid metadata or {@code Pack.readMetaAndCreate} (see {@code ForgeweaveResourcePacks}) fails to load it at all. */
    @Test
    void packHasMetadata() throws IOException {
        Path mcmeta = legacyRoot().resolve("pack.mcmeta");
        assertTrue(Files.isRegularFile(mcmeta), "the Legacy pack needs a pack.mcmeta: " + mcmeta);
        String content = Files.readString(mcmeta);
        assertTrue(content.contains("pack_format"), "pack.mcmeta must declare a pack_format");
    }

    /** Sanity check that the audit above actually walks real content, not an empty/missing directory. */
    @Test
    void theLegacyPackShipsAtLeastTheIssue796Sprites() {
        Path legacyItem = legacyTextures().resolve("derived/item");
        for (String name : List.of("pattern.png", "cast.png", "tool_binding.png", "tough_binding.png")) {
            assertTrue(Files.isRegularFile(legacyItem.resolve(name)),
                    "the Legacy pack should carry the pre-#796 " + name);
        }
    }
}
