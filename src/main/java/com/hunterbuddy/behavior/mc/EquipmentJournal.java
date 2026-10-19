package com.hunterbuddy.behavior.mc;

import com.hunterbuddy.behavior.core.TickContext;

public interface EquipmentJournal {
    void milestone(TickContext ctx, String label);
    void milestone(TickContext ctx, String owner, String label);
    String equipment(TickContext ctx, String name);
    void equipment(TickContext ctx, String name, String state);
}
