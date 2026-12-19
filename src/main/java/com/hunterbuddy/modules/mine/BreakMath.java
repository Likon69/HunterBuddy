package com.hunterbuddy.modules.mine;

import com.hunterbuddy.modules.mixin.accessors.PlayerInventoryAccessor;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

public final class BreakMath {
    private BreakMath() {
    }

    public static int bestToolSlot(LocalPlayer p, BlockState s) {
        int slot = bestToolSlotOrNone(p, s);
        if (slot == -1) {
            return selected(p);
        }

        return slot;
    }

    public static int bestToolSlotOrNone(LocalPlayer p, BlockState s) {
        int best = -1;
        float bestSpeed = 0.0F;

        for (int i = 0; i < 9; i++) {
            float v = p.getInventory().getItem(i).getDestroySpeed(s);
            if (v > bestSpeed) {
                bestSpeed = v;
                best = i;
            }
        }

        return best;
    }

    public static int fasterThanHeld(LocalPlayer p, BlockState s) {
        float bestSpeed = p.getInventory().getItem(selected(p)).getDestroySpeed(s);
        int best = -1;

        for (int i = 0; i < 9; i++) {
            float v = p.getInventory().getItem(i).getDestroySpeed(s);
            if (v > bestSpeed) {
                bestSpeed = v;
                best = i;
            }
        }

        return best;
    }

    public static boolean harvestable(LocalPlayer p, BlockState s) {
        if (s.requiresCorrectToolForDrops()) {
            return p.getInventory().getItem(bestToolSlot(p, s)).isCorrectToolForDrops(s);
        }

        return true;
    }

    public static float toolSpeed(LocalPlayer p, BlockState s) {
        ItemStack stack = p.getInventory().getItem(bestToolSlot(p, s));
        float f = stack.getDestroySpeed(s);

        if (f > 1.0F) {
            int level = enchantLevel(stack, Enchantments.EFFICIENCY);
            if (level > 0 && !stack.isEmpty()) {
                f += level * level + 1;
            }
        }

        return applyEffects(p, f);
    }

    public static float effectiveSpeed(LocalPlayer p, BlockState s) {
        int best = bestToolSlot(p, s);
        ItemStack stack = p.getInventory().getItem(best);
        float f = stack.getDestroySpeed(s);

        if (f > 1.0F && best == selected(p)) {
            f += (float) p.getAttributeValue(Attributes.MINING_EFFICIENCY);
        }

        return applyEffects(p, f);
    }

    public static float delta(LocalPlayer p, BlockState s, BlockGetter world, BlockPos pos) {
        return rawDelta(toolSpeed(p, s), p, s, world, pos);
    }

    public static float effectiveDelta(LocalPlayer p, BlockState s, BlockGetter world, BlockPos pos) {
        return rawDelta(effectiveSpeed(p, s), p, s, world, pos);
    }

    private static float rawDelta(float speed, LocalPlayer p, BlockState s, BlockGetter world, BlockPos pos) {
        float h = s.getDestroySpeed(world, pos);
        if (h == -1.0F) {
            return 0.0F;
        }

        int divisor = harvestable(p, s) ? 30 : 100;
        return speed / h / divisor;
    }

    private static float applyEffects(LocalPlayer p, float f) {
        if (MobEffectUtil.hasDigSpeed(p)) {
            f *= 1.0F + (MobEffectUtil.getDigSpeedAmplification(p) + 1) * 0.2F;
        }

        MobEffectInstance fatigue = p.getEffect(MobEffects.MINING_FATIGUE);
        if (fatigue != null) {
            f *= switch (fatigue.getAmplifier()) {
                case 0 -> 0.3F;
                case 1 -> 0.09F;
                case 2 -> 0.0027F;
                default -> 8.1E-4F;
            };
        }

        if (p.isEyeInFluid(FluidTags.WATER) && enchantLevel(p.getItemBySlot(EquipmentSlot.HEAD), Enchantments.AQUA_AFFINITY) <= 0) {
            f /= 5.0F;
        }

        if (!p.onGround()) {
            f /= 5.0F;
        }

        return f;
    }

    private static int selected(LocalPlayer p) {
        return ((PlayerInventoryAccessor) p.getInventory()).getSelectedSlot();
    }

    private static int enchantLevel(ItemStack stack, ResourceKey<Enchantment> key) {
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : stack.getEnchantments().entrySet()) {
            if (entry.getKey().is(key)) {
                return entry.getIntValue();
            }
        }

        return 0;
    }
}
