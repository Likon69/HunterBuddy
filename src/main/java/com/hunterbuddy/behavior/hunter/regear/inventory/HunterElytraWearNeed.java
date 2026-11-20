package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.mc.inventory.WearShortfall;

final class HunterElytraWearNeed {
    private HunterElytraWearNeed() {}

    static HunterSupplyNeed of(WearShortfall shortfall, int freshUsable, int usableDurability, int minimum, int target) {
        int required = (shortfall.needed() + freshUsable - 1) / freshUsable;
        return new HunterSupplyNeed(HunterSupplyKind.ELYTRAS, usableDurability / freshUsable, Math.max(minimum, required), Math.max(target, required));
    }
}
