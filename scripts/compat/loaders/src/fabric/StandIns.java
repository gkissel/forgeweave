package census;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.Encoder;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;

import net.minecraft.advancements.triggers.SimpleCriterionTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.predicates.DataComponentPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.InclusiveRange;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import net.fabricmc.fabric.api.event.registry.DynamicRegistries;

/**
 * Gives the data something to refer to while the Fabric mod does not register everything yet: a plain item,
 * block, fluid and so on for every id the NeoForge server had and this one lacks. An id the mod registers
 * itself is left alone, so the stand-ins go away on their own as the port fills in. Only with
 * {@code -Dforgeweave.standins=<NeoForge census>}.
 *
 * <p>What they prove: every file is read by the real game with its real load conditions, tags, vanilla
 * recipes, loot tables, advancements, features and Fabric ingredients. What they do not prove: that our own
 * recipe serializers and datapack registries accept the files, which takes the mod's own codecs.
 */
final class StandIns {
    private static final Map<String, Integer> COUNTS = new TreeMap<>();

    private StandIns() {}

    static void register() {
        String source = System.getProperty("forgeweave.standins");
        if (source == null) {
            return;
        }
        Map<Identifier, String> states = new HashMap<>();
        Map<String, List<Identifier>> entries = new TreeMap<>();
        for (String line : read(Path.of(source))) {
            String[] field = line.split("\t", -1);
            if (field[0].equals("block")) {
                states.put(Identifier.parse(field[1]), field[2]);
            } else if (field[0].equals("entry")) {
                entries.computeIfAbsent(field[1], key -> new ArrayList<>()).add(Identifier.parse(field[2]));
            }
        }
        fill(entries, BuiltInRegistries.BLOCK, id -> StandInBlock.create(id, states.get(id)));
        fill(entries, BuiltInRegistries.ITEM, id -> new Item(new Item.Properties().setId(key(Registries.ITEM, id))));
        fill(entries, BuiltInRegistries.FLUID, id -> new StandInFluid());
        fill(entries, BuiltInRegistries.ENTITY_TYPE, id -> EntityType.Builder.createNothing(MobCategory.MISC)
                .build(key(Registries.ENTITY_TYPE, id)));
        fill(entries, BuiltInRegistries.MOB_EFFECT, id -> new MobEffect(MobEffectCategory.NEUTRAL, 0) {});
        fill(entries, BuiltInRegistries.SOUND_EVENT, SoundEvent::createVariableRangeEvent);
        fill(entries, BuiltInRegistries.DATA_COMPONENT_TYPE, id -> DataComponentType.<JsonElement>builder()
                .persistent(json(StandIns::anything)).build());
        fill(entries, BuiltInRegistries.DATA_COMPONENT_PREDICATE_TYPE, id -> new DataComponentPredicate.ConcreteType<>(
                json(StandIns::anything).<DataComponentPredicate>xmap(read -> components -> false, predicate -> null)));
        fill(entries, BuiltInRegistries.TRIGGER_TYPES, id -> new StandInTrigger());
        fill(entries, BuiltInRegistries.RECIPE_TYPE, id -> new RecipeType<>() {});
        fill(entries, BuiltInRegistries.RECIPE_SERIALIZER, StandInRecipe::serializer);
        fill(entries, BuiltInRegistries.PLACEMENT_MODIFIER_TYPE, id -> StandInPlacement.newCodec());
        fill(entries, BuiltInRegistries.STRUCTURE_TYPE, id -> StandInStructure.newType());
        for (String registry : entries.keySet()) {
            if (!registry.startsWith("forgeweave:")) {
                continue;
            }
            try {
                DynamicRegistries.registerSynced(ResourceKey.<JsonElement>createRegistryKey(Identifier.parse(registry)),
                        json(StandIns::ingredients));
                COUNTS.put("registry " + registry, 1);
            } catch (IllegalArgumentException alreadyThere) {
                // The mod has the registry itself.
            }
        }
        System.out.println("STAND-INS " + COUNTS.entrySet().stream()
                .map(count -> count.getValue() + " " + count.getKey()).collect(Collectors.joining(", ")));
    }

