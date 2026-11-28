package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.controls.HunterMapFooterBar;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonMetrics;

public final class HunterMapLayout {
    public static final int STATUS_HEIGHT = 28;
    public static final int TOP = HunterMapButtonMetrics.BAR;
    public static final int MARGIN = 8;
    public static final int CONTEXT_STATUS_HEIGHT = 18;
    private HunterMapLayout() {}
    static int bottom(int fontHeight) { return Math.max(HunterMapFooterBar.HEIGHT, MARGIN * 2 + fontHeight); }
}
