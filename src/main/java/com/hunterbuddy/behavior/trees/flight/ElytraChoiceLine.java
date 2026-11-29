package com.hunterbuddy.behavior.trees.flight;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.mc.flight.GliderChoice;

final class ElytraChoiceLine {
    private ElytraChoiceLine() {}

    static String text(GliderChoice choice, int slot) {
        return "HunterBot ELYTRA_CHOICE hotbar=" + (choice.hotbarRemaining() > 0 ? String.valueOf(choice.hotbarRemaining()) : "none")
            + " chosen=" + choice.chosenRemaining() + " reason=" + choice.reason() + " from=" + choice.slot() + " slot=" + slot;
    }

    static void write(GliderChoice choice, int slot) {
        HunterBuddyAddon.LOG.info(text(choice, slot));
    }
}