    private static List<String> read(Path file) {
        try {
            return Files.readAllLines(file);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static <T> ResourceKey<T> key(ResourceKey<? extends Registry<T>> registry, Identifier id) {
        return ResourceKey.create(registry, id);
    }

    @SuppressWarnings("unchecked")
    private static <T> void fill(Map<String, List<Identifier>> entries, Registry<T> registry, Function<Identifier, ?> make) {
        String name = registry.key().identifier().toString();
        for (Identifier id : entries.getOrDefault(name, List.of())) {
            if (!registry.containsKey(id)) {
                Registry.register(registry, id, (T) make.apply(id));
                COUNTS.merge(registry.key().identifier().getPath(), 1, Integer::sum);
            }
        }
    }

    /** Reads any JSON and hands it, with the registries it is being read with, to {@code check}. */
    private static Codec<JsonElement> json(Function<Read, DataResult<?>> check) {
        return Codec.of(Encoder.error("a stand-in is never written"), new Decoder<>() {
            @Override
            public <T> DataResult<Pair<JsonElement, T>> decode(DynamicOps<T> ops, T input) {
                JsonElement element = ops.convertTo(JsonOps.INSTANCE, input);
                return check.apply(new Read(element, reader(ops)))
                        .map(ignored -> Pair.of(element, ops.empty()));
            }
        });
    }

    private record Read(JsonElement json, Function<JsonElement, DataResult<Ingredient>> ingredient) {}

    private static <T> Function<JsonElement, DataResult<Ingredient>> reader(DynamicOps<T> ops) {
        return element -> Ingredient.CODEC.parse(ops, JsonOps.INSTANCE.convertTo(ops, element));
    }

    private static DataResult<?> anything(Read read) {
        return DataResult.success(read);
    }

    /** Every Fabric ingredient anywhere in the file has to be one Fabric can read. */
    private static DataResult<?> ingredients(Read read) {
        if (read.json() instanceof JsonObject object && object.has("fabric:type")) {
            return read.ingredient().apply(object);
        }
        List<JsonElement> children = switch (read.json()) {
            case JsonObject object -> List.copyOf(object.asMap().values());
            case com.google.gson.JsonArray array -> array.asList();
            default -> List.of();
        };
        return children.stream().map(child -> ingredients(new Read(child, read.ingredient())))
                .<DataResult<?>>map(result -> result).filter(DataResult::isError).findFirst()
                .orElseGet(() -> DataResult.success(read));
    }

    private static final class StandInBlock extends Block {
        /** {@code Block}'s constructor asks for the properties before a field of ours could hold them. */
        private static String next;

        private StandInBlock(Properties properties) {
            super(properties);
        }

        static Block create(Identifier id, String states) {
            next = states;
            return new StandInBlock(BlockBehaviour.Properties.of().setId(key(Registries.BLOCK, id)));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            if (next == null || next.isEmpty()) {
                return;
            }
            for (String property : next.split(";")) {
                String[] nameAndValues = property.split("=");
                builder.add(new Names(nameAndValues[0], List.of(nameAndValues[1].split("\\|"))));
            }
        }
    }

    /** A block state property that knows only the names of its values. */
    private static final class Names extends Property<String> {
        private final List<String> values;

        Names(String name, List<String> values) {
            super(name, String.class);
            this.values = values;
        }

        @Override
        public List<String> getPossibleValues() {
            return values;
        }

        @Override
        public String getName(String value) {
            return value;
        }

        @Override
        public Optional<String> getValue(String name) {
            return values.contains(name) ? Optional.of(name) : Optional.empty();
        }

        @Override
        public int getInternalIndex(String value) {
            return values.indexOf(value);
        }
    }

    private static final class StandInFluid extends Fluid {
        StandInFluid() {
            super(Properties.of());
        }

        @Override
        protected boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, FluidState other, Direction direction) {
            return true;
        }

        @Override
        protected Vec3 getFlow(BlockGetter level, BlockPos pos, FluidState state) {
            return Vec3.ZERO;
        }

        @Override
        public int getTickDelay(LevelReader level) {
            return 0;
        }

        @Override
        public float getHeight(FluidState state, BlockGetter level, BlockPos pos) {
            return 0;
        }

        @Override
        public float getOwnHeight(FluidState state) {
            return 0;
        }

        @Override
        protected BlockState createLegacyBlock(FluidState state) {
            return Blocks.AIR.defaultBlockState();
        }

        @Override
        public boolean isSource(FluidState state) {
            return true;
        }

        @Override
        public boolean isFalling(FluidState state) {
            return false;
        }

        @Override
        public int getAmount(FluidState state) {
            return 0;
        }

        @Override
        public VoxelShape getShape(FluidState state, BlockGetter level, BlockPos pos) {
            return Shapes.empty();
        }
    }

    private static final class StandInTrigger extends SimpleCriterionTrigger<StandInTrigger.Instance> {
        record Instance() implements SimpleCriterionTrigger.SimpleInstance {
            @Override
            public Optional<Holder<net.minecraft.world.level.storage.loot.predicates.LootItemCondition>> player() {
                return Optional.empty();
            }
        }

        @Override
        public Codec<Instance> codec() {
            return MapCodec.unitCodec(new Instance());
        }
    }

    /**
     * Reads the ingredients the way our recipes lay them out, with the game's own ingredient codec. The
     * placement waits until it is asked for, since a recipe loads before its tags are filled in.
     */
    private record StandInRecipe(RecipeSerializer<StandInRecipe>[] serializer, Supplier<PlacementInfo> placement)
            implements Recipe<RecipeInput> {
        @SuppressWarnings({"unchecked", "deprecation"})
        static RecipeSerializer<StandInRecipe> serializer(Identifier id) {
            RecipeSerializer<StandInRecipe>[] self = new RecipeSerializer[1];
            Codec<StandInRecipe> codec = Codec.of(Encoder.error("a stand-in is never written"), new Decoder<>() {
                @Override
                public <T> DataResult<Pair<StandInRecipe, T>> decode(DynamicOps<T> ops, T input) {
                    return placement(ops, input).map(placement -> Pair.of(new StandInRecipe(self, placement), ops.empty()));
                }
            });
            self[0] = new RecipeSerializer<>(MapCodec.assumeMapUnsafe(codec), null);
            return self[0];
        }

        private static <T> DataResult<Supplier<PlacementInfo>> placement(DynamicOps<T> ops, T input) {
            if (ops.get(input, "pattern").isSuccess()) {
                return ShapedRecipePattern.MAP_CODEC.codec().parse(ops, input)
                        .map(pattern -> () -> PlacementInfo.createFromOptionals(pattern.ingredients()));
            }
            if (ops.get(input, "ingredients").result().isPresent()) {
                return Ingredient.CODEC.listOf().parse(ops, ops.get(input, "ingredients").getOrThrow())
                        .map(ingredients -> () -> PlacementInfo.create(ingredients));
            }
            if (ops.get(input, "ingredient").result().isPresent()) {
                return Ingredient.CODEC.parse(ops, ops.get(input, "ingredient").getOrThrow())
                        .map(ingredient -> () -> PlacementInfo.create(ingredient));
            }
            // A drying recipe is not one the recipe book can place, but its input still has to be readable.
            return ops.get(input, "input").result().isEmpty() ? DataResult.success(() -> PlacementInfo.NOT_PLACEABLE)
                    : Ingredient.CODEC.parse(ops, ops.get(input, "input").getOrThrow()).map(read -> () -> PlacementInfo.NOT_PLACEABLE);
        }

        @Override
        public PlacementInfo placementInfo() {
            return placement.get();
        }

        @Override
        public boolean matches(RecipeInput input, Level level) {
            return false;
        }

        @Override
        public ItemStack assemble(RecipeInput input) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean isSpecial() {
            return true;
        }

        @Override
        public boolean showNotification() {
            return false;
        }

        @Override
        public String group() {
            return "";
        }

        @Override
        public RecipeSerializer<StandInRecipe> getSerializer() {
            return serializer[0];
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public RecipeType<? extends Recipe<RecipeInput>> getType() {
            return (RecipeType) RecipeType.CRAFTING;
        }

        @Override
        public RecipeBookCategory recipeBookCategory() {
            return RecipeBookCategories.CRAFTING_MISC;
        }
    }

    /** A registry holds a codec once, so each id gets one of its own. */
    private record StandInPlacement(MapCodec<?>[] self) implements PlacementModifier {
        static MapCodec<StandInPlacement> newCodec() {
            MapCodec<?>[] self = new MapCodec<?>[1];
            MapCodec<StandInPlacement> codec = MapCodec.unit(new StandInPlacement(self));
            self[0] = codec;
            return codec;
        }

        @Override
        public void modify(PlacementContext context, RandomSource random, BlockPos origin, Consumer<BlockPos> output) {}

        @Override
        public InclusiveRange<Integer> modifyXzDomain(InclusiveRange<Integer> domain) {
            return domain;
        }

        @Override
        @SuppressWarnings("unchecked")
        public MapCodec<? extends PlacementModifier> codec() {
            return (MapCodec<StandInPlacement>) self[0];
        }
    }

    private static final class StandInStructure extends Structure {
        private final StructureType<?>[] type;

        private StandInStructure(StructureSettings settings, StructureType<?>[] type) {
            super(settings);
            this.type = type;
        }

        static StructureType<StandInStructure> newType() {
            StructureType<?>[] self = new StructureType<?>[1];
            MapCodec<StandInStructure> codec = simpleCodec(settings -> new StandInStructure(settings, self));
            StructureType<StandInStructure> type = () -> codec;
            self[0] = type;
            return type;
        }

        @Override
        protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
            return Optional.empty();
        }

        @Override
        public StructureType<?> type() {
            return type[0];
        }
    }
}
