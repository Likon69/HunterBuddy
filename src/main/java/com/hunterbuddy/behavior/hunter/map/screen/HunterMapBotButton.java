package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.scale.HunterMapFont;
import com.hunterbuddy.behavior.hunter.map.scale.HunterMapTooltip;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapMouse;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonMetrics;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonSurface;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

final class HunterMapBotButton {
    static final int TOP = HunterMapButtonMetrics.ACTION_TOP;
    static final int HEIGHT = HunterMapButtonMetrics.ACTION_HEIGHT;
    private static final int MIN_WIDTH = 119;
    private static final int PADDING = HunterMapButtonMetrics.ACTION_PADDING;

    private final Supplier<String> label;
    private final BooleanSupplier visible;
    private final Runnable action;

    HunterMapBotButton(Supplier<String> label, BooleanSupplier visible, Runnable action) {
        this.label = label;
        this.visible = visible;
        this.action = action;
    }

    boolean visible() { return visible.getAsBoolean(); }

    int width(TextRenderer text) { return Math.max(MIN_WIDTH, HunterMapFont.width(text, label.get()) + PADDING * 2); }

    boolean hit(int left, TextRenderer text, double x, double y) { return x >= left && x < left + width(text) && y >= TOP && y < TOP + HEIGHT; }

    void draw(DrawContext context, TextRenderer text, int left, HunterMapMouse mouse) {
        boolean hovered = hit(left, text, mouse.x(), mouse.y());
        HunterMapButtonSurface.draw(context, new HunterMapButtonSurface.Bounds(left, TOP, left + width(text), TOP + HEIGHT), HunterMapButtonStyle.SECONDARY,
            hovered ? HunterMapButtonSurface.Interaction.HOVERED : HunterMapButtonSurface.Interaction.IDLE);
        HunterMapFont.draw(context, text, label.get(), left + (width(text) - HunterMapFont.width(text, label.get())) / 2, TOP + (HEIGHT - HunterMapFont.height(text)) / 2 + 1, HunterMapButtonStyle.SECONDARY.text());
        if (hovered) HunterMapTooltip.show(text, Text.literal("Land and stop the bot"), mouse.x(), mouse.y());
    }

    void run() { action.run(); }
}
