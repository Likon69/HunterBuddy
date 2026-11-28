package com.hunterbuddy.behavior.hunter.map.menus;

import com.hunterbuddy.behavior.hunter.map.scale.HunterMapTooltip;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapRound;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapMouse;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

public final class HunterMapPopup implements HunterMapMenu {
    public enum Box { NONE, EMPTY, CHECKED }

    public record Item(String label, HunterMapButtonStyle style, Runnable action, Box box) {
        public Item(String label, HunterMapButtonStyle style, Runnable action) { this(label, style, action, Box.NONE); }

        int indent() { return box == Box.NONE ? 0 : HunterMapCheckBox.SPAN; }
    }

    private static final int PADDING = 8;
    private static final int ROW = 22;
    private final String title;
    private final Supplier<List<Item>> items;
    private Anchor anchor;

    public HunterMapPopup(String title, Supplier<List<Item>> items) {
        this.title = title;
        this.items = items;
    }

    @Override public void open(Anchor anchor, TextRenderer text) { this.anchor = anchor; }

    private int width(TextRenderer text, List<Item> rows) {
        int widest = text.getWidth(title);
        for (Item row : rows) widest = Math.max(widest, row.indent() + text.getWidth(CoordinateCensor.apply(row.label())));
        return Math.min(anchor.width(), widest + PADDING * 2);
    }

    private int left(int width) { return Math.clamp(anchor.left(), 0, Math.max(0, anchor.width() - width)); }

    @Override public void draw(Display display) {
        DrawContext context = display.context();
        TextRenderer text = display.text();
        var pointer = display.mouse();
        List<Item> rows = items.get();
        int width = width(text, rows), x = left(width), y = anchor.top();
        HunterMapRound.fill(context, x, y, x + width, y + ROW * (rows.size() + 1) + PADDING, HunterMapTheme.PANEL, 5);
        context.drawText(text, title, x + PADDING, y + PADDING, HunterMapTheme.ACCENT, false);
        for (int index = 0; index < rows.size(); index++) drawItem(context, text, rows.get(index),
            new Row(x, y + ROW * (index + 1), width, pointer));
    }

    private record Row(int x, int y, int width, HunterMapMouse pointer) {
        boolean hovered() { return pointer.x() >= x && pointer.x() < x + width && pointer.y() >= y && pointer.y() < y + ROW; }
    }

    private void drawItem(DrawContext context, TextRenderer text, Item item, Row row) {
        boolean hovered = row.hovered() && item.action() != null;
        HunterMapRound.fill(context, row.x() + PADDING, row.y(), row.x() + row.width() - PADDING, row.y() + ROW,
            hovered ? item.style().hover() : item.style().background());
        String label = CoordinateCensor.apply(item.label());
        if (item.box() != Box.NONE) HunterMapCheckBox.draw(context, row.x() + PADDING + 2, row.y() + (ROW - HunterMapCheckBox.SIZE) / 2, item.box() == Box.CHECKED);
        int room = Math.max(0, row.width() - PADDING * 2 - item.indent());
        context.drawText(text, text.trimToWidth(label, room), row.x() + PADDING + item.indent(), row.y() + PADDING, item.style().text(), false);
        if (row.hovered() && text.getWidth(label) > room) HunterMapTooltip.show(text, Text.literal(label), row.pointer().x(), row.pointer().y());
    }

    public boolean click(Click click, TextRenderer text) {
        List<Item> rows = items.get();
        int width = width(text, rows), x = left(width);
        boolean inside = click.x() >= x && click.x() < x + width && click.y() >= anchor.top()
            && click.y() < anchor.top() + ROW * (rows.size() + 1) + PADDING;
        if (!inside) return false;
        int index = (int) (click.y() - anchor.top()) / ROW - 1;
        if (click.button() == 0 && index >= 0 && index < rows.size() && rows.get(index).action() != null) rows.get(index).action().run();
        return true;
    }

}
