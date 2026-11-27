package com.hunterbuddy.behavior.hunter.map.screen;

import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;

final class HunterMapBotControls {
    private static final int GAP = 4;

    private final List<HunterMapBotButton> buttons;

    HunterMapBotControls(List<HunterMapBotButton> buttons) { this.buttons = List.copyOf(buttons); }

    int left(TextRenderer text, int rightEdge) {
        int left = rightEdge;
        for (HunterMapBotButton button : buttons) if (button.visible()) left -= button.width(text) + GAP;
        return left;
    }

    void draw(DrawContext context, TextRenderer text, int rightEdge, int mouseX, int mouseY) {
        int at = left(text, rightEdge);
        for (HunterMapBotButton button : buttons) {
            if (!button.visible()) continue;
            button.draw(context, text, at, mouseX, mouseY);
            at += button.width(text) + GAP;
        }
    }

    boolean click(Click click, TextRenderer text, int rightEdge) {
        if (click.button() != 0) return false;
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
