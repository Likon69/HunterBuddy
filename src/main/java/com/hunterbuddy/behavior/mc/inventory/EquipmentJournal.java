package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.core.runtime.TickContext;

public interface EquipmentJournal {
    void milestone(TickContext ctx, String label);
    void milestone(TickContext ctx, String owner, String label);
    String equipment(TickContext ctx, String name);
    void equipment(TickContext ctx, String name, String state);
}
