package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.scale.HunterMapFont;
import com.hunterbuddy.behavior.hunter.map.scale.HunterMapTooltip;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapMouse;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonMetrics;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonSurface;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapIcons;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotPause;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotStatus;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class HunterMapPauseButton {
    private static final int TOP = HunterMapButtonMetrics.ACTION_TOP;
    private static final int HEIGHT = HunterMapButtonMetrics.ACTION_HEIGHT;
    private static final int PADDING = HunterMapButtonMetrics.ACTION_PADDING;
    private static final int ICON_GAP = 4;
    private static final int MIN_WIDTH = 69;
    private static final int MAX_LABEL_WIDTH = 96;
    private final Runnable toggle;

    HunterMapPauseButton(Runnable toggle) { this.toggle = toggle; }

    int left(Font text, int screenWidth) { return screenWidth - width(text); }

    boolean visible() { return HunterMapPower.on(); }

    static boolean enabled(boolean available, HunterBotStatus status) { return available; }

    private int width(Font text) { return Math.max(MIN_WIDTH, iconSpan() + Math.min(MAX_LABEL_WIDTH, HunterMapFont.width(text, HunterBotPause.label())) + PADDING * 2); }

    private int iconSpan() { return HunterBotStatus.current() == HunterBotStatus.PAUSED ? 0 : HunterMapIcons.SIZE + ICON_GAP; }

    private boolean hit(Font text, int screenWidth, double x, double y) {
        int left = left(text, screenWidth);
        return x >= left && x < left + width(text) && y >= TOP && y < TOP + HEIGHT;
    }

    void draw(GuiGraphicsExtractor context, Font text, int screenWidth, HunterMapMouse mouse) {
        if (!visible()) return;
        boolean enabled = enabled(HunterBotPause.available(), HunterBotStatus.current());
        boolean hovered = enabled && hit(text, screenWidth, mouse.x(), mouse.y());
        boolean paused = HunterBotStatus.current() == HunterBotStatus.PAUSED;
        HunterMapButtonStyle style = !enabled ? HunterMapButtonStyle.DISABLED : paused ? HunterMapButtonStyle.PRIMARY : HunterMapButtonStyle.WARNING;
        int left = left(text, screenWidth);
        HunterMapButtonSurface.draw(context, new HunterMapButtonSurface.Bounds(left, TOP, left + width(text), TOP + HEIGHT), style,
            hovered ? HunterMapButtonSurface.Interaction.HOVERED : HunterMapButtonSurface.Interaction.IDLE);
        int at = left + (width(text) - iconSpan() - Math.min(MAX_LABEL_WIDTH, HunterMapFont.width(text, HunterBotPause.label()))) / 2;
        if (!paused) {
            HunterMapIcons.PAUSE.draw(context, at + HunterMapIcons.SIZE / 2, TOP + HEIGHT / 2, style.text());
            at += iconSpan();
        }
        HunterMapFont.draw(context, text, HunterMapFont.trim(text, HunterBotPause.label(), MAX_LABEL_WIDTH), at, TOP + (HEIGHT - HunterMapFont.height(text)) / 2 + 1, style.text());
        if (hovered && HunterMapFont.width(text, HunterBotPause.label()) > MAX_LABEL_WIDTH) HunterMapTooltip.show(text, Component.literal(HunterBotPause.label()), mouse.x(), mouse.y());
    }

    boolean click(MouseButtonEvent click, Font text, int screenWidth) {
        if (!visible() || click.button() != InputConstants.MOUSE_BUTTON_LEFT || !hit(text, screenWidth, click.x(), click.y())) return false;
        if (enabled(HunterBotPause.available(), HunterBotStatus.current())) toggle.run();
        return true;
    }
}
