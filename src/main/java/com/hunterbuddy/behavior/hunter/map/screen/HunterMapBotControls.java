package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.controls.HunterMapMouse;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;

final class HunterMapBotControls {
    private static final int GAP = com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonMetrics.ACTION_GAP;

    private final List<HunterMapBotButton> buttons;

    HunterMapBotControls(List<HunterMapBotButton> buttons) { this.buttons = List.copyOf(buttons); }

    int left(Font text, int rightEdge) {
        int left = rightEdge;
        for (HunterMapBotButton button : buttons) if (button.visible()) left -= button.width(text) + GAP;
        return left;
    }

    void draw(GuiGraphicsExtractor context, Font text, int rightEdge, HunterMapMouse mouse) {
        int at = left(text, rightEdge);
        for (HunterMapBotButton button : buttons) {
            if (!button.visible()) continue;
            button.draw(context, text, at, mouse);
            at += button.width(text) + GAP;
        }
    }

    boolean click(MouseButtonEvent click, Font text, int rightEdge) {
        if (click.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        int at = left(text, rightEdge);
        for (HunterMapBotButton button : buttons) {
            if (!button.visible()) continue;
            if (button.hit(at, text, click.x(), click.y())) {
                button.run();
                return true;
            }
            at += button.width(text) + GAP;
        }
        return false;
    }
}
