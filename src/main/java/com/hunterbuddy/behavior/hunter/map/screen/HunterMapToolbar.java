package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.scale.HunterMapFont;
import com.hunterbuddy.behavior.hunter.map.scale.HunterMapTooltip;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapTool;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapToolPositions;
import com.hunterbuddy.behavior.hunter.map.menus.HunterMapMenu;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonMetrics;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonSurface;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapIcons;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class HunterMapToolbar {
    private static final int GAP = 4;
    private static final int CHEVRON_GAP = 6;
    private static final int TOP = HunterMapButtonMetrics.TOP;
    private final List<HunterMapButton> buttons;
    private final Font text;
    private final Consumer<HunterMapTool> activated;
    private final HunterMapToolPositions positions = new HunterMapToolPositions();
    private int bottom = TOP + HunterMapButton.HEIGHT;

    HunterMapToolbar(List<HunterMapButton> buttons, Font text, Consumer<HunterMapTool> activated) {
        this.buttons = buttons;
        this.text = text;
        this.activated = activated;
    }

    void prepare(int right, int firstLeft, int firstRight) { layout(right, firstLeft, firstRight); }

    private int width(HunterMapButton button) {
        if (button.iconOnly()) return HunterMapButton.HEIGHT;
        return Math.max(button.minWidth(), HunterMapFont.width(text, button.label().get()) + (button.chevron() ? HunterMapIcons.SIZE + CHEVRON_GAP : 0) + HunterMapButton.PADDING * 2);
    }

    private void layout(int right, int firstLeft, int firstRight) {
        var measured = buttons.stream().map(button -> new HunterMapToolPositions.Measure(button.tool(), width(button))).toList();
        positions.toolbar(new HunterMapToolPositions.Request(measured, HunterMapLayout.MARGIN, TOP, right), firstLeft, firstRight);
        bottom = positions.bottom();
    }

    HunterMapMenu.Anchor anchor(HunterMapTool tool, int screenWidth) {
        var bounds = positions.bounds(tool);
        return new HunterMapMenu.Anchor(bounds.left(), bounds.top() + bounds.height() + GAP, screenWidth);
    }

    int bottom() { return bottom; }

    void draw(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        for (int index = 0; index < buttons.size(); index++) {
            HunterMapButton button = buttons.get(index);
            var bounds = positions.bounds(button.tool());
            int left = bounds.left(), right = left + bounds.width(), top = bounds.top(), bottom = top + bounds.height();
            boolean hovered = mouseX >= left && mouseX < right && mouseY >= top && mouseY < bottom;
            boolean on = button.on().getAsBoolean();
            HunterMapButtonStyle style = button.iconOnly() ? on ? HunterMapButtonStyle.TOOL_ACTIVE : HunterMapButtonStyle.TOOL : on ? HunterMapButtonStyle.ACTIVE : HunterMapButtonStyle.MENU;
            HunterMapButtonSurface.draw(context, new HunterMapButtonSurface.Bounds(left, top, right, bottom), style,
                hovered ? HunterMapButtonSurface.Interaction.HOVERED : HunterMapButtonSurface.Interaction.IDLE);
            if (button.iconOnly()) button.icon().draw(context, (left + right) / 2, (top + bottom) / 2, style.text());
            else {
                HunterMapFont.draw(context, text, button.label().get(), left + HunterMapButton.PADDING, top + (HunterMapButton.HEIGHT - HunterMapFont.height(text)) / 2 + 1, style.text());
                if (button.chevron()) button.icon().draw(context, right - HunterMapButton.PADDING - HunterMapIcons.SIZE / 2, (top + bottom) / 2 + 1, style.text());
            }
            if (hovered && button.iconOnly()) HunterMapTooltip.show(text, Component.literal(button.label().get()), mouseX, mouseY);
        }
    }

    boolean click(MouseButtonEvent click) {
        if (click.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        for (int index = 0; index < buttons.size(); index++) {
            if (positions.bounds(buttons.get(index).tool()).contains(click.x(), click.y())) {
                activated.accept(buttons.get(index).tool());
                buttons.get(index).action().run();
                return true;
            }
        }
        return false;
    }
}
