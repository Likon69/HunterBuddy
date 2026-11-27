package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTerrainTile;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;

public final class HunterMapLegend {
    private static final String[] TERRAIN = {"Old trail", "Modern trail", "Flown", "Received", "Fresh (other)"};
    private static final int[] TERRAIN_STATES = {5, 2, 4, 3, 8};
    private static final String[] SHAPES = {"Square: marker group (with its count)", "Circle: step of the plan", "Arrow: the bot",
        "Yellow dot: frontier", "Rose ring: selected target", "Number: point to look at"};
    private record LineState(String label, int color) {}
    private static final LineState[] LINE_STATES = {new LineState("Observed during this line", HunterMapTheme.PLAN_REACHED),
        new LineState("Still to observe", HunterMapTheme.PLAN_UNREACHED), new LineState("Selection / preview band", HunterMapTheme.SELECTED)};
    private static final int PADDING = 8;
    private static final int PANEL = HunterMapTheme.PANEL;
    private static final int BORDER = HunterMapTheme.BORDER;
    private static final int TEXT = HunterMapTheme.TEXT;
    private static final int TITLE = HunterMapTheme.ACCENT;
    private boolean open;
    private int x;
    private int y;

    public boolean isOpen() { return open; }

    public void close() { open = false; }

    public void toggle(int left, int top) { open = !open; x = left; y = top; }

    private int width(TextRenderer text) {
        int widest = 0;
        for (String line : SHAPES) widest = Math.max(widest, text.getWidth(line));
        for (String line : TERRAIN) widest = Math.max(widest, text.getWidth(line) + text.fontHeight + 2);
        for (LineState state : LINE_STATES) widest = Math.max(widest, text.getWidth(state.label()) + text.fontHeight + 2);
        return widest + PADDING * 2;
    }

    private int height(TextRenderer text) { return (TERRAIN.length + SHAPES.length + LINE_STATES.length + 3) * (text.fontHeight + 3) + PADDING * 2; }

    public void draw(DrawContext context, TextRenderer text) {
        if (!open) return;
        int width = width(text), height = height(text), line = text.fontHeight + 3;
        context.fill(x, y, x + width, y + height, BORDER);
        context.fill(x + 1, y + 1, x + width - 1, y + height - 1, PANEL);
        int row = y + PADDING;
        context.drawTextWithShadow(text, "Terrain", x + PADDING, row, TITLE);
        row += line;
        for (int index = 0; index < TERRAIN.length; index++) {
            context.fill(x + PADDING, row + 1, x + PADDING + text.fontHeight - 2, row + text.fontHeight - 1, HunterAtlasTerrainTile.swatch(TERRAIN_STATES[index]));
            context.drawTextWithShadow(text, TERRAIN[index], x + PADDING + text.fontHeight + 2, row, TEXT);
            row += line;
        }
        context.drawTextWithShadow(text, "Line", x + PADDING, row, TITLE);
        row += line;
        for (LineState state : LINE_STATES) {
            context.fill(x + PADDING, row + 1, x + PADDING + text.fontHeight - 2, row + text.fontHeight - 1, state.color());
            context.drawTextWithShadow(text, state.label(), x + PADDING + text.fontHeight + 2, row, TEXT);
            row += line;
        }
        context.drawTextWithShadow(text, "Shapes", x + PADDING, row, TITLE);
        row += line;
        for (String shape : SHAPES) {
            context.drawTextWithShadow(text, shape, x + PADDING, row, TEXT);
            row += line;
        }
    }

    public boolean click(Click click, TextRenderer text) {
        if (!open) return false;
        boolean inside = click.x() >= x && click.x() < x + width(text) && click.y() >= y && click.y() < y + height(text);
        if (!inside) open = false;
        return inside;
    }
}
