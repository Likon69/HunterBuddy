package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.controls.HunterMapMouse;
import com.hunterbuddy.behavior.hunter.map.scale.HunterMapFont;
import com.hunterbuddy.behavior.hunter.map.scale.HunterMapTooltip;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonMetrics;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonSurface;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapIcons;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class HunterMapEdgeButton {
    static final int GAP = HunterMapButtonMetrics.ACTION_GAP;
    private static final int TOP = HunterMapButtonMetrics.ACTION_TOP;
    private static final int HEIGHT = HunterMapButtonMetrics.ACTION_HEIGHT;
    private static final int PADDING = HunterMapButtonMetrics.ACTION_PADDING;
    private static final int ICON_GAP = 4;

    private final Supplier<String> label;
    private final Supplier<HunterMapButtonStyle> style;
    private final Supplier<HunterMapIcons> icon;
    private final Runnable action;
    private final String tooltip;
    private int minWidth;

    HunterMapEdgeButton(Supplier<String> label, Supplier<HunterMapButtonStyle> style, Runnable action, String tooltip) {
        this(label, style, () -> HunterMapIcons.NONE, action, tooltip);
    }

    HunterMapEdgeButton(Supplier<String> label, Supplier<HunterMapButtonStyle> style, Supplier<HunterMapIcons> icon, Runnable action, String tooltip) {
        this.label = label;
        this.style = style;
        this.icon = icon;
        this.action = action;
        this.tooltip = tooltip;
    }

    HunterMapEdgeButton minWidth(int width) {
        minWidth = width;
        return this;
    }

    private int iconSpan() { return icon.get().drawn() ? HunterMapIcons.SIZE + ICON_GAP : 0; }

    int width(Font text) { return Math.max(minWidth, iconSpan() + HunterMapFont.width(text, label.get()) + PADDING * 2); }

    int left(Font text, int rightEdge) { return rightEdge - width(text); }

    static boolean covers(int left, int width, double x, double y) { return x >= left && x < left + width && y >= TOP && y < TOP + HEIGHT; }

    void draw(GuiGraphicsExtractor context, Font text, int rightEdge, HunterMapMouse mouse) {
        int left = left(text, rightEdge), width = width(text);
        boolean hovered = covers(left, width, mouse.x(), mouse.y());
        HunterMapButtonStyle colors = style.get();
        HunterMapButtonSurface.draw(context, new HunterMapButtonSurface.Bounds(left, TOP, left + width, TOP + HEIGHT), colors,
            hovered ? HunterMapButtonSurface.Interaction.HOVERED : HunterMapButtonSurface.Interaction.IDLE);
        int at = left + (width - iconSpan() - HunterMapFont.width(text, label.get())) / 2;
        if (icon.get().drawn()) {
            icon.get().draw(context, at + HunterMapIcons.SIZE / 2, TOP + HEIGHT / 2, colors.text());
            at += iconSpan();
        }
        HunterMapFont.draw(context, text, label.get(), at, TOP + (HEIGHT - HunterMapFont.height(text)) / 2 + 1, colors.text());
        if (hovered && !tooltip.isEmpty()) HunterMapTooltip.show(text, Component.literal(tooltip), mouse.x(), mouse.y());
    }

    boolean click(MouseButtonEvent click, Font text, int rightEdge) {
        if (click.button() != InputConstants.MOUSE_BUTTON_LEFT || !covers(left(text, rightEdge), width(text), click.x(), click.y())) return false;
        action.run();
        return true;
    }
}
