package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotPause;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;

final class HunterMapPauseButton {
    private static final int TOP = 7;
    private static final int HEIGHT = 24;
    private static final int PADDING = 18;
    private static final int PAUSE = HunterMapTheme.PAUSE;
    private static final int PAUSE_HOVER = HunterMapTheme.PAUSE_HOVER;
    private static final int RESUME = HunterMapTheme.ACCENT;
    private static final int RESUME_HOVER = HunterMapTheme.RESUME_HOVER;
    private static final int DISABLED = HunterMapTheme.BUTTON_BORDER;
    private static final int DARK_TEXT = HunterMapTheme.BUTTON_LABEL_DARK;
    private static final int DISABLED_TEXT = HunterMapTheme.DISABLED_TEXT;

    int left(TextRenderer text, int screenWidth) { return screenWidth - HunterMapLayout.MARGIN - width(text); }

    private int width(TextRenderer text) { return text.getWidth(HunterBotPause.label()) + PADDING * 2; }

    private boolean hit(TextRenderer text, int screenWidth, double x, double y) {
        int left = left(text, screenWidth);
        return x >= left && x < left + width(text) && y >= TOP && y < TOP + HEIGHT;
    }

    void draw(DrawContext context, TextRenderer text, int screenWidth, int mouseX, int mouseY) {
        boolean enabled = HunterBotPause.available();
        boolean hovered = enabled && hit(text, screenWidth, mouseX, mouseY);
        boolean paused = HunterBotPause.paused();
        int fill = !enabled ? DISABLED : paused ? hovered ? RESUME_HOVER : RESUME : hovered ? PAUSE_HOVER : PAUSE;
        int left = left(text, screenWidth);
        context.fill(left, TOP, left + width(text), TOP + HEIGHT, fill);
        context.drawText(text, HunterBotPause.label(), left + PADDING, TOP + (HEIGHT - text.fontHeight) / 2 + 1, enabled ? DARK_TEXT : DISABLED_TEXT, false);
    }

    boolean click(Click click, TextRenderer text, int screenWidth) {
        if (click.button() != 0 || !hit(text, screenWidth, click.x(), click.y())) return false;
        if (HunterBotPause.available()) HunterBotPause.toggle();
        return true;
    }
}
