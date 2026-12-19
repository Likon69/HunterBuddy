package com.hunterbuddy.modules.visualrange;

import net.minecraft.network.chat.Component;

public final class DisconnectMemory {
    private static final long FRESH_MILLIS = 2000L;

    private static volatile Component reason;
    private static volatile long storedAt;

    private DisconnectMemory() {
    }

    public static void remember(Component newReason) {
        reason = newReason;
        storedAt = System.currentTimeMillis();
    }

    public static Component takeFresh() {
        Component stored = reason;
        if (stored == null || System.currentTimeMillis() - storedAt >= FRESH_MILLIS) return null;
        reason = null;
        return stored;
    }
}
