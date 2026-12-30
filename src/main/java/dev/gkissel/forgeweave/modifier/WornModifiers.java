package dev.gkissel.forgeweave.modifier;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.combat.Protection;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ToolItem;

/**
 * The armor modifiers of issues #1352 and #1498, and Night Vision (issue #1495): Forgeweave originals with
 * the maintainer's numbers and no upstream source, so no {@code NOTICE.md} row. Registered in
 * {@link ForgeweaveModifiers}' table like every other modifier.
 *
 * <p>Most of them are one vanilla attribute, which {@link ArmorPieceItem#getDefaultAttributeModifiers}
 * grants while the piece is worn and drops when it comes off or breaks. Every such attribute is synced,
 * so the client moves the player by the same numbers the server holds. The rest:
 *
 * <ul>
 *   <li>Soft Landing is {@link Protection} against falls, so it is exactly 12% a level and shares the
 *       80% cap with Feather Falling. {@code fall_damage_multiplier} would not be: vanilla rounds up
 *       after it, which turns 12% off a 7 damage fall into nothing.
 *   <li>Gilded and Guarded Gaze answer NeoForge's {@code makesPiglinsNeutral} and {@code isEnderMask}
 *       item hooks.
 *   <li>Buoyant is {@link #onPlayerTickPost}: there is no attribute or hook for sinking in water alone.
 *   <li>Night Vision is {@link WornNightVision}, which only the wearer's own client runs.
 *   <li>Hushed is {@link #visibility}, which {@code ForgeweaveTraits#onLivingVisibility} asks for.
 *   <li>Double Jump and Slow Glide are {@code movement.DoubleJump} and {@code movement.SlowGlide}, which need
 *       the jump key and the server's word. Water Walking is {@code movement.WaterWalking}.
 * </ul>
 *
 * <p>A bonus that is a quantity grows with every item put in, the way the protections do. One that
 * either works or does not waits for the whole level ({@link #complete}).
 */
public final class WornModifiers {

    /** Which slot a modifier here fits; {@code null} at the call site means any piece. */
    private abstract static class Worn implements Modifier {
        private final EquipmentSlot only;
        private final int unitsPerLevel;

        Worn(EquipmentSlot only, int unitsPerLevel) {
            this.only = only;
            this.unitsPerLevel = unitsPerLevel;
        }

        @Override
        public boolean armorOnly() {
            return true;
        }

        @Override
        public boolean helmetOnly() {
            return only == EquipmentSlot.HEAD;
        }

        @Override
        public boolean chestplateOnly() {
            return only == EquipmentSlot.CHEST;
        }

        @Override
        public boolean leggingsOnly() {
            return only == EquipmentSlot.LEGS;
        }

        @Override
        public boolean bootsOnly() {
            return only == EquipmentSlot.FEET;
        }

        @Override
        public int unitsPerLevel() {
            return unitsPerLevel;
        }
    }

