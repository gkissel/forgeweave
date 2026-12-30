package dev.gkissel.forgeweave.fabric.event;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.entity.event.v1.EntityElytraEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.item.v1.EnchantingContext;
import net.fabricmc.fabric.api.item.v1.EnchantmentEvents;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.fabric.item.ItemHooks;

/** Posts the events Fabric API already has a callback for at the right moment. The mixins post the rest. */
public final class FabricCallbacks {

    /** Entities that replace a plain dropped item, waiting for the end of the tick to enter the world. */
    private record Replacement(ServerLevel level, Entity entity) {}

    private static final List<Replacement> REPLACEMENTS = new ArrayList<>();
    /** While one of them enters the world. It has had its turn, whatever kind of entity it is. */
    private static boolean placing;

    public static void install() {
        // Fabric asks right before the block goes, when every check that could still refuse is over.
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) ->
                !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player)).isCanceled());
        ServerEntityEvents.EQUIPMENT_CHANGE.register((entity, slot, from, to) ->
                NeoForge.EVENT_BUS.post(new LivingEquipmentChangeEvent(entity, slot, from, to)));
        ServerTickEvents.END_WORLD_TICK.register(level -> NeoForge.EVENT_BUS.post(new LevelTickEvent.Post(level)));
        ServerPlayerEvents.COPY_FROM.register((from, to, alive) -> NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(to, from, !alive)));

        EnchantmentEvents.ALLOW_ENCHANTING.register((enchantment, target, context) -> {
            if (!ItemHooks.answers(target)) {
                return TriState.DEFAULT;
            }
            boolean primary = context != EnchantingContext.PRIMARY || enchantment.value().definition().primaryItems()
                    .map(items -> items.contains(target.getItemHolder())).orElse(true);
            return TriState.of(primary && target.getItem().supportsEnchantment(target, enchantment));
        });

        EntityElytraEvents.CUSTOM.register((entity, tick) -> {
            ItemStack worn = entity.getItemBySlot(EquipmentSlot.CHEST);
            return ItemHooks.answers(worn) && worn.getItem().canElytraFly(worn, entity)
                    && (!tick || worn.getItem().elytraFlightTick(worn, entity, entity.getFallFlyingTicks()));
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!REPLACEMENTS.isEmpty()) {
                List<Replacement> due = List.copyOf(REPLACEMENTS);
                REPLACEMENTS.clear();
                placing = true;
                try {
                    due.forEach(FabricCallbacks::place);
                } finally {
                    placing = false;
                }
            }
        });
    }

    /** The code that dropped the item is done with it by now, and a listener copies what it set. */
    private static void place(Replacement replacement) {
        if (!NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(replacement.entity, replacement.level)).isCanceled()) {
            replacement.level.addFreshEntity(replacement.entity);
        }
    }

    /** Swaps a plain item entity for the one its item wants to be. {@code ServerLevelMixin} asks as one enters the world. */
    public static boolean replaced(Entity entity, ServerLevel level) {
        if (placing || entity.getClass() != ItemEntity.class) {
            return false;
        }
        ItemStack stack = ((ItemEntity) entity).getItem();
        Item item = stack.getItem();
        if (!ItemHooks.answers(item) || !item.hasCustomEntity(stack)) {
            return false;
        }
        Entity own = item.createEntity(level, entity, stack);
        if (own == null) {
            return false;
        }
        entity.discard();
        REPLACEMENTS.add(new Replacement(level, own));
        return true;
    }

    private FabricCallbacks() {}
}
