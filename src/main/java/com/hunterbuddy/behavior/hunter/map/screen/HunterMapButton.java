package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.controls.HunterMapTool;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonMetrics;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapIcons;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

record HunterMapButton(HunterMapTool tool, Supplier<String> label, BooleanSupplier on, Runnable action, HunterMapIcons icon) {
    static final int HEIGHT = HunterMapButtonMetrics.HEIGHT;
    static final int PADDING = HunterMapButtonMetrics.PADDING;
    private static final int DIMENSION_WIDTH = 82;
    private static final int DATA_WIDTH = 83;

    HunterMapButton(HunterMapTool tool, Supplier<String> label, BooleanSupplier on, Runnable action) { this(tool, label, on, action, HunterMapIcons.NONE); }

    int minWidth() { return tool == HunterMapTool.DIMENSION ? DIMENSION_WIDTH : tool == HunterMapTool.DATA ? DATA_WIDTH : 0; }

    boolean iconOnly() { return icon.drawn() && !icon.decoration(); }

    boolean chevron() { return icon.decoration(); }
}