    /** A modifier that is one worn attribute, {@code perLevel} of it a level. */
    private static Modifier attribute(EquipmentSlot only, int unitsPerLevel, Holder<Attribute> attribute,
            double perLevel, AttributeModifier.Operation operation) {
        return new Worn(only, unitsPerLevel) {
            @Override
            public void armorAttributes(int level, ResourceLocation id, EquipmentSlot slot, ItemAttributeModifiers.Builder out) {
                out.add(attribute, new AttributeModifier(id, perLevel * level / unitsPerLevel, operation),
                        EquipmentSlotGroup.bySlot(slot));
            }
        };
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    static final int PLATED_UNITS_PER_LEVEL = 4;
    static final float PLATED_ARMOR = 1.0F;

    /** 4 armadillo scutes: +1 armor, on the plating's own attribute line. */
    public static final Modifier PLATED = new Worn(null, PLATED_UNITS_PER_LEVEL) {
        @Override
        public float armorBonus(int level) {
            return PLATED_ARMOR * level / PLATED_UNITS_PER_LEVEL;
        }
    };

    static final float TOUGHENED_TOUGHNESS_PER_LEVEL = 1.0F;

    /** 1 netherite scrap a level: +1 armor toughness, through the hook netherite's bonus uses. */
    public static final Modifier TOUGHENED = new Worn(null, 1) {
        @Override
        public float armorToughnessBonus(int level) {
            return TOUGHENED_TOUGHNESS_PER_LEVEL * level;
        }
    };

    public static final ResourceLocation VITAL_ID = id("vital");

    /**
     * +2 max health a level, by default. A golden apple buys the first and the hearts of {@link VitalHearts}
     * the other two, each in a recipe of its own. See {@link #onLoggedIn} for how it survives a relog.
     */
    public static final Modifier VITAL = new Worn(null, 1) {
        @Override
        public void armorAttributes(int level, ResourceLocation id, EquipmentSlot slot, ItemAttributeModifiers.Builder out) {
            double health = vitalHealth(level);
            if (health > 0.0D) {
                out.add(Attributes.MAX_HEALTH, new AttributeModifier(id, health, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.bySlot(slot));
            }
        }
    };

    /** The max health {@code level} levels of Vital add to one piece. */
    public static double vitalHealth(int level) {
        return ForgeweaveConfig.read(ForgeweaveConfig.VITAL_HEALTH_PER_LEVEL) * level;
    }

    static final int SWIFT_UNITS_PER_LEVEL = 16;
    static final double SWIFT_SPEED_PER_LEVEL = 0.10D;

    /** 16 sugar a level: +10% of base movement speed, the operation {@code MovementBonus} uses. */
    public static final Modifier SWIFT = attribute(EquipmentSlot.LEGS, SWIFT_UNITS_PER_LEVEL, Attributes.MOVEMENT_SPEED,
            SWIFT_SPEED_PER_LEVEL, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

    /** 1 rabbit's foot a level: jumps 1 block higher and falls 1 block further unhurt. */
    public static final Modifier SPRINGY = new Worn(EquipmentSlot.LEGS, 1) {
        @Override
        public void armorAttributes(int level, ResourceLocation id, EquipmentSlot slot, ItemAttributeModifiers.Builder out) {
            EquipmentSlotGroup group = EquipmentSlotGroup.bySlot(slot);
            out.add(Attributes.JUMP_STRENGTH, new AttributeModifier(id, springyJumpStrength(level),
                    AttributeModifier.Operation.ADD_VALUE), group);
            out.add(Attributes.SAFE_FALL_DISTANCE, new AttributeModifier(id, level,
                    AttributeModifier.Operation.ADD_VALUE), group);
        }
    };

    /** A player's base {@code jump_strength}. */
    private static final double BASE_JUMP_STRENGTH = 0.42D;

    /**
     * The jump strength that lifts an unmodified player {@code blocks} higher than their own jump. Jump
     * strength is a starting speed, so the block it buys gets cheaper with height and no flat amount a
     * level would be right for two of them.
     */
    static double springyJumpStrength(int blocks) {
        double target = jumpHeight(BASE_JUMP_STRENGTH) + blocks;
        double low = BASE_JUMP_STRENGTH;
        double high = BASE_JUMP_STRENGTH + blocks;
        for (int i = 0; i < 40; i++) {
            double middle = (low + high) / 2.0D;
            if (jumpHeight(middle) < target) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return high - BASE_JUMP_STRENGTH;
    }

    /** How high a jump of {@code strength} rises under vanilla's 0.08 gravity and 0.98 drag. */
    static double jumpHeight(double strength) {
        double height = 0.0D;
        for (double speed = strength; speed > 0.0D; speed = (speed - 0.08D) * 0.98D) {
            height += speed;
        }
        return height;
    }

    static final int HIGH_STEP_UNITS_PER_LEVEL = 8;
    /** On the player's 0.6: enough for a full block, also from the slightly sunken top of a path or farmland. */
    static final double HIGH_STEP_HEIGHT = 0.5D;

    /** 8 scaffolding: walks up a full block. Nothing until all 8 are in. */
    public static final Modifier HIGH_STEP = new Worn(EquipmentSlot.FEET, HIGH_STEP_UNITS_PER_LEVEL) {
        @Override
        public void armorAttributes(int level, ResourceLocation id, EquipmentSlot slot, ItemAttributeModifiers.Builder out) {
            if (level >= HIGH_STEP_UNITS_PER_LEVEL) {
                out.add(Attributes.STEP_HEIGHT, new AttributeModifier(id, HIGH_STEP_HEIGHT,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.bySlot(slot));
            }
        }
    };

    static final int SOFT_LANDING_UNITS_PER_LEVEL = 8;
    /** Feather Falling's own 3 points, each worth 1/25 of the damage. */
    static final float SOFT_LANDING_PROTECTION_PER_LEVEL = 3.0F;

    /** 8 feathers a level: 12% off fall damage. */
    public static final Modifier SOFT_LANDING = new Worn(EquipmentSlot.FEET, SOFT_LANDING_UNITS_PER_LEVEL) {
        @Override
        public Optional<CombatSeam> combatSeam(int level) {
            return Optional.of(Protection.against(DamageTypeTags.IS_FALL,
                    SOFT_LANDING_PROTECTION_PER_LEVEL / SOFT_LANDING_UNITS_PER_LEVEL).level(level));
        }
    };

    /** Vanilla Depth Strider's own amount a level. */
    static final double TIDEWALKER_PER_LEVEL = 0.33333334F;

    /** 1 nautilus shell a level. The attribute stops at 1, so Depth Strider on top adds only what is left. */
    public static final Modifier TIDEWALKER = attribute(EquipmentSlot.FEET, 1, Attributes.WATER_MOVEMENT_EFFICIENCY,
            TIDEWALKER_PER_LEVEL, AttributeModifier.Operation.ADD_VALUE);

    /** 1 pufferfish a level: vanilla Respiration's own +1, which is 15 more seconds of air. */
    public static final Modifier DEEP_BREATH = attribute(EquipmentSlot.HEAD, 1, Attributes.OXYGEN_BONUS, 1.0D,
            AttributeModifier.Operation.ADD_VALUE);

    static final int BUOYANT_UNITS_PER_LEVEL = 16;
    public static final ResourceLocation BUOYANT_ID = id("buoyant");
    /** 16 dried kelp: see {@link #onPlayerTickPost}. */
    public static final Modifier BUOYANT = new Worn(EquipmentSlot.CHEST, BUOYANT_UNITS_PER_LEVEL) {};

    public static final ResourceLocation GILDED_ID = id("gilded");
    /** 1 gilded blackstone: {@code ArmorPieceItem#makesPiglinsNeutral}. */
    public static final Modifier GILDED = new Worn(null, 1) {};

    public static final ResourceLocation GUARDED_GAZE_ID = id("guarded_gaze");
    /** 1 carved pumpkin: {@code ArmorPieceItem#isEnderMask}. */
    public static final Modifier GUARDED_GAZE = new Worn(EquipmentSlot.HEAD, 1) {};

    static final int NIGHT_VISION_UNITS_PER_LEVEL = 8;
    public static final ResourceLocation NIGHT_VISION_ID = id("night_vision");
    /** 8 golden carrots: see {@link WornNightVision}. */
    public static final Modifier NIGHT_VISION = new Worn(EquipmentSlot.HEAD, NIGHT_VISION_UNITS_PER_LEVEL) {};

    static final int DEFT_UNITS_PER_LEVEL = 4;
    static final double DEFT_SPEED_PER_LEVEL = 0.10D;

    /**
     * 4 blocks of redstone a level: +10% break speed with anything in hand. The attribute multiplies what
     * the tool, Efficiency and Haste worked out, so 2 levels are worth exactly Haste I.
     */
    public static final Modifier DEFT = attribute(EquipmentSlot.CHEST, DEFT_UNITS_PER_LEVEL, Attributes.BLOCK_BREAK_SPEED,
            DEFT_SPEED_PER_LEVEL, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

    public static final ResourceLocation HUSHED_ID = id("hushed");
    /** 1 echo shard: see {@link #visibility}. */
    public static final Modifier HUSHED = new Worn(EquipmentSlot.CHEST, 1) {};

    /** What Hushed leaves of the distance a mob notices a sneaking wearer from, after vanilla's own 80%. */
    static final double HUSHED_VISIBILITY = 0.5D;

    static final int DOUBLE_JUMP_UNITS_PER_LEVEL = 8;
    public static final ResourceLocation DOUBLE_JUMP_ID = id("double_jump");
    /** 8 wind charges: {@code movement.DoubleJump}. */
    public static final Modifier DOUBLE_JUMP = new Worn(EquipmentSlot.CHEST, DOUBLE_JUMP_UNITS_PER_LEVEL) {};

    static final int SLOW_GLIDE_UNITS_PER_LEVEL = 4;
    public static final ResourceLocation SLOW_GLIDE_ID = id("slow_glide");
    /** 4 phantom membranes: {@code movement.SlowGlide}. */
    public static final Modifier SLOW_GLIDE = new Worn(EquipmentSlot.CHEST, SLOW_GLIDE_UNITS_PER_LEVEL) {};

    static final int WATER_WALKING_UNITS_PER_LEVEL = 8;
    /**
     * A bank one block over the water is 1.112 blocks up from its surface, a hundredth more than High Step
     * reaches. This is that hundredth.
     */
    static final double WATER_WALKING_STEP_HEIGHT = 0.02D;
    public static final ResourceLocation WATER_WALKING_ID = id("water_walking");
    /** 8 lily pads: {@code movement.WaterWalking}. */
    public static final Modifier WATER_WALKING = new Worn(EquipmentSlot.FEET, WATER_WALKING_UNITS_PER_LEVEL) {
        @Override
        public void armorAttributes(int level, ResourceLocation id, EquipmentSlot slot, ItemAttributeModifiers.Builder out) {
            if (level >= WATER_WALKING_UNITS_PER_LEVEL) {
                out.add(Attributes.STEP_HEIGHT, new AttributeModifier(id, WATER_WALKING_STEP_HEIGHT,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.bySlot(slot));
            }
        }
    };

    /** Whether {@code piece} works and carries at least one whole level of {@code id}. */
    public static boolean complete(ItemStack piece, ResourceLocation id) {
        ModifierEntry entry = ForgeweaveModifiers.entry(piece, id);
        Modifier modifier = entry == null ? null : ForgeweaveModifiers.get(id);
        return modifier != null && entry.level() >= modifier.unitsPerLevel() && !ToolItem.isBroken(piece);
    }

    // ---------------------------------------------------------------- buoyant

    /**
     * Gives back the pull {@code LivingEntity#getFluidFallingAdjustedMovement} put on this tick, so a
     * player stops sinking and keeps every other motion. Runs on both sides, because the client moves
     * its own player.
     *
     * <p>Left alone: rising, sneaking, sprint-swimming (vanilla does not pull a sprinter down),
     * flying, gliding, riding, and standing on the bottom, which has to stay ground to jump from. So is
     * water no deeper than {@code getFluidJumpThreshold}, or a player could hover over the surface.
     */
    public static void onPlayerTickPost(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide && player.isLocalPlayer()) {
            WornNightVision.tick(player);
        }
        Vec3 motion = player.getDeltaMovement();
        if (motion.y < 0.0D && player.isInWater() && !player.onGround() && !player.isShiftKeyDown()
                && !player.isSprinting() && !player.getAbilities().flying && !player.isFallFlying()
                && !player.isPassenger() && player.isAlive()
                && player.getFluidHeight(FluidTags.WATER) > player.getFluidJumpThreshold()
                && player.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof ArmorPieceItem
                && complete(player.getItemBySlot(EquipmentSlot.CHEST), BUOYANT_ID)) {
            player.setDeltaMovement(motion.x, Math.min(0.0D, motion.y + player.getGravity() / 16.0D), motion.z);
        }
    }

    // ---------------------------------------------------------------- hushed

    /** What the worn {@code piece} multiplies the distance mobs notice {@code wearer} from by; 1 for no change. */
    public static double visibility(ItemStack piece, LivingEntity wearer) {
        return wearer.isDiscrete() && complete(piece, HUSHED_ID) ? HUSHED_VISIBILITY : 1.0D;
    }

    // ---------------------------------------------------------------- vital

    private static final String HEALTH_KEY = Forgeweave.MODID + ":health";
    private static final List<EquipmentSlot> ARMOR_SLOTS =
            List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    /**
     * Vanilla reads a player's saved health before their armor's attributes are on, which cuts it to 20.
     * Logging out notes the real number and {@link #onLoggedIn} puts it back.
     */
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        Player player = event.getEntity();
        if (player.getHealth() > player.getAttributeBaseValue(Attributes.MAX_HEALTH)) {
            player.getPersistentData().putFloat(HEALTH_KEY, player.getHealth());
        } else {
            player.getPersistentData().remove(HEALTH_KEY);
        }
    }

    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        CompoundTag data = event.getEntity().getPersistentData();
        if (data.contains(HEALTH_KEY, Tag.TAG_FLOAT)) {
            float saved = data.getFloat(HEALTH_KEY);
            data.remove(HEALTH_KEY);
            restoreHealth(event.getEntity(), saved);
        }
    }

    /** The same cut on the way back from the End, where vanilla copies the player into a new one. */
    public static void onClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) {
            restoreHealth(event.getEntity(), event.getOriginal().getHealth());
        }
    }

    /** Puts the worn armor's max health on now rather than on the first tick, then the health it allows. */
    private static void restoreHealth(LivingEntity player, float health) {
        AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth == null || health <= player.getHealth()) {
            return;
        }
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack piece = player.getItemBySlot(slot);
            if (piece.getItem() instanceof ArmorPieceItem) {
                piece.forEachModifier(slot, (attribute, modifier) -> {
                    if (attribute.is(Attributes.MAX_HEALTH)) {
                        maxHealth.addOrUpdateTransientModifier(modifier);
                    }
                });
            }
        }
        player.setHealth(health);
    }

    private WornModifiers() {}
}
