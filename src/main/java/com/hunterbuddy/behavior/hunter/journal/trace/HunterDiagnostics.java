package com.hunterbuddy.behavior.hunter.journal.trace;

import java.util.function.BooleanSupplier;

public final class HunterDiagnostics {
    private static volatile BooleanSupplier source = () -> false;
    private static volatile Boolean override;

    private HunterDiagnostics() {}

    public static boolean on() {
        Boolean forced = override;
        return forced != null ? forced : source.getAsBoolean();
    }

    public static void source(BooleanSupplier next) { source = next; }

    public static void override(Boolean forced) { override = forced; }
}
