package com.hunterbuddy.behavior.hunter;

import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;

final class HunterMapToolbar {
    private static final int GAP = 4;
    private static final int TOP = 10;
    private static final int OFF = 0xff15213f;
    private static final int HOVER = 0xff1f3060;
    private static final int ON = 0xff0f3a39;
    private static final int BORDER_OFF = 0xff33466f;
    private static final int BORDER_ON = 0xff2fd3a5;
    private static final int TEXT = 0xffdbe6ff;
    private final List<HunterMapButton> buttons;
    private final TextRenderer text;
    private final int[] lefts;

    HunterMapToolbar(List<HunterMapButton> buttons, TextRenderer text) {
        this.buttons = buttons;
        this.text = text;
        lefts = new int[buttons.size()];
    }

    private int width(HunterMapButton button) { return text.getWidth(button.label().get()) + HunterMapButton.PADDING * 2; }

    private void layout() {
        int x = HunterMapLayout.MARGIN;
        for (int index = 0; index < buttons.size(); index++) {
            lefts[index] = x;
            x += width(buttons.get(index)) + GAP;
        }
    }

    int left(int index) { layout(); return lefts[index]; }

    int bottom() { return TOP + HunterMapButton.HEIGHT; }

    void draw(DrawContext context, int mouseX, int mouseY) {
        layout();
        for (int index = 0; index < buttons.size(); index++) {
            HunterMapButton button = buttons.get(index);
            int left = lefts[index], right = left + width(button), bottom = bottom();
            boolean hovered = mouseX >= left && mouseX < right && mouseY >= TOP && mouseY < bottom;
            boolean on = button.on().getAsBoolean();
            context.fill(left, TOP, right, bottom, on ? BORDER_ON : BORDER_OFF);
            context.fill(left + 1, TOP + 1, right - 1, bottom - 1, on ? ON : hovered ? HOVER : OFF);
            context.drawTextWithShadow(text, button.label().get(), left + HunterMapButton.PADDING, TOP + (HunterMapButton.HEIGHT - text.fontHeight) / 2 + 1, TEXT);
        }
    }

    boolean click(Click click) {
        layout();
        if (click.button() != 0 || click.y() < TOP || click.y() >= bottom()) return false;
        for (int index = 0; index < buttons.size(); index++) {
            if (click.x() >= lefts[index] && click.x() < lefts[index] + width(buttons.get(index))) {
                buttons.get(index).action().run();
                return true;
            }
        }
        return false;
    }
}
