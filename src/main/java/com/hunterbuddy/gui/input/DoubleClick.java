package com.hunterbuddy.gui.input;

import net.minecraft.util.Util;

public final class DoubleClick {
    private static final long WINDOW_MILLIS = 250L;
    private int button = -1;
    private long at;

    public boolean press(int pressed) {
        long now = Util.getMeasuringTimeMs();
        boolean doubled = pressed == button && now - at < WINDOW_MILLIS;
        button = pressed;
        at = now;
        return doubled;
    }
}
