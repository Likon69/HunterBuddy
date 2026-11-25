package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import net.minecraft.client.gui.DrawContext;

final class HunterMapMenuRow {
    private static final int ACCENT_WIDTH = 2;

    private HunterMapMenuRow() {}

    static int draw(DrawContext context, int left, int top, int right, int height, boolean hovered, boolean last) {
        if (hovered) {
            context.fill(left, top, right, top + height, HunterMapTheme.BUTTON_ACTIVE);
            context.fill(left, top, left + ACCENT_WIDTH, top + height, HunterMapTheme.ACCENT);
        }
        if (!last) context.fill(left, top + height - 1, right, top + height, HunterMapTheme.BUTTON_BORDER);
        return hovered ? HunterMapTheme.HIGHLIGHT : HunterMapTheme.TEXT;
    }
}
