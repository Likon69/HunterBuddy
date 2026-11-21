package com.hunterbuddy.mcp.hunter;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

public record McpOverviewScene(String dimension, McpOverviewFrame frame, List<McpOverviewPath> paths, int branches, Set<Long> openEnds, Set<Long> portals,
                               OptionalLong order, Optional<McpOverviewBot> bot, boolean loading) {
    public McpOverviewScene {
        paths = List.copyOf(paths);
        openEnds = Set.copyOf(openEnds);
        portals = Set.copyOf(portals);
    }
}
