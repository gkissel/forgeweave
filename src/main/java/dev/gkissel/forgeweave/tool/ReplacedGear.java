package dev.gkissel.forgeweave.tool;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.client.event.GatherSkippedAttributeTooltipsEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.recipe.GearConversion;

/**
 * The {@code disableReplacedGear} option: gear Forgeweave has its own version of does nothing in a player's
 * hands and cannot be worn. Off by default.
 *
 * <p>The rule is about who holds the item, never about the item, so mobs keep the full use of theirs. The
 * mixins ask {@link #blocks} at the few places where the game reads a player's tool, and hand it an empty hand
 * instead. Nothing is written to the stack, so the item is as it was once the option is off again.
 *
 * <p>What counts is the item tag {@link #ALL}, in one subgroup per content family. A family that is switched off
 * gives its vanilla gear back, since a player could not build the replacement.
 */
public final class ReplacedGear {

    /** Everything the option covers. An item listed here and in no {@link Family} is covered whatever the families say. */
    public static final TagKey<Item> ALL = tag("replaced_gear");

    /** The subgroups of {@link #ALL}, each under the content family that replaces it. */
    public enum Family {
        HARVEST_TOOLS(ForgeweaveConfig.HARVEST_TOOLS),
        MELEE_WEAPONS(ForgeweaveConfig.MELEE_WEAPONS),
        RANGED_WEAPONS(ForgeweaveConfig.RANGED_WEAPONS),
        ARMOR(ForgeweaveConfig.ARMOR);

        private final TagKey<Item> tag = ReplacedGear.tag("replaced_gear/" + name().toLowerCase(Locale.ROOT));
        private final ModConfigSpec.BooleanValue toggle;

        Family(ModConfigSpec.BooleanValue toggle) {
            this.toggle = toggle;
        }

        public TagKey<Item> tag() {
            return tag;
        }

        private int bit() {
            return 1 << ordinal();
        }
    }

    /** Set in {@link #active} whenever the option is on, so that it is not 0 with every family off. */
    private static final int ON = 1 << Family.values().length;

    /** Set in {@link #active} next to {@link #ON} while plain gear converts, which the tooltip mentions. */
    private static final int CONVERTS = ON << 1;

    private static final List<EquipmentSlot> WORN =
            List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    /** What the server last said, see {@link Payload}. 0 while not connected. */
    private static volatile int onThisServer;

    /** Server thread only: what {@link #active} was when the players' equipment was last put right. */
    private static int applied;

    public static void register(IEventBus modBus, IEventBus gameBus) {
        modBus.addListener(ReplacedGear::onConfigChanged);
        gameBus.addListener(ReplacedGear::onDatapackSync);
        gameBus.addListener((ServerStoppedEvent event) -> applied = 0); // the next world starts over
        gameBus.addListener(ReplacedGear::onPlayerTick);
        gameBus.addListener(ReplacedGear::onTooltip);
        gameBus.addListener(ReplacedGear::onAttributeTooltip);
    }

    /** Whether {@code stack} does nothing for {@code holder}. Always false for anything but a player. */
    public static boolean blocks(@Nullable Entity holder, ItemStack stack) {
        if (!(holder instanceof Player player) || stack.isEmpty()) {
            return false;
        }
        int active = active(player.level().isClientSide);
        return active != 0 && covers(active, stack)
                && (!player.isFakePlayer() || ForgeweaveConfig.read(ForgeweaveConfig.REPLACED_GEAR_FAKE_PLAYERS));
    }

    /** {@code stack}, or an empty hand when it does nothing for {@code holder}. */
    public static ItemStack usable(@Nullable Entity holder, ItemStack stack) {
        return blocks(holder, stack) ? ItemStack.EMPTY : stack;
    }

