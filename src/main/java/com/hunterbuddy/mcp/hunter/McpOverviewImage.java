package com.hunterbuddy.mcp.hunter;

import java.util.List;
import java.util.Optional;

public record McpOverviewImage(List<String> rows, int chunksPerColumn, Optional<Place> bot) {
    public record Place(int column, int row) {}

    public int chunksPerRow() { return chunksPerColumn * 2; }
}
