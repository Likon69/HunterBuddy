package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

final class HunterMapBotButton {
    static final int TOP = 7;
    static final int HEIGHT = 24;
    private static final int PADDING = 18;

    private final Supplier<String> label;
    private final BooleanSupplier visible;
    private final Runnable action;

    HunterMapBotButton(Supplier<String> label, BooleanSupplier visible, Runnable action) {
        this.label = label;
        this.visible = visible;
        this.action = action;
    }

    boolean visible() { return visible.getAsBoolean(); }

    int width(TextRenderer text) { return text.getWidth(label.get()) + PADDING * 2; }

    boolean hit(int left, TextRenderer text, double x, double y) { return x >= left && x < left + width(text) && y >= TOP && y < TOP + HEIGHT; }

    void draw(DrawContext context, TextRenderer text, int left, int mouseX, int mouseY) {
        boolean hovered = hit(left, text, mouseX, mouseY);
        context.fill(left, TOP, left + width(text), TOP + HEIGHT, HunterMapTheme.BUTTON_BORDER);
        context.fill(left + 1, TOP + 1, left + width(text) - 1, TOP + HEIGHT - 1, hovered ? HunterMapTheme.HOVER : HunterMapTheme.BUTTON);
        context.drawText(text, label.get(), left + PADDING, TOP + (HEIGHT - text.fontHeight) / 2 + 1, HunterMapTheme.TEXT, false);
    }

    void run() { action.run(); }
}
