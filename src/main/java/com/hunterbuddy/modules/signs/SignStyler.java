package com.hunterbuddy.modules.signs;

import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.entity.SignTextSlot;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class SignStyler {
    private static final int MIN_STEP_TICKS = 5;
    private static final int MAX_STEPS = 3;

    private BlockPos pos;
    private boolean front;
    private SignStyle target;
    private int stepTicks;
    private int ticksLeft;
    private int stepsLeft;

    public void queue(SignRecord original, boolean front, int delayTicks) {
        SignStyle style = original.style(front);
        if (style == null) return;
        pos = original.key().pos();
        this.front = front;
        target = style;
        stepTicks = Math.max(delayTicks, MIN_STEP_TICKS);
        ticksLeft = delayTicks + stepTicks;
        stepsLeft = MAX_STEPS;
    }

    public boolean tick(Minecraft mc) {
        if (target == null || ticksLeft-- > 0) return false;
        if (!(mc.level.getBlockEntity(pos) instanceof SignBlockEntity sign) || (sign.getBlockState().getBlock() instanceof SignBlock && sign.getSlotPlayerIsFacing(mc.player) == SignTextSlot.FRONT) != front) {
            clear();
            return false;
        }
        Item item = missingItem(sign.getText(front ? SignTextSlot.FRONT : SignTextSlot.BACK));
        FindItemResult found = item == null ? null : InvUtils.find(item);
        if (found == null || !found.found() || !(found.isHotbar() || found.isOffhand()) || stepsLeft-- <= 0) {
            clear();
            return false;
        }
        apply(mc, found);
        ticksLeft = stepTicks;
        return true;
    }

    public void clear() {
        target = null;
    }

    private Item missingItem(SignText current) {
        DyeColor wanted = target.dye();
        if (wanted != null && current.getColor() != wanted) return Items.DYE.pick(wanted);
        if (target.glowing() != current.hasGlowingText()) return target.glowing() ? Items.GLOW_INK_SAC : Items.INK_SAC;
        return null;
    }

    private void apply(Minecraft mc, FindItemResult found) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        InteractionHand hand = found.getHand();
        if (hand != null) {
            mc.gameMode.useItemOn(mc.player, hand, hit);
            return;
        }
        InvUtils.swap(found.slot(), true);
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
        InvUtils.swapBack();
    }
}
