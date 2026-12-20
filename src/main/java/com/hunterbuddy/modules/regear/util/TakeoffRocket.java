package com.hunterbuddy.modules.regear.util;

import com.hunterbuddy.util.HandSwing;
import com.hunterbuddy.modules.mixin.accessors.PlayerInventoryAccessor;
import com.hunterbuddy.util.Rockets;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;

final class TakeoffRocket {
    private static final int LAST_HOTBAR_SLOT = 8;

    private TakeoffRocket() {
    }

    static boolean use(Minecraft mc, int hotbarSlot) {
        if (mc.gameMode == null) return false;
        if (hotbarSlot >= 0 && hotbarSlot <= LAST_HOTBAR_SLOT) {
            ((PlayerInventoryAccessor) mc.player.getInventory()).setSelectedSlot(hotbarSlot);
        }
        FindItemResult rocket = InvUtils.findInHotbar(Rockets::isPlain);
        if (!rocket.found()) return false;
        fire(mc, rocket);
        return true;
    }

    private static void fire(Minecraft mc, FindItemResult rocket) {
        if (rocket.isOffhand()) {
            interact(mc, InteractionHand.OFF_HAND);
        } else if (rocket.isMainHand()) {
            interact(mc, InteractionHand.MAIN_HAND);
        } else {
            InvUtils.swap(rocket.slot(), true);
            interact(mc, InteractionHand.MAIN_HAND);
            InvUtils.swapBack();
        }
    }

    private static void interact(Minecraft mc, InteractionHand hand) {
        mc.gameMode.useItem(mc.player, hand);
        HandSwing.interact(mc.player, hand);
    }
}
