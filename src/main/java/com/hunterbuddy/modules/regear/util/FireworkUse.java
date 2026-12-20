package com.hunterbuddy.modules.regear.util;

import com.hunterbuddy.util.HandSwing;
import com.hunterbuddy.modules.mixin.accessors.PlayerInventoryAccessor;
import com.hunterbuddy.util.QuietClicks;
import com.hunterbuddy.util.Rockets;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;

final class FireworkUse {
    private static final int FAILED = -1;
    private static final int NO_SWAP = 200;
    private static final int NO_ELYTRA = -1;
    private static final int CHEST_ARMOR_SLOT = 38;
    private static final int FIRST_STORAGE_SLOT = 9;

    private FireworkUse() {
    }

    static int use(Minecraft mc, boolean elytraRequired) {
        if (mc.player == null || mc.gameMode == null) return FAILED;
        int elytraSlot = NO_ELYTRA;
        if (elytraRequired && !mc.player.getInventory().getItem(CHEST_ARMOR_SLOT).is(Items.ELYTRA)) {
            elytraSlot = equipElytra(mc);
            if (elytraSlot == NO_ELYTRA) return FAILED;
        }
        if (!useRocket(mc)) return FAILED;
        return elytraSlot == NO_ELYTRA ? NO_SWAP : elytraSlot;
    }

    private static int equipElytra(Minecraft mc) {
        FindItemResult elytra = InvUtils.findInHotbar(Items.ELYTRA);
        if (!elytra.found()) return NO_ELYTRA;
        InvUtils.swap(elytra.slot(), true);
        mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        InvUtils.swapBack();
        mc.player.connection.send(new ServerboundPlayerCommandPacket(mc.player, ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
        return elytra.slot();
    }

    private static boolean useRocket(Minecraft mc) {
        FindItemResult rocket = InvUtils.findInHotbar(Rockets::isPlain);
        if (rocket.found()) {
            useHotbarRocket(mc, rocket);
            return true;
        }
        return useStoredRocket(mc);
    }

    private static void useHotbarRocket(Minecraft mc, FindItemResult rocket) {
        if (rocket.isOffhand()) {
            interact(mc, InteractionHand.OFF_HAND);
            return;
        }
        InvUtils.swap(rocket.slot(), true);
        interact(mc, InteractionHand.MAIN_HAND);
        InvUtils.swapBack();
    }

    private static boolean useStoredRocket(Minecraft mc) {
        PlayerInventoryAccessor accessor = (PlayerInventoryAccessor) mc.player.getInventory();
        for (int slot = FIRST_STORAGE_SLOT; slot < accessor.getMain().size(); slot++) {
            if (!Rockets.isPlain(accessor.getMain().get(slot))) continue;
            if (!QuietClicks.readyOrSettle()) return false;
            fireThroughSelectedSlot(mc, slot, accessor.getSelectedSlot());
            return true;
        }
        return false;
    }

    private static void fireThroughSelectedSlot(Minecraft mc, int from, int selected) {
        InvUtils.move().from(from).to(selected);
        interact(mc, InteractionHand.MAIN_HAND);
        InvUtils.move().from(selected).to(from);
    }

    private static void interact(Minecraft mc, InteractionHand hand) {
        mc.gameMode.useItem(mc.player, hand);
        HandSwing.interact(mc.player, hand);
    }
}
