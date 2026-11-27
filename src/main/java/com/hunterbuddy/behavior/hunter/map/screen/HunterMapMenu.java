package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.KeyInput;

final class HunterMapMenu {
    record Anchor(int x, int y, int screenWidth, int screenHeight) {}

    private static final int ESCAPE_KEY = 256;
    private static final int PADDING = 5;
    private static final int ENTRY_HEIGHT = 16;
    private static final int TEXT_PADDING = 12;
    private List<HunterMapMenuEntries.Entry> entries;
    private String title;
    private TextRenderer text;
    private int x;
    private int y;
    private int width;

    boolean isOpen() { return entries != null; }

    void close() { entries = null; }

    void open(Anchor anchor, String heading, List<HunterMapMenuEntries.Entry> items, TextRenderer renderer) {
        text = renderer;
        title = heading;
        int widest = Math.max(items.stream().mapToInt(entry -> renderer.getWidth(entry.label())).max().orElse(0), heading == null ? 0 : renderer.getWidth(heading));
        width = widest + TEXT_PADDING + PADDING * 2;
        int height = items.size() * ENTRY_HEIGHT + titleHeight() + PADDING * 2;
        x = Math.clamp(anchor.x(), PADDING, Math.max(PADDING, anchor.screenWidth() - width - PADDING));
        y = Math.clamp(anchor.y(), PADDING, Math.max(PADDING, anchor.screenHeight() - height - PADDING));
        entries = items;
    }

    private int titleHeight() { return title == null ? 0 : ENTRY_HEIGHT; }

    private int height() { return entries.size() * ENTRY_HEIGHT + titleHeight() + PADDING * 2; }

    private int row(double mouseX, double mouseY) {
        int first = y + PADDING + titleHeight();
        if (mouseX < x + 1 || mouseX >= x + width - 1 || mouseY < first || mouseY >= first + entries.size() * ENTRY_HEIGHT) return -1;
        return (int) (mouseY - first) / ENTRY_HEIGHT;
    }

    void draw(DrawContext context, int mouseX, int mouseY, float delta) {
        if (entries == null) return;
        context.fill(x, y, x + width, y + height(), HunterMapTheme.BORDER);
        context.fill(x + 1, y + 1, x + width - 1, y + height() - 1, HunterMapTheme.PANEL);
        int hovered = row(mouseX, mouseY);
        if (title != null) {
            int titleTop = y + PADDING;
            context.drawTextWithShadow(text, title, x + PADDING + TEXT_PADDING / 2, titleTop + (ENTRY_HEIGHT - text.fontHeight) / 2 + 1, HunterMapTheme.ACCENT);
            context.fill(x + 1, titleTop + ENTRY_HEIGHT - 1, x + width - 1, titleTop + ENTRY_HEIGHT, HunterMapTheme.BUTTON_BORDER);
        }
        for (int index = 0; index < entries.size(); index++) {
            int top = y + PADDING + titleHeight() + index * ENTRY_HEIGHT;
            int color = HunterMapMenuRow.draw(context, x + 1, top, x + width - 1, ENTRY_HEIGHT, index == hovered, index == entries.size() - 1);
            context.drawTextWithShadow(text, entries.get(index).label(), x + PADDING + TEXT_PADDING / 2, top + (ENTRY_HEIGHT - text.fontHeight) / 2 + 1, color);
        }
    }

    boolean mouseClicked(Click click, boolean doubled) {
        if (entries == null) return false;
        int index = row(click.x(), click.y());
        HunterMapMenuEntries.Entry chosen = index < 0 ? null : entries.get(index);
        close();
        if (chosen != null) chosen.action().run();
        return true;
    }

    boolean keyPressed(KeyInput input) {
        if (entries == null || input.key() != ESCAPE_KEY) return false;
        close();
        return true;
    }
}
