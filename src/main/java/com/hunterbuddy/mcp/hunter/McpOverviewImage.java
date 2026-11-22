package com.hunterbuddy.mcp.hunter;

import java.util.List;
import java.util.Optional;

public record McpOverviewImage(List<String> rows, int chunksPerColumn, Optional<Place> bot, int flownCells, int branchCells, int branchCellsFlown,
                               int followedCells, int followedCellsFlown) {
    public record Place(int column, int row) {}

    public int chunksPerRow() { return chunksPerColumn * 2; }
}
