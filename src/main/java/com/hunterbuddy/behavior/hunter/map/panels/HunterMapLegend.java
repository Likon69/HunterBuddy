package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.map.scale.HunterMapFont;
import com.hunterbuddy.behavior.hunter.map.scale.HunterMapTooltip;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapRound;
import com.hunterbuddy.behavior.hunter.map.menus.HunterMapMenu;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class HunterMapLegend implements HunterMapMenu {
    private static final int PADDING = 8;
    private static final int HEADER = 24;
    private static final int ROW_GAP = 6;
    private static final int WHEEL_ROWS = 3;
    private static final int SWATCH = 8;
    private static final int RING_STEPS = 16;
    private static final int RING_RADIUS = 3;
    private static final int DASH_LENGTH = 2;
    private static final int DASH_PERIOD = 4;
    private int x;
    private int y;
    private int width;
    private int height;
    private int offset;
    private int maximum;

    @Override public void open(Anchor anchor, Font text) { x = anchor.left(); y = anchor.top(); offset = 0; }

    public void scroll(double vertical) { offset = Math.clamp(offset - (int) Math.round(vertical * WHEEL_ROWS), 0, maximum); }

    private void layout(Font text, Display viewport, List<HunterMapLegendContent.Entry> rows) {
        int widest = HunterMapFont.width(text, "CONTROLS / LEGEND");
        for (var row : rows) widest = Math.max(widest, HunterMapFont.width(text, row.label()) + SWATCH + PADDING);
        width = Math.max(1, Math.min(widest + PADDING * 2, viewport.width() - PADDING * 2));
        int header = HEADER + HunterMapFont.extra(text);
        height = Math.max(header, Math.min(header + rows.size() * (HunterMapFont.height(text) + ROW_GAP) + PADDING, viewport.height() - PADDING * 2));
        x = Math.clamp(x, PADDING, Math.max(PADDING, viewport.width() - width - PADDING));
        y = Math.clamp(y, PADDING, Math.max(PADDING, viewport.height() - height - PADDING));
        int visible = Math.max(1, (height - header - PADDING) / (HunterMapFont.height(text) + ROW_GAP));
        maximum = Math.max(0, rows.size() - visible);
        offset = Math.clamp(offset, 0, maximum);
    }

    @Override public void draw(Display viewport) {
        GuiGraphicsExtractor context = viewport.context();
        Font text = viewport.text();
        int header = HEADER + HunterMapFont.extra(text);
        var rows = HunterMapLegendContent.rows();
        layout(text, viewport, rows);
        HunterMapRound.fill(context, x, y, x + width, y + height, HunterMapTheme.PANEL, 5);
        HunterMapFont.draw(context, text, "CONTROLS / LEGEND", x + PADDING, y + PADDING, HunterMapTheme.ACCENT);
        context.enableScissor(x, y + header, x + width, y + height - PADDING);
        String tooltip = drawRows(context, text, viewport, rows);
        context.disableScissor();
        if (tooltip != null) HunterMapTooltip.show(text, Component.literal(tooltip), viewport.mouse().x(), viewport.mouse().y());
    }

    private String drawRows(GuiGraphicsExtractor context, Font text, Display viewport, List<HunterMapLegendContent.Entry> rows) {
        String tooltip = null;
        int header = HEADER + HunterMapFont.extra(text);
        int rowHeight = HunterMapFont.height(text) + ROW_GAP;
        for (int index = offset; index < rows.size(); index++) {
            int top = y + header + (index - offset) * rowHeight;
            if (top + rowHeight > y + height - PADDING) break;
            var row = rows.get(index);
            int left = x + PADDING + SWATCH + PADDING;
            drawSymbol(context, row, x + PADDING, top);
            if (row.symbol() == HunterMapLegendContent.Symbol.SECTION) left = x + PADDING;
            String label = row.marker() == null ? row.label() : row.marker().tag + "  " + row.label();
            HunterMapFont.draw(context, text, HunterMapFont.trim(text, label, Math.max(0, x + width - PADDING - left)), left, top, row.color());
            if (viewport.mouse().x() >= x && viewport.mouse().x() < x + width && viewport.mouse().y() >= top && viewport.mouse().y() < top + rowHeight) tooltip = label;
        }
        return tooltip;
    }

    private static void drawSymbol(GuiGraphicsExtractor context, HunterMapLegendContent.Entry row, int x, int y) {
        switch (row.symbol()) {
            case SECTION -> {}
            case SWATCH -> context.fill(x, y, x + SWATCH, y + SWATCH, row.color());
            case HIGHWAY -> context.fill(x, y + SWATCH / 2, x + SWATCH, y + SWATCH / 2 + 1, row.color());
            case DOTTED -> {
                for (int at = 0; at < SWATCH; at += DASH_PERIOD) context.fill(x + at, y + SWATCH / 2, x + at + DASH_LENGTH, y + SWATCH / 2 + 1, row.color());
            }
            case RING -> {
                for (int step = 0; step < RING_STEPS; step++) {
                    double angle = Math.PI * 2 * step / RING_STEPS;
                    int px = x + SWATCH / 2 + (int) Math.round(Math.cos(angle) * RING_RADIUS);
                    int py = y + SWATCH / 2 + (int) Math.round(Math.sin(angle) * RING_RADIUS);
                    context.fill(px, py, px + 1, py + 1, row.color());
                }
            }
        }
    }

    @Override public boolean click(MouseButtonEvent click, Font text) {
        boolean inside = click.x() >= x && click.x() < x + width && click.y() >= y && click.y() < y + height;
        return inside;
    }
}
