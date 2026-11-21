package com.hunterbuddy.mcp.hunter;

import java.util.List;

public record McpOverviewPath(boolean followed, List<Long> cells) {
    public McpOverviewPath { cells = List.copyOf(cells); }
}
