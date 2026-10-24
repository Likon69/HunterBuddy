package com.hunterbuddy.behavior.hunter;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

record HunterGroupCandidates(List<HunterSegment> segments, Set<String> traversed, Set<String> hubSegments, String xaeroUnavailable,
                             HunterXaeroRead xaeroRead) {
    static final HunterGroupCandidates EMPTY = new HunterGroupCandidates(List.of(), Set.of(), Set.of(), null, null);

    HunterGroupCandidates {
        segments = List.copyOf(segments);
        traversed = Set.copyOf(traversed);
        hubSegments = Set.copyOf(hubSegments);
    }

    static HunterGroupCandidates fromGrid(HunterGrid grid) {
        if (grid == null) return EMPTY;
        Set<String> hubs = new HashSet<>();
        for (HunterNode node : grid.nodes.values()) if (node.kind == HunterNode.Kind.HUB) hubs.addAll(node.segments);
        return new HunterGroupCandidates(List.copyOf(grid.segments.values()), grid.traversed, hubs, null, null);
    }

    HunterGroupCandidates merge(HunterGroupCandidates other) {
        Map<String, HunterSegment> byId = new LinkedHashMap<>();
        segments.forEach(segment -> byId.put(segment.id(), segment));
        other.segments.forEach(segment -> byId.putIfAbsent(segment.id(), segment));
        Set<String> done = new HashSet<>(traversed);
        done.addAll(other.traversed);
        Set<String> hubs = new HashSet<>(hubSegments);
        hubs.addAll(other.hubSegments);
        return new HunterGroupCandidates(List.copyOf(byId.values()), done, hubs, xaeroUnavailable != null ? xaeroUnavailable : other.xaeroUnavailable,
            xaeroRead != null ? xaeroRead : other.xaeroRead);
    }

    HunterGroupCandidates withXaeroUnavailable(String reason) {
        return new HunterGroupCandidates(segments, traversed, hubSegments, reason, xaeroRead);
    }
}
