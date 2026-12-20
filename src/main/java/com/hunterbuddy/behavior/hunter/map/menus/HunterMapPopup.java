package com.hunterbuddy.behavior.hunter.map.menus;

import com.hunterbuddy.behavior.hunter.map.scale.HunterMapFont;
import com.hunterbuddy.behavior.hunter.map.scale.HunterMapTooltip;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapRound;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapMouse;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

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

    @Override public void open(Anchor anchor, Font text) { this.anchor = anchor; }

    public static int height(Font text, int items) { return rowHeight(text) * (items + 1) + PADDING; }

    private static int rowHeight(Font text) { return ROW + HunterMapFont.extra(text); }

    private int width(Font text, List<Item> rows) {
        int widest = HunterMapFont.width(text, title);
        for (Item row : rows) widest = Math.max(widest, row.indent() + HunterMapFont.width(text, CoordinateCensor.apply(row.label())));
        return Math.min(anchor.width(), widest + PADDING * 2);
    }

    private int left(int width) { return Math.clamp(anchor.left(), 0, Math.max(0, anchor.width() - width)); }

    @Override public void draw(Display display) {
        GuiGraphicsExtractor context = display.context();
        Font text = display.text();
        var pointer = display.mouse();
        List<Item> rows = items.get();
        int width = width(text, rows), x = left(width), y = anchor.top(), row = rowHeight(text);
        HunterMapRound.fill(context, x, y, x + width, y + height(text, rows.size()), HunterMapTheme.PANEL, 5);
        HunterMapFont.draw(context, text, title, x + PADDING, y + PADDING, HunterMapTheme.ACCENT);
        for (int index = 0; index < rows.size(); index++) drawItem(context, text, rows.get(index),
            new Row(x, y + row * (index + 1), width, row, pointer));
    }

    private record Row(int x, int y, int width, int height, HunterMapMouse pointer) {
        boolean hovered() { return pointer.x() >= x && pointer.x() < x + width && pointer.y() >= y && pointer.y() < y + height; }
    }

    private void drawItem(GuiGraphicsExtractor context, Font text, Item item, Row row) {
        boolean hovered = row.hovered() && item.action() != null;
        HunterMapRound.fill(context, row.x() + PADDING, row.y(), row.x() + row.width() - PADDING, row.y() + row.height(),
            hovered ? item.style().hover() : item.style().background());
        String label = CoordinateCensor.apply(item.label());
        if (item.box() != Box.NONE) HunterMapCheckBox.draw(context, row.x() + PADDING + 2, row.y() + (row.height() - HunterMapCheckBox.SIZE) / 2, item.box() == Box.CHECKED);
        int room = Math.max(0, row.width() - PADDING * 2 - item.indent());
        HunterMapFont.draw(context, text, HunterMapFont.trim(text, label, room), row.x() + PADDING + item.indent(), row.y() + PADDING, item.style().text());
        if (row.hovered() && HunterMapFont.width(text, label) > room) HunterMapTooltip.show(text, Component.literal(label), row.pointer().x(), row.pointer().y());
    }

    public boolean click(MouseButtonEvent click, Font text) {
        List<Item> rows = items.get();
        int width = width(text, rows), x = left(width);
        boolean inside = click.x() >= x && click.x() < x + width && click.y() >= anchor.top()
            && click.y() < anchor.top() + height(text, rows.size());
        if (!inside) return false;
        int index = (int) (click.y() - anchor.top()) / rowHeight(text) - 1;
        if (click.button() == InputConstants.MOUSE_BUTTON_LEFT && index >= 0 && index < rows.size() && rows.get(index).action() != null) rows.get(index).action().run();
        return true;
    }

}
