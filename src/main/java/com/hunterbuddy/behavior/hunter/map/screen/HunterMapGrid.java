package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterScreenBox;
import com.hunterbuddy.behavior.hunter.map.scale.HunterMapFont;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class HunterMapGrid {
    static final int COLUMNS = 8;
    static final int ROWS = 5;
    private static final int LINE = 0x44c8d2e0;
    private static final int LABEL_PADDING = 3;

    record Cell(int column, int row) {
        String name() { return String.valueOf((char) ('A' + column)) + (row + 1); }
    }

    private final int width;
    private final int top;
    private final int bottom;

    HunterMapGrid(int width, int top, int bottom) {
        this.width = width;
        this.top = top;
        this.bottom = bottom;
    }

    static Optional<Cell> parse(String name) {
        if (name == null || name.length() != 2) return Optional.empty();
        int column = Character.toUpperCase(name.charAt(0)) - 'A';
        int row = name.charAt(1) - '1';
        return column < 0 || column >= COLUMNS || row < 0 || row >= ROWS ? Optional.empty() : Optional.of(new Cell(column, row));
    }

    HunterScreenBox rectangle(Cell cell) {
        int height = bottom - top;
        return new HunterScreenBox(width * cell.column() / COLUMNS, top + height * cell.row() / ROWS,
            width * (cell.column() + 1) / COLUMNS, top + height * (cell.row() + 1) / ROWS);
    }

    void draw(GuiGraphicsExtractor context, Font font) {
        for (int column = 0; column < COLUMNS; column++) for (int row = 0; row < ROWS; row++) {
            Cell cell = new Cell(column, row);
            HunterScreenBox box = rectangle(cell);
            context.fill(box.left(), box.top(), box.right(), box.top() + 1, LINE);
            context.fill(box.left(), box.top(), box.left() + 1, box.bottom(), LINE);
            HunterMapFont.draw(context, font, cell.name(), box.left() + LABEL_PADDING, box.top() + LABEL_PADDING, HunterMapTheme.TEXT_DIM);
        }
    }
}
