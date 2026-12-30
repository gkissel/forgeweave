package dev.gkissel.forgeweave.jei;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.transfer.IRecipeTransferInfo;

import dev.gkissel.forgeweave.menu.ForgeweaveMenus;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.menu.ToolStationTabs;
import dev.gkissel.forgeweave.modifier.ModifierLevelCost;

/**
 * JEI's [+] button for modifier application recipes into the Tool Station (docs/SCOPE.md M2 issue
 * #109), following {@link RepairTransferHandler}'s shape: the repair tab is also the modify tab
 * ({@code menu.ToolStationMenu}'s class javadoc), so this always forces that tab first through the
 * same {@link ToolStationMenu#clickMenuButton} path the sidebar buttons use, then fills the reagent.
 *
 * <p>Unlike a repair or assembly transfer, there is no recipe-specific item to put in the head slot
 * ({@link ToolStationMenu#HEAD_SLOT}) -- any assembled tool with a free modifier slot works ({@code
 * modifier.ModifierApplication#resolve}) -- so only the free slots are filled; {@link
 * ModifierApplicationCategory}'s tool icon is a {@code RENDER_ONLY} slot for exactly this reason.
 *
 * <p>JEI moves the count each slot shows. It picks an alternative for every slot by itself, though,
 * which would pair 50 redstone with the 5 that go beside 5 redstone blocks, so {@link #transferRecipe}
 * hands it one whole way to pay at a time: the one on screen if the player has it, else any other.
 */
