package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;

final class HunterMapLayersMenu {
    private static final int ROW = 16;
    private static final int PADDING = 6;
    private static final int BOX = 9;
    private static final int PANEL = HunterMapTheme.PANEL;
    private static final int BORDER = HunterMapTheme.BORDER;
    private static final int TEXT = HunterMapTheme.TEXT;
    private static final int CHECK = HunterMapTheme.ACCENT;
    private static final int TICK = HunterMapTheme.TICK;
    private static final int HOVER = HunterMapTheme.HOVER;
    private final HunterMapLayers layers;
    private boolean open;
    private int x;
    private int y;
    private int width;

    HunterMapLayersMenu(HunterMapLayers layers) { this.layers = layers; }

    boolean isOpen() { return open; }

    void close() { open = false; }

    void toggle(int left, int top, TextRenderer text) {
        open = !open;
        x = left;
        y = top;
        int widest = 0;
        for (HunterMapLayers.Layer layer : HunterMapLayers.Layer.values()) widest = Math.max(widest, text.getWidth(layer.label));
        width = widest + BOX + PADDING * 3;
    }

    private int height() { return HunterMapLayers.Layer.values().length * ROW + PADDING * 2; }

    void draw(DrawContext context, int mouseX, int mouseY, TextRenderer text) {
        if (!open) return;
        context.fill(x, y, x + width, y + height(), BORDER);
        context.fill(x + 1, y + 1, x + width - 1, y + height() - 1, PANEL);
        int row = 0;
        for (HunterMapLayers.Layer layer : HunterMapLayers.Layer.values()) {
            int top = y + PADDING + row++ * ROW;
            if (mouseX >= x + 1 && mouseX < x + width - 1 && mouseY >= top && mouseY < top + ROW) context.fill(x + 1, top, x + width - 1, top + ROW, HOVER);
            int boxLeft = x + PADDING, boxTop = top + (ROW - BOX) / 2;
            boolean shown = layers.shown(layer);
            context.fill(boxLeft, boxTop, boxLeft + BOX, boxTop + BOX, shown ? CHECK : BORDER);
            context.fill(boxLeft + 1, boxTop + 1, boxLeft + BOX - 1, boxTop + BOX - 1, shown ? CHECK : PANEL);
            if (shown) {
                context.fill(boxLeft + 2, boxTop + 4, boxLeft + 4, boxTop + 6, TICK);
                context.fill(boxLeft + 4, boxTop + 5, boxLeft + 5, boxTop + 7, TICK);
                context.fill(boxLeft + 5, boxTop + 3, boxLeft + 7, boxTop + 5, TICK);
            }
            context.drawTextWithShadow(text, layer.label, boxLeft + BOX + PADDING, top + (ROW - text.fontHeight) / 2 + 1, TEXT);
        }
    }

    boolean click(Click click) {
        if (!open) return false;
        boolean inside = click.x() >= x && click.x() < x + width && click.y() >= y && click.y() < y + height();
        if (!inside) { open = false; return false; }
        int row = (int) (click.y() - y - PADDING) / ROW;
        if (click.y() >= y + PADDING && row < HunterMapLayers.Layer.values().length) layers.toggle(HunterMapLayers.Layer.values()[row]);
        return true;
    }
}
