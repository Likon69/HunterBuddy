package com.hunterbuddy.behavior.hunter.route.line;

import java.util.Collections;
import java.util.List;

public record HunterLineTrack(String id, List<Long> cells, List<Long> vertices, List<Long> reachable, List<HunterRouteKind> kinds, List<Long> detour) {
    public HunterLineTrack {
        cells = cells == null ? List.of() : Collections.unmodifiableList(cells);
        vertices = vertices == null ? List.of() : List.copyOf(vertices);
        reachable = reachable == null ? cells : Collections.unmodifiableList(reachable);
        kinds = kinds == null || kinds.size() != vertices.size() ? Collections.nCopies(vertices.size(), HunterRouteKind.TRUNK) : kinds.stream().map(kind -> kind == null ? HunterRouteKind.TRUNK : kind).toList();
        detour = detour == null ? List.of() : List.copyOf(detour);
    }

    public HunterLineTrack(String id, List<Long> cells, List<Long> vertices, List<Long> reachable, List<HunterRouteKind> kinds) { this(id, cells, vertices, reachable, kinds, null); }

    public HunterLineTrack(String id, List<Long> cells, List<Long> vertices, List<Long> reachable) { this(id, cells, vertices, reachable, null); }

    public HunterLineTrack(String id, List<Long> cells, List<Long> vertices) { this(id, cells, vertices, cells, null); }
}
