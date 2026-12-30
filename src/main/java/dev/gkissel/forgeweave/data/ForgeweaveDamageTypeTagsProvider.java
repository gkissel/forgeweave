package dev.gkissel.forgeweave.data;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.DamageTypeTagsProvider;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;


import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.combat.DamageDebt;
import dev.gkissel.forgeweave.combat.Protection;
import dev.gkissel.forgeweave.trait.HitWave;

/**
 * The five protection damage-type tags (issue #680, M4-5) -- the 1.20 clone's
 * {@code DamageTypeTagProvider} rows for {@code TinkerTags.DamageTypes}, vanilla members only (the
 * clone's own fluid/shock damage types and its Twilight Forest optionals have no Forgeweave
 * counterpart). Read by {@link Protection}.
 */
public class ForgeweaveDamageTypeTagsProvider extends DamageTypeTagsProvider {
    public ForgeweaveDamageTypeTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider) {
        super(output, lookupProvider, Forgeweave.MODID);
    }

    @Override
    protected void addTags(HolderLookup.Provider provider) {
        tag(Protection.MELEE_PROTECTION).add(DamageTypes.PLAYER_ATTACK, DamageTypes.MOB_ATTACK,
                DamageTypes.MOB_ATTACK_NO_AGGRO, DamageTypes.CRAMMING, DamageTypes.STING,
                DamageTypes.SPEAR); // #1261: a stab is a melee blow, with a damage type of its own since 1.21.11
        tag(Protection.PROJECTILE_PROTECTION).addTag(DamageTypeTags.IS_PROJECTILE)
                .add(DamageTypes.FALLING_ANVIL, DamageTypes.FALLING_BLOCK, DamageTypes.FALLING_STALACTITE);
        tag(Protection.FIRE_PROTECTION).addTags(DamageTypeTags.IS_FIRE, DamageTypeTags.IS_LIGHTNING);
        tag(Protection.BLAST_PROTECTION).addTag(DamageTypeTags.IS_EXPLOSION);
        // Issue #1735. A wave of heat is the player's attack. The delayed part of a blow has met armor,
        // enchantments and effects already, and is neither a new blow nor a new grudge. Optional, because
        // data generation knows vanilla's damage types only.
        tag(DamageTypeTags.IS_PLAYER_ATTACK).addOptional(HitWave.DAMAGE_TYPE);
        tag(DamageTypeTags.NO_KNOCKBACK).addOptional(HitWave.DAMAGE_TYPE).addOptional(DamageDebt.DELAYED);
        for (TagKey<DamageType> skipped : List.of(DamageTypeTags.BYPASSES_ARMOR, DamageTypeTags.BYPASSES_EFFECTS,
                DamageTypeTags.BYPASSES_ENCHANTMENTS, DamageTypeTags.BYPASSES_RESISTANCE, DamageTypeTags.BYPASSES_SHIELD,
                DamageTypeTags.BYPASSES_WOLF_ARMOR, DamageTypeTags.BYPASSES_COOLDOWN, DamageTypeTags.NO_IMPACT,
                DamageTypeTags.NO_ANGER)) {
            tag(skipped).addOptional(DamageDebt.DELAYED);
        }
        tag(Protection.MAGIC_PROTECTION).addTag(DamageTypeTags.WITCH_RESISTANT_TO)
                .add(DamageTypes.WITHER, DamageTypes.WITHER_SKULL, DamageTypes.DRAGON_BREATH);
    }
}
