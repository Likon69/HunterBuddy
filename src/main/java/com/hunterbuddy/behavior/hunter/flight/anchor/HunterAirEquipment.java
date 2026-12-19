package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.util.GliderSwap;
import net.minecraft.world.item.ItemStack;

public enum HunterAirEquipment {
    ELYTRA("equip-elytra-for-redeployment", "restore-air-drop-elytra", Exchange.SLOT),
    CHESTPLATE("equip-chestplate-for-drop", "cut-air-drop-with-chestplate", Exchange.SLOT);

    private static final class Exchange {
        static final int SLOT = 7;
    }

    private static final int MIN_ELYTRA_DURABILITY = 16;
    final String treeName;
    final String leafName;
    final int slot;

    HunterAirEquipment(String treeName, String leafName, int slot) {
        this.treeName = treeName;
        this.leafName = leafName;
        this.slot = slot;
    }

    public int slot() { return slot; }

    boolean glider() { return this == ELYTRA; }

    public boolean owned(WorldReader world) { return world.countMatching(this::wearable) > 0; }

    boolean wearable(ItemStack stack) {
        return stack.getCount() == 1 && (glider() ? GliderSwap.isGlider(stack) && FlightPlan.remaining(stack) > MIN_ELYTRA_DURABILITY
            : GliderSwap.isChestPiece(stack) && !stack.nextDamageWillBreak());
    }
}
