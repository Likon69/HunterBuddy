package com.hunterbuddy.behavior.hunter.route.line;

import java.util.List;

public record HunterLineTrack(String id, List<Long> cells, List<Long> vertices) {
    public HunterLineTrack {
        cells = cells == null ? List.of() : List.copyOf(cells);
        vertices = vertices == null ? List.of() : List.copyOf(vertices);
    }
}
