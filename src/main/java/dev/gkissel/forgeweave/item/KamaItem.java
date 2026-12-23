package dev.gkissel.forgeweave.item;

import java.util.List;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

import net.neoforged.neoforge.common.IShearable;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.tool.AoeHarvest;
import dev.gkissel.forgeweave.tool.CropHarvest;
import dev.gkissel.forgeweave.tool.EntityShear;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * The kama (docs/SCOPE.md M3 issue #156): upstream {@code tools/tools/Kama.java}'s harvest sickle.
 * Its two utility innates are parity ports:
 *
 * <ul>
 *   <li><b>Shears</b> ({@code itemInteractionForEntity} -> {@code shearEntity}, NOTICE.md): mirrors
 *       vanilla {@code ShearsItem#interactLivingEntity} against the same {@link IShearable}
 *       capability (sheep, mooshroom, snow golem, and any modded entity implementing it) rather than
 *       hardcoding a species list -- "shearable things per vanilla shears behavior where sensible".
 *   <li><b>Right-click crop harvest+replant</b> ({@code onItemRightClick} -> {@code harvestCrop}/
 *       {@code doHarvestCrop}, NOTICE.md): {@link CropHarvest}.
 * </ul>
 *
 * <p>The kama digs two block tags: {@code minecraft:mineable/hoe} (docs/SCOPE.md issue #298, the
 * scythe's tag too, which keeps hay bales, sculk and the rest of vanilla's hoe set fast) and
 * {@link #EFFECTIVE}, upstream's own {@code Kama#effective_materials}, for cobweb, vines, plants,
 * gourds and cactus, which no vanilla tag covers.
 */
public class KamaItem extends ToolItem {

    /**
     * Upstream's {@code Kama#effective_materials}: web, leaves, plants, vine, gourd and cactus, as
     * 1.21 blocks ({@code ForgeweaveBlockTagsProvider}). The kama digs them at full speed and shears
     * them, see {@code ToolItem#abilitiesFor}; extra blocks an expander adds are sheared the same
     * way, as upstream's {@code breakExtraBlock} -> {@code shearExtraBlock} does.
     */
    public static final TagKey<Block> EFFECTIVE = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "kama_effective"));

    public KamaItem(Properties properties) {
        super(properties, ToolConstants.KAMA, List.of(BlockTags.MINEABLE_WITH_HOE, EFFECTIVE), true,
                ForgeweaveInnates.REAP, AoeHarvest.Shape.SINGLE);
    }

    /** Shears {@link IShearable} entities (sheep, mooshroom, snow golem, ...); see the class javadoc. */
    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        return EntityShear.shearAt(stack, player, target, hand);
    }

    /**
     * Harvests and replants the mature crop under the cursor. The rules are {@link CropHarvest}'s --
     * shared with the scythe (issue #157), whose 3x3x3 harvest is the same port over more blocks.
     */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        return isBroken(context.getItemInHand()) ? InteractionResult.PASS : CropHarvest.harvestAt(context);
    }
}
