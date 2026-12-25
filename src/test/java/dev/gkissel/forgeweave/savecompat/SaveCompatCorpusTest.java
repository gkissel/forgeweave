package dev.gkissel.forgeweave.savecompat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.trait.TraitFamilies;

/**
 * The save-compatibility fixture corpus (docs/SCOPE.md, "Save compatibility"): every serialized
 * format a release shipped is committed here as a snapshot, and every later PR has to decode all of
 * them. The point is that these bytes are <b>never regenerated</b> -- a format change that would
 * strand an existing world shows up as a failure here rather than as a player's lost tool.
 *
 * <h2>Fixture format</h2>
 *
 * <p>One SNBT file per snapshot under {@code src/test/resources/fixtures/save_compat/}, text rather
 * than binary NBT so a reviewer can read the diff:
 *
 * <pre>
 * {
 *     what: "M2 (#100): a casting table half way through a pour",  // prose, for the reader
 *     decoder: "item_stack",           // or "block_entity", or "material"
 *     block: "forgeweave:casting_table",  // block_entity only: whose default state to load against
 *     nbt: { ... },                    // the committed snapshot -- exactly what the game wrote
 *     expect: { ... }                  // hand-written; must appear in the re-encoded result
 * }
 * </pre>
 *
 * <p>{@code expect} is a <em>subtree</em> of what re-encoding the decoded object must produce, so a
 * fixture asserts the fields that matter without pinning the ones that legitimately move. Writing it
 * by hand (rather than deriving it from {@code nbt}) is what keeps the assertion honest.
 *
 * <h2>Adding a release's formats</h2>
 *
 * <ol>
 *   <li>Build the real object the release serializes -- an assembled {@link ItemStack}, or a block
 *       entity fed through {@code loadWithComponents} -- in a scratch test.
 *   <li>Print its saved tag: {@code new SnbtPrinterTagVisitor().visit(stack.save(registries))} (not
 *       {@code NbtUtils.structureToSnbt}, which injects structure-template keys).
 *   <li>Paste it as {@code nbt} into a new {@code <milestone>_<subject>.snbt} file here, add
 *       {@code what}/{@code decoder}/{@code expect}, and delete the scratch test.
 * </ol>
 *
 * <p>No test code changes: {@link #corpus()} walks the directory.
 *
 * <h2>What the corpus is required to cover</h2>
 *
 * <p>Issue #167 audited it against every format M3 shipped and made that the standing rule: a PR that
 * adds a persistent data component, or changes a block entity's saved tag, adds a fixture in the same
 * PR. The audit's own additions were the four tool components nothing had reached
 * ({@code broken}, {@code mending_moss_xp}, and the two trait-stack counters), the faucet -- the only
 * M3 block entity whose tag shape actually moved (#200, #207) -- the Tool Station's inventory across
 * #152's four-to-six slot growth, the post-#196 {@code parts} list in both its four-part and its
 * absent-and-reconstructed forms, and the three M3 tool formats decoding together on one stack rather
 * than one per file.
 *
 * <h2>What the corpus deliberately does not cover: entity NBT</h2>
 *
 * <p>M7's damage ledger (docs/SCOPE.md D-M7-4, issue #919) is a NeoForge data attachment on
 * {@code LivingEntity}: it serializes into <em>entity</em> NBT, not into an item stack, a block
 * entity or a material, so none of the three decoders above has a shape for it. Issue #925 asked
 * whether the corpus should grow an entity case; the answer is <b>no</b>, and this paragraph is
 * where that is recorded so the next milestone does not rediscover the question.
 *
 * <p>The reasons: an entity fixture would need a live {@code ServerLevel} to load against, which is
 * exactly what these plain JUnit tests avoid; the corpus's value is in the committed bytes, and an
 * attachment's bytes are the codec's own map with nothing Forgeweave-shaped in between; and the
 * round trip that actually matters -- a mob saved, unloaded, reloaded and only then killed, still
 * paying the tool that hurt it -- is behavior, not a format, so it is pinned as a GameTest instead
 * ({@code ToolXpGameTests#theDamageLedgerSurvivesAnEntitySaveAndReload}). The item-side halves of M7
 * are here, in {@code m7_tool_level.snbt} and {@code m7_armor_level.snbt}, and
 * {@code m7_tool_level.snbt} carries the {@code forgeweave:tool_id} the ledger keys by, so the
 * component the corpus <em>can</em> hold is held. The standing rule is unchanged for everything
 * else: a new persistent data component or a changed block-entity tag still adds a fixture in the
 * same PR. A future attachment whose shape is richer than a codec-generated map is worth revisiting
 * this for.
 *
 * <h2>What the corpus cannot cover: a tool from another mod</h2>
 *
 * <p>Issue #1066 let another mod register a tool, and a registered tool's stack is the one shape the
 * corpus has no way to hold: {@code ItemStack.CODEC} needs the item in the registry, and the item
 * belongs to a mod these plain JUnit tests do not load. The round trip is a GameTest instead
 * ({@code RegisteredToolGameTests#aRegisteredToolAssemblesAndSurvivesASaveRoundTrip}), where the
 * test addon is loaded and the stack comes out of a real Tool Station.
 *
 * <p>Nothing was added here for that issue because nothing it changed is serialized. It widened
 * {@code ToolConstants.PartSlot#partId} from a path to a full {@code ResourceLocation}, and that
 * field lives in a static table, not in a component: what a tool stores is still the material per
 * slot, positionally. The whole corpus passing unchanged is the evidence for that, which is the
 * other reason no fixture belongs here -- a new one would only restate it.
 */
