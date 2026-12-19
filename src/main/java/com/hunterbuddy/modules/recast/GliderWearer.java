package com.hunterbuddy.modules.recast;

import com.hunterbuddy.modules.mixin.accessors.PlayerInventoryAccessor;
import com.hunterbuddy.util.GliderSwap;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;

public final class GliderWearer {
    private boolean retryPending;

    public void clearPending() {
        retryPending = false;
    }

    public void wearForRecovery(LocalPlayer player) {
        wear(player);
        retryPending = !wearsGlider(player) && GliderSwap.hasGlider(player);
    }

    public void retryPendingWear(LocalPlayer player) {
        if (!retryPending) return;
        if (wearsGlider(player) || !GliderSwap.hasGlider(player)) {
            retryPending = false;
            return;
        }
        wear(player);
    }

    private static boolean wearsGlider(LocalPlayer player) {
        return GliderSwap.isGlider(player.getItemBySlot(EquipmentSlot.CHEST));
    }

    private static void wear(LocalPlayer player) {
        PlayerInventoryAccessor inventory = (PlayerInventoryAccessor) player.getInventory();
        int selectedSlot = inventory.getSelectedSlot();
        GliderSwap.wearGlider(player);
        inventory.setSelectedSlot(selectedSlot);
    }
}
