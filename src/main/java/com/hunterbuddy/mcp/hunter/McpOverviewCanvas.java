package com.hunterbuddy.mcp.hunter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class McpOverviewCanvas {
    private static final String PRIORITY = ".,+=#%oP!@";
    private final char[][] cells;

    McpOverviewCanvas(int columns, int rows) {
        cells = new char[rows][columns];
        for (char[] row : cells) Arrays.fill(row, '.');
    }

    boolean contains(int column, int row) { return row >= 0 && row < cells.length && column >= 0 && column < cells[row].length; }

    void plot(int column, int row, char symbol) {
        if (contains(column, row) && PRIORITY.indexOf(symbol) > PRIORITY.indexOf(cells[row][column])) cells[row][column] = symbol;
    }

    List<String> rows() {
        List<String> rows = new ArrayList<>();
        for (char[] row : cells) rows.add(new String(row));
        return rows;
    }
}