class SaveCompatCorpusTest {

    private static final String CORPUS = "/fixtures/save_compat";
    private static final String CORRUPT = "/fixtures/corrupt/tool_modifier_level_zero.snbt";

    private static RegistryAccess.Frozen registries;

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // T80: the built-ins alone (Item, Block, ...) used to be enough, but a tool can now carry a
        // real vanilla enchantment (allowVanillaEnchanting) whose Holder<Enchantment> codec needs the
        // ENCHANTMENT registry populated. That registry is data-driven (data/minecraft/enchantment/
        // *.json), so it is loaded from the vanilla resource pack the same way a real server loads it
        // -- NOT via RegistrySetBuilder/VanillaRegistries (the datagen-only helper), whose registries
        // bind every Holder to a shared "UniversalOwner" that is never the owner RegistryOps derives
        // from the same Provider's own lookup(), so a real Holder built that way fails its own
        // canSerializeIn check the moment anything tries to re-encode it. RegistryDataLoader has no
        // such indirection: every registry it loads owns its own holders, exactly like a running
        // server's.
        RegistryAccess.Frozen builtins = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        ResourceManager vanillaData = new MultiPackResourceManager(PackType.SERVER_DATA,
                List.of(ServerPacksSource.createVanillaPackSource()));
        registries = RegistryDataLoader.load(vanillaData, builtins, RegistryDataLoader.WORLDGEN_REGISTRIES);
    }

    static Stream<Path> corpus() throws Exception {
        URL dir = SaveCompatCorpusTest.class.getResource(CORPUS);
        assertNotNull(dir, "the corpus directory is missing from the test resources");
        try (Stream<Path> files = Files.list(Path.of(dir.toURI()))) {
            List<Path> snbt = files.filter(path -> path.toString().endsWith(".snbt")).sorted().toList();
            assertTrue(snbt.size() >= 80,
                    "the M2 four, #101's tank, #154's embossment, #160's ramp, #167's audit five, "
                            + "M3.2's two component states, #248's seven-slot station, #237's "
                            + "audit two (new-roster tool, new-fluid smeltery), #305's Pattern "
                            + "Chest inventory and every format each later milestone added, up to "
                            + "M7's leveled tool and leveled chestplate (#925) and all of M8's: the "
                            + "energized tank (#972), the pack-defined modifier (#973), the "
                            + "socketed and affixed tools (#969, #970), the module-carrying tool "
                            + "(#993), phase 2's modules and rayward armor (#994), surgebound "
                            + "(#996), the ritual-bound tool (#997) and the augmented tool (#999). "
                            + "#975 audited the set against every M8 child and raised this floor to "
                            + "the real count, and so did #986 with the seared Caster's two and the Alloy Caster's and the Hub's one each; "
                            + "something dropped fixtures");
            return snbt.stream();
        }
    }

    /**
     * Every committed snapshot still decodes, and re-encoding what came out still contains the
     * fields the fixture pinned.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("corpus")
    void everyFixtureStillDecodes(Path file) throws Exception {
        CompoundTag fixture = read(file);

        CompoundTag reEncoded = decodeAndReEncode(fixture);

        assertContains(fixture.getCompound("expect"), reEncoded, file.getFileName().toString());
    }

    /**
     * ADR-0004 decision 2, pinned against the corpus rather than against freshly encoded objects: a
     * saved modifier is an {@code id} and a {@code level} and nothing else. Anything richer would
     * stop decoding when M6 replaces the Java modifier behaviors with datapack definitions.
     */
    @Test
    void savedModifiersAreNothingButIdAndLevel() throws Exception {
        CompoundTag tool = read(Path.of(
                SaveCompatCorpusTest.class.getResource(CORPUS + "/m2_tool_pickaxe_modifiers.snbt").toURI()));
        ListTag modifiers = tool.getCompound("nbt").getCompound("components")
                .getList("forgeweave:modifiers", Tag.TAG_COMPOUND);

        assertEquals(3, modifiers.size(), "the fixture is meant to carry a multi-entry modifier list");
        for (int i = 0; i < modifiers.size(); i++) {
            assertEquals(Set.of("id", "level"), modifiers.getCompound(i).getAllKeys(),
                    "ADR-0004: a serialized modifier is id + level, never a class reference or a cached stat");
        }
    }

    /**
     * The same rule for embossing's <em>generated</em> ids (issue #154). Worth pinning separately
     * from the fixture above: {@code embossment.<material>} is built at application time from a
     * datapack material rather than picked from a fixed table, so it is the id most likely to grow a
     * companion field ("which traits did it add?") the day someone finds that convenient -- and the
     * day it does, every embossed tool in every existing world stops decoding.
     */
    @Test
    void aGeneratedEmbossmentIdIsStillNothingButIdAndLevel() throws Exception {
        CompoundTag tool = read(Path.of(
                SaveCompatCorpusTest.class.getResource(CORPUS + "/m3_tool_pickaxe_embossment.snbt").toURI()));
        ListTag modifiers = tool.getCompound("nbt").getCompound("components")
                .getList("forgeweave:modifiers", Tag.TAG_COMPOUND);

        CompoundTag embossment = null;
        for (int i = 0; i < modifiers.size(); i++) {
            if (modifiers.getCompound(i).getString("id").contains("embossment.")) {
                embossment = modifiers.getCompound(i);
            }
        }
        assertNotNull(embossment, "the fixture is meant to carry an embossment entry");
        assertEquals(Set.of("id", "level"), embossment.getAllKeys(),
                "ADR-0004 applies to generated ids too: an embossment is id + level, nothing more");
        assertEquals(1, embossment.getInt("level"), "an embossment is always level 1 (upstream's SingleAspect)");
    }

    /**
     * The non-vacuity check: a fixture that is corrupt in one field has to fail, or a green corpus
     * run would mean nothing. Deliberately kept outside {@link #CORPUS} so the walk above never
     * sees it.
     */
    @Test
    void aCorruptFixtureFailsToDecode() throws Exception {
        CompoundTag corrupt = read(Path.of(SaveCompatCorpusTest.class.getResource(CORRUPT).toURI()));

        assertThrows(IllegalStateException.class, () -> decodeAndReEncode(corrupt),
                "a level-0 modifier must not decode -- if this passes, the corpus walk proves nothing");
    }

    /**
     * Playtest checklist 1.0.0, line 19: a world saved at 0.6.0-beta.3 or earlier keeps its trait
     * names and effects, and its retired ids point at their replacement (issue #1103). The alias map
     * is the whole of that promise, so its size is pinned exactly: a retired id dropped from it
     * strands every saved tool still carrying it. The checklist says 123; the shipped map holds 124,
     * and the shipped map is what is asserted.
     */
    @Test
    void exactlyTheShippedHundredAndTwentyFourRetiredTraitIdsAreAliased() {
        assertEquals(124, TraitFamilies.aliases().size(), "#1103's retired trait ids");
    }

    /**
     * Playtest checklist 1.0.0, line 19, from the save side: the two {@code m1103_beta3_*} fixtures
     * were printed by the real assembly code at tag {@code mc1.21.1-v0.6.0-beta.3}, a pickaxe and a
     * chestplate whose stored trait lists name ids #1103 later retired. The corpus walk above proves
     * they decode with those ids kept verbatim; this proves each fixture really carries retired ids,
     * so the walk is not passing on a stack with nothing to remap, and that every stored id is either
     * still live or has an alias.
     */
    @Test
    void theBeta3FixturesCarryRetiredTraitIdsThatAllResolve() throws Exception {
        for (String name : List.of("m1103_beta3_pickaxe.snbt", "m1103_beta3_chestplate.snbt")) {
            CompoundTag fixture = read(Path.of(SaveCompatCorpusTest.class.getResource(CORPUS + "/" + name).toURI()));
            ListTag traits = fixture.getCompound("nbt").getCompound("components")
                    .getList("forgeweave:traits", Tag.TAG_STRING);
            List<ResourceLocation> retired = traits.stream()
                    .map(tag -> ResourceLocation.parse(tag.getAsString()))
                    .filter(TraitFamilies.aliases()::containsKey)
                    .toList();
            assertTrue(!retired.isEmpty(), name + " must carry at least one retired trait id, carries " + traits);
            for (ResourceLocation id : retired) {
                assertTrue(!TraitFamilies.aliases().containsKey(TraitFamilies.canonical(id)),
                        name + ": " + id + " must resolve straight to a live id");
            }
        }
    }

    // ------------------------------------------------------------------ decoding

    /** Decodes a fixture's committed snapshot with the real save path, then writes it back out. */
    private static CompoundTag decodeAndReEncode(CompoundTag fixture) {
        CompoundTag nbt = fixture.getCompound("nbt");
        String decoder = fixture.getString("decoder");
        RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, registries);
        return switch (decoder) {
            case "item_stack" -> {
                // getOrThrow rather than ItemStack#parse: a corrupt stack must blow up, not become EMPTY.
                ItemStack stack = ItemStack.CODEC.parse(ops, nbt).getOrThrow(IllegalStateException::new);
                yield (CompoundTag) ItemStack.CODEC.encodeStart(ops, stack).getOrThrow(IllegalStateException::new);
            }
            case "block_entity" -> {
                Block block = BuiltInRegistries.BLOCK.get(
                        ResourceLocation.parse(fixture.getString("block")));
                BlockEntity be = BlockEntity.loadStatic(BlockPos.ZERO, block.defaultBlockState(), nbt, registries);
                if (be == null) {
                    throw new IllegalStateException("block entity did not load: " + fixture.getString("what"));
                }
                yield be.saveWithId(registries);
            }
            // Issue #392: a datapack material is a serialized format like any other -- the same codec
            // is the registry-sync codec, so a shape change strands a connecting client the way a
            // component change strands a world. Snapshotted in NBT (what the sync packet carries)
            // rather than JSON, which is what the rest of the corpus is in.
            case "material" -> {
                Material material = Material.CODEC.parse(ops, nbt).getOrThrow(IllegalStateException::new);
                yield (CompoundTag) Material.CODEC.encodeStart(ops, material).getOrThrow(IllegalStateException::new);
            }
            default -> throw new IllegalStateException("unknown fixture decoder: " + decoder);
        };
    }

    private static CompoundTag read(Path file) throws IOException {
        try {
            return TagParser.parseTag(Files.readString(file, StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new AssertionError("fixture is not valid SNBT: " + file, e);
        }
    }

    /** Asserts every key in {@code expected} is present in {@code actual} with the same value, recursively. */
    private static void assertContains(CompoundTag expected, CompoundTag actual, String where) {
        for (String key : expected.getAllKeys()) {
            Tag want = expected.get(key);
            Tag got = actual.get(key);
            if (got == null) {
                fail(where + ": expected key '" + key + "' is missing from the re-encoded " + actual);
            }
            if (want instanceof CompoundTag wantCompound && got instanceof CompoundTag gotCompound) {
                assertContains(wantCompound, gotCompound, where + "." + key);
            } else {
                assertEquals(want, got, where + ": '" + key + "' changed shape");
            }
        }
    }
}
