package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;

final class HunterMapToolbar {
    private static final int GAP = 4;
    private static final int TOP = 10;
    private static final int OFF = HunterMapTheme.BUTTON;
    private static final int HOVER = HunterMapTheme.HOVER;
    private static final int ON = HunterMapTheme.BUTTON_ACTIVE;
    private static final int BORDER_OFF = HunterMapTheme.BUTTON_BORDER;
    private static final int BORDER_ON = HunterMapTheme.ACCENT;
    private static final int TEXT = HunterMapTheme.TEXT;
    private final List<HunterMapButton> buttons;
    private final TextRenderer text;
    private final int[] lefts;
    private final int[] tops;
    private int limit = Integer.MAX_VALUE;
    private int bottom = TOP + HunterMapButton.HEIGHT;

    HunterMapToolbar(List<HunterMapButton> buttons, TextRenderer text) {
        this.buttons = buttons;
        this.text = text;
        lefts = new int[buttons.size()];
        tops = new int[buttons.size()];
    }

    void reserveRight(int right) { limit = right; }

    private int width(HunterMapButton button) { return text.getWidth(button.label().get()) + HunterMapButton.PADDING * 2; }

    private void layout() {
        int x = HunterMapLayout.MARGIN;
        int y = TOP;
        for (int index = 0; index < buttons.size(); index++) {
            int width = width(buttons.get(index));
            if (x > HunterMapLayout.MARGIN && x + width > limit) {
                x = HunterMapLayout.MARGIN;
                y += HunterMapButton.HEIGHT + GAP;
            }
            lefts[index] = x;
            tops[index] = y;
            x += width + GAP;
        }
        bottom = y + HunterMapButton.HEIGHT;
    }

    int left(int index) { layout(); return lefts[index]; }

    int bottom() { layout(); return bottom; }

    void draw(DrawContext context, int mouseX, int mouseY) {
        layout();
        for (int index = 0; index < buttons.size(); index++) {
            HunterMapButton button = buttons.get(index);
            int left = lefts[index], right = left + width(button), top = tops[index], bottom = top + HunterMapButton.HEIGHT;
            boolean hovered = mouseX >= left && mouseX < right && mouseY >= top && mouseY < bottom;
            boolean on = button.on().getAsBoolean();
            context.fill(left, top, right, bottom, on ? BORDER_ON : BORDER_OFF);
            context.fill(left + 1, top + 1, right - 1, bottom - 1, on ? ON : hovered ? HOVER : OFF);
            context.drawTextWithShadow(text, button.label().get(), left + HunterMapButton.PADDING, top + (HunterMapButton.HEIGHT - text.fontHeight) / 2 + 1, TEXT);
        }
    }

    boolean click(Click click) {
        layout();
        if (click.button() != 0) return false;
        for (int index = 0; index < buttons.size(); index++) {
            if (click.x() >= lefts[index] && click.x() < lefts[index] + width(buttons.get(index)) && click.y() >= tops[index] && click.y() < tops[index] + HunterMapButton.HEIGHT) {
                buttons.get(index).action().run();
                return true;
            }
        }
        return false;
    }
}