final class ModifierApplicationTransferHandler implements IRecipeTransferInfo<ToolStationMenu, ModifierLevelCost>,
        IRecipeTransferHandler<ToolStationMenu, ModifierLevelCost> {
    /** The packet JEI moves amounts with. A server with an older JEI does not know it, and would move one of each. */
    private static final Identifier COUNTED_TRANSFER =
            Identifier.fromNamespaceAndPath("jei", "recipe_transfer_counted");

    private final IRecipeTransferHandlerHelper helper;
    private final IRecipeTransferHandler<ToolStationMenu, ModifierLevelCost> delegate;

    ModifierApplicationTransferHandler(IRecipeTransferHandlerHelper helper) {
        this.helper = helper;
        this.delegate = helper.createUnregisteredRecipeTransferHandler(this);
    }

    @Override
    public Class<ToolStationMenu> getContainerClass() {
        return ToolStationMenu.class;
    }

    @Override
    public Optional<MenuType<ToolStationMenu>> getMenuType() {
        return Optional.of(ForgeweaveMenus.TOOL_STATION.get());
    }

    @Override
    public RecipeType<ModifierLevelCost> getRecipeType() {
        return ModifierApplicationCategory.TYPE;
    }

    /** No button for a cost the station's slots cannot hold in one go. */
    @Override
    public boolean canHandle(ToolStationMenu container, ModifierLevelCost cost) {
        return IntStream.range(0, cost.ways()).anyMatch(way -> ModifierLevelCost.fits(cost.way(way)));
    }

    /** The free slots, in the ring's order -- the tool slot is never JEI's to fill (see the class javadoc). */
    @Override
    public List<Slot> getRecipeSlots(ToolStationMenu container, ModifierLevelCost cost) {
        return IntStream.rangeClosed(ToolStationMenu.BINDING_SLOT, ToolStationMenu.EXTRA_SLOT_3)
                .mapToObj(container::getSlot).toList();
    }

    @Override
    public List<Slot> getInventorySlots(ToolStationMenu container, ModifierLevelCost cost) {
        List<Slot> slots = new ArrayList<>();
        for (int i = ToolStationMenu.CONTAINER_SLOTS; i < container.slots.size(); i++) {
            slots.add(container.getSlot(i));
        }
        return slots;
    }

    @Override
    public IRecipeTransferError transferRecipe(ToolStationMenu container, ModifierLevelCost cost,
            IRecipeSlotsView recipeSlotsView, Player player, boolean maxTransfer, boolean doTransfer) {
        IRecipeSlotsView wanted = cost.together()
                ? payable(container, cost, recipeSlotsView, player) : recipeSlotsView;
        IRecipeTransferError problem = delegate.transferRecipe(container, cost, wanted, player, maxTransfer, false);
        if (problem != null) {
            return problem;
        }
        if (needsAmounts(wanted) && !serverMovesAmounts()) {
            return error("no_counts");
        }
        if (!StationFill.hasRoom(container, getRecipeSlots(container, cost), taken(container, wanted))) {
            return error("inventory_full");
        }
        if (doTransfer) {
            selectRepairTab(container);
        }
        return delegate.transferRecipe(container, cost, wanted, player, maxTransfer, doTransfer);
    }

    /** {@code view} with only one way to pay in it: the one it shows, unless the player only has another. */
    private IRecipeSlotsView payable(ToolStationMenu container, ModifierLevelCost cost, IRecipeSlotsView view,
            Player player) {
        List<IRecipeSlotView> inputs = view.getSlotViews(RecipeIngredientRole.INPUT);
        // Off the slots, not off the cost: the page leaves out a way that has a hidden item in it.
        List<Integer> ways = IntStream.range(0, inputs.getFirst().getAllIngredientsList().size())
                .filter(way -> ModifierLevelCost.fits(stacks(only(inputs, way)))).boxed()
                .sorted(Comparator.comparing(way -> !shows(inputs, way))).toList();
        for (int way : ways) {
            IRecipeSlotsView only = only(inputs, way);
            if (delegate.transferRecipe(container, cost, only, player, false, false) == null) {
                return only;
            }
        }
        return ways.isEmpty() ? view : only(inputs, ways.getFirst());
    }

    private IRecipeTransferError error(String reason) {
        return helper.createUserErrorWithTooltip(
                Component.translatable("jei.category.forgeweave.modifier_application." + reason));
    }

    /** What JEI is going to load: of a slot with several items, the first one there is enough of. */
    private static List<ItemStack> taken(ToolStationMenu container, IRecipeSlotsView view) {
        return view.getSlotViews(RecipeIngredientRole.INPUT).stream().map(slot -> slot.getItemStacks()
                .filter(stack -> container.slots.stream().map(Slot::getItem)
                        .filter(held -> ItemStack.isSameItemSameComponents(held, stack)).mapToInt(ItemStack::getCount).sum()
                        >= stack.getCount())
                .findFirst().orElse(ItemStack.EMPTY)).toList();
    }

    private static List<ItemStack> stacks(IRecipeSlotsView view) {
        return view.getSlotViews(RecipeIngredientRole.INPUT).stream().flatMap(IRecipeSlotView::getItemStacks).toList();
    }

    private static boolean needsAmounts(IRecipeSlotsView view) {
        return stacks(view).stream().anyMatch(stack -> stack.getCount() > 1);
    }

    private static boolean serverMovesAmounts() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection != null && connection.hasChannel(COUNTED_TRANSFER);
    }

    private static boolean shows(List<IRecipeSlotView> inputs, int way) {
        return inputs.stream().allMatch(slot ->
                Objects.equals(slot.getDisplayedIngredient().orElse(null), slot.getAllIngredientsList().get(way)));
    }

    private static IRecipeSlotsView only(List<IRecipeSlotView> inputs, int way) {
        List<IRecipeSlotView> slots = inputs.stream().<IRecipeSlotView>map(slot -> new OneWay(slot, way)).toList();
        return () -> slots;
    }

    /** A recipe slot that holds one of its alternatives, or nothing where that one leaves the slot empty. */
    private record OneWay(IRecipeSlotView slot, int way) implements IRecipeSlotView {
        @Override
        public List<ITypedIngredient<?>> getAllIngredientsList() {
            return getDisplayedIngredient().<List<ITypedIngredient<?>>>map(List::of).orElse(List.of());
        }

        @Override
        public Stream<ITypedIngredient<?>> getAllIngredients() {
            return getAllIngredientsList().stream();
        }

        @Override
        public Optional<ITypedIngredient<?>> getDisplayedIngredient() {
            return Optional.ofNullable(slot.getAllIngredientsList().get(way));
        }

        @Override
        public boolean isEmpty() {
            return getDisplayedIngredient().isEmpty();
        }

        @Override
        public Optional<String> getSlotName() {
            return slot.getSlotName();
        }

        @Override
        public Optional<TagKey<?>> getTagKey() {
            return Optional.empty();
        }

        @Override
        public Stream<ITypedIngredient<?>> getDisplayedIngredients() {
            return getAllIngredients();
        }

        @Override
        public RecipeIngredientRole getRole() {
            return slot.getRole();
        }

        @Override
        public void drawHighlight(GuiGraphicsExtractor guiGraphics, int color) {
            slot.drawHighlight(guiGraphics, color);
        }
    }

    /** Clicks the repair/modify tab through the same path {@code ToolStationScreen}'s sidebar buttons use. */
    private static void selectRepairTab(ToolStationMenu container) {
        if (container.getSelectedTab() == ToolStationTabs.REPAIR) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (container.clickMenuButton(minecraft.player, ToolStationTabs.REPAIR)) {
            minecraft.gameMode.handleInventoryButtonClick(container.containerId, ToolStationTabs.REPAIR);
        }
    }
}
