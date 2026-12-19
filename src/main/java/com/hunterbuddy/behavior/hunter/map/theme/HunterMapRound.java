package com.hunterbuddy.behavior.hunter.map.theme;

import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class HunterMapRound {
    public static final int RADIUS = 2;

    private HunterMapRound() {}

    public static int[] insets(int radius) {
        int[] rows = new int[radius];
        for (int row = 0; row < radius; row++) rows[row] = radius - row;
        return rows;
    }

    public static void fill(GuiGraphicsExtractor context, int left, int top, int right, int bottom, int color) {
        fill(context, left, top, right, bottom, color, RADIUS);
    }

    public static void fill(GuiGraphicsExtractor context, int left, int top, int right, int bottom, int color, int radius) {
        int fitted = Math.min(radius, Math.min((right - left) / 2, (bottom - top) / 2));
        if (fitted <= 0) {
            context.fill(left, top, right, bottom, color);
            return;
        }
        context.fill(left, top + fitted, right, bottom - fitted, color);
        int[] insets = insets(fitted);
        for (int row = 0; row < fitted; row++) {
            context.fill(left + insets[row], top + row, right - insets[row], top + row + 1, color);
            context.fill(left + insets[row], bottom - row - 1, right - insets[row], bottom - row, color);
        }
    }
}
