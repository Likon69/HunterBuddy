package com.hunterbuddy.behavior.hunter.map.menus;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class HunterMapCheckBox {
    public static final int SIZE = 10;
    public static final int SPAN = SIZE + 4;
    private static final int[][] TICK = {{2, 5}, {3, 6}, {4, 7}, {5, 6}, {6, 5}, {7, 4}, {8, 3}};

    private HunterMapCheckBox() {}

    public static void draw(GuiGraphicsExtractor context, int x, int y, boolean checked) {
        context.fill(x, y, x + SIZE, y + SIZE, HunterMapTheme.BORDER);
        context.fill(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1, checked ? HunterMapTheme.NAVIGATION : HunterMapTheme.PANEL);
        if (!checked) return;
        for (int[] cell : TICK) context.fill(x + cell[0] - 1, y + cell[1] - 1, x + cell[0] + 1, y + cell[1] + 1, HunterMapTheme.TEXT);
    }
}