    /**
     * Asks {@code question} with the player's main hand empty for that long, if the item in it is blocked. Mining
     * speed and the harvest check go this way because other mods answer them too, from the tool they find in the
     * hand: Apotheosis' Omnetic, Apothic Enchanting's Miner's Fervor. Only for questions that move no items.
     */
    public static <T> T barehanded(Player player, Supplier<T> question) {
        Inventory inventory = player.getInventory();
        ItemStack held = inventory.getSelected();
        if (!blocks(player, held)) {
            return question.get();
        }
        int slot = inventory.selected;
        inventory.items.set(slot, ItemStack.EMPTY);
        try {
            return question.get();
        } finally {
            inventory.items.set(slot, held);
        }
    }

    /** 0 with the option off, else {@link #ON} and the bit of every family a player can still build from. */
    private static int active(boolean clientSide) {
        if (clientSide) {
            return onThisServer;
        }
        if (!ForgeweaveConfig.read(ForgeweaveConfig.DISABLE_REPLACED_GEAR)) {
            return 0;
        }
        int active = ON;
        for (Family family : Family.values()) {
            if (ForgeweaveConfig.enabled(family.toggle)) {
                active |= family.bit();
            }
        }
        if (GearConversion.enabled()) {
            active |= CONVERTS;
        }
        return active;
    }

    private static boolean covers(int active, ItemStack stack) {
        if (!stack.is(ALL)) {
            return false;
        }
        boolean inAFamily = false;
        for (Family family : Family.values()) {
            if (stack.is(family.tag)) {
                if ((active & family.bit()) != 0) {
                    return true;
                }
                inAFamily = true;
            }
        }
        return !inAFamily;
    }

