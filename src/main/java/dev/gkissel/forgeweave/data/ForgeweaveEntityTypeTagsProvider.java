package dev.gkissel.forgeweave.data;

import java.util.concurrent.CompletableFuture;

import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.EntityTypeTagsProvider;
import net.minecraft.world.entity.EntityType;

import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.modifier.VitalHearts;

/**
 * Which mobs drop Vital's hearts (issue #1500). Every boss another mod puts in {@code c:bosses} counts as
 * one here. The warden is in no such tag, so it is named.
 */
public class ForgeweaveEntityTypeTagsProvider extends EntityTypeTagsProvider {
    public ForgeweaveEntityTypeTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider,
            ExistingFileHelper existingFileHelper) {
        super(output, lookupProvider, Forgeweave.MODID, existingFileHelper);
    }

    @Override
    protected void addTags(HolderLookup.Provider provider) {
        tag(VitalHearts.FERAL.droppedBy()).add(EntityType.WITHER_SKELETON, EntityType.PIGLIN_BRUTE, EntityType.RAVAGER,
                EntityType.EVOKER, EntityType.ELDER_GUARDIAN, EntityType.BREEZE);
        tag(VitalHearts.SOVEREIGN.droppedBy()).addTag(Tags.EntityTypes.BOSSES).add(EntityType.WARDEN);
    }
}
