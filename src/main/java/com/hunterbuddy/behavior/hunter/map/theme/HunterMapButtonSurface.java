package com.hunterbuddy.behavior.hunter.map.theme;

import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class HunterMapButtonSurface {
    public record Bounds(int left, int top, int right, int bottom) {}

    public enum Interaction { IDLE, HOVERED }

    private HunterMapButtonSurface() {}

    public static void draw(GuiGraphicsExtractor context, Bounds bounds, HunterMapButtonStyle style, Interaction interaction) {
        int fill = interaction == Interaction.HOVERED ? style.hover() : style.background();
        HunterMapRound.fill(context, bounds.left(), bounds.top(), bounds.right(), bounds.bottom(), fill);
    }
}