    /**
     * The attack damage a swing starts from: {@code damage}, less what a blocked weapon adds to it. The weapon's
     * modifiers are normally not on the player at all. Better Combat, Epic Fight and Create's Deployer put them
     * there themselves around a hit, so they come off again here.
     */
    public static double attackDamage(Player player, double damage) {
        ItemStack held = player.getMainHandItem();
        AttributeInstance real = player.getAttribute(Attributes.ATTACK_DAMAGE);
        if (real == null || !blocks(player, held)) {
            return damage;
        }
        AttributeInstance bare = new AttributeInstance(Attributes.ATTACK_DAMAGE, changed -> {});
        bare.replaceFrom(real);
        held.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.is(Attributes.ATTACK_DAMAGE) && modifier.equals(bare.getModifier(modifier.id()))) {
                bare.removeModifier(modifier.id());
            }
        });
        return bare.getValue();
    }

    /**
     * Takes blocked armor off, whichever way it got on: a dispenser, a command, the creative inventory, or worn
     * before the option was switched on. Before the player's own tick, so its armor points never count.
     */
    private static void onPlayerTick(PlayerTickEvent.Pre event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || active(false) == 0) {
            return;
        }
        for (EquipmentSlot slot : WORN) {
            ItemStack worn = player.getItemBySlot(slot);
            if (blocks(player, worn) && giveBack(player, worn)) {
                player.setItemSlot(slot, ItemStack.EMPTY);
            }
        }
    }

    /**
     * Into a free slot, else on the ground for this player only and without the 5 minute limit. False when the
     * piece found no place and has to stay where it is for now: another mod refused the item entity, or the player
     * is in creative, where picking an item up with a full inventory deletes it. An item with an entity of its own
     * is refused as well, but by then NeoForge has removed the plain one and queued the other.
     */
    private static boolean giveBack(Player player, ItemStack stack) {
        Inventory inventory = player.getInventory();
        int free = inventory.getFreeSlot();
        if (free >= 0) {
            inventory.setItem(free, stack);
            return true;
        }
        if (player.hasInfiniteMaterials()) {
            return false;
        }
        ItemEntity dropped = new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), stack);
        dropped.setNoPickUpDelay();
        dropped.setTarget(player.getUUID());
        dropped.setUnlimitedLifetime();
        return player.level().addFreshEntity(dropped) || dropped.isRemoved();
    }

    private static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (blocks(event.getEntity(), stack)) {
            event.getToolTip().add(Math.min(1, event.getToolTip().size()),
                    Component.translatable(builtAtTheForge(stack.getItem()) ? "tooltip.forgeweave.replaced_gear.tool_forge"
                            : (active(event.getEntity().level().isClientSide) & CONVERTS) != 0
                                    && GearConversion.convert(event.getEntity().registryAccess(), stack).isPresent()
                                    ? "tooltip.forgeweave.replaced_gear.convert"
                                    : "tooltip.forgeweave.replaced_gear").withStyle(ChatFormatting.RED));
        }
    }

    /** Damage, attack speed and armor that do not count are not listed. Enchantments stay, since the item keeps them. */
    private static void onAttributeTooltip(GatherSkippedAttributeTooltipsEvent event) {
        if (blocks(event.getContext().player(), event.getStack())) {
            event.setSkipAll(true);
        }
    }

    /** The kinds whose Forgeweave version the Tool Station cannot build. */
    private static boolean builtAtTheForge(Item item) {
        return item instanceof CrossbowItem || item instanceof MaceItem || item instanceof TridentItem;
    }

    private static void onConfigChanged(ModConfigEvent.Reloading event) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && event.getConfig().getType() == ModConfig.Type.SERVER) {
            server.execute(() -> refresh(server));
        }
    }

    /** A joining player only needs the payload: nothing they hold has been applied yet. */
    private static void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() != null) {
            applied |= active(false);
            Payload.send(event.getPlayer());
        } else {
            refresh(event.getPlayerList().getServer());
        }
    }

    /** After a change to the configuration or the tags. Touches nobody while the option was off and stays off. */
    public static void refresh(MinecraftServer server) {
        int before = applied;
        applied = active(false);
        if ((before | applied) != 0) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                reapplyEquipment(player);
                Payload.send(player);
            }
        }
    }

    /**
     * The game applies an item's modifiers when the item changes, which it does not when the option or the tag
     * does. This puts what the player holds and wears right, and lowers a shield or a bow that no longer works.
     */
    public static void reapplyEquipment(Player player) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = player.getItemBySlot(slot);
            boolean blocked = blocks(player, stack);
            stack.forEachModifier(slot, (attribute, modifier) -> {
                AttributeInstance instance = player.getAttribute(attribute);
                if (instance != null) {
                    instance.removeModifier(modifier.id());
                    if (!blocked) {
                        instance.addTransientModifier(modifier);
                    }
                }
            });
            if (blocked) {
                EnchantedItemInUse inUse = new EnchantedItemInUse(stack, slot, player);
                stack.getAllEnchantments(player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)).entrySet()
                        .forEach(entry -> entry.getKey().value().stopLocationBasedEffects(entry.getIntValue(), inUse, player));
            }
        }
        if (player.isUsingItem() && blocks(player, player.getUseItem())) {
            player.stopUsingItem();
        }
    }

    /** The client left the server. The next one says again what it blocks. */
    public static void forgetServer() {
        onThisServer = 0;
    }

    private static TagKey<Item> tag(String path) {
        return ItemTags.create(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, path));
    }

    private ReplacedGear() {}

    /**
     * Server to client: {@link #active}. The client works out its own mining speed and what a click does, and
     * NeoForge sends the configuration only while joining, so an edit to it would leave the two disagreeing.
     */
    public record Payload(int active) implements CustomPacketPayload {
        public static final Type<Payload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "replaced_gear"));

        public static final StreamCodec<RegistryFriendlyByteBuf, Payload> STREAM_CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Payload::active, Payload::new);

        @Override
        public Type<Payload> type() {
            return TYPE;
        }

        /** Registered from {@code Forgeweave}'s {@code RegisterPayloadHandlersEvent} listener. */
        public static void register(PayloadRegistrar registrar) {
            registrar.optional().playToClient(TYPE, STREAM_CODEC, (payload, context) -> onThisServer = payload.active);
        }

        private static void send(ServerPlayer player) {
            if (player.connection.hasChannel(TYPE)) {
                PacketDistributor.sendToPlayer(player, new Payload(ReplacedGear.active(false)));
            }
        }
    }
}
