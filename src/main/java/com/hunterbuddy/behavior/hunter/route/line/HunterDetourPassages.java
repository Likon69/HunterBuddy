package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchState;
import java.util.ArrayList;
import java.util.List;

public record HunterDetourPassages(String current, List<String> tried, HunterBranchState trail, boolean lost) {
    public static final HunterDetourPassages NONE = new HunterDetourPassages(null, List.of(), null, false);

    public HunterDetourPassages {
        tried = tried == null ? List.of() : List.copyOf(tried);
    }

    public boolean active() { return current != null; }

    boolean valid() { return !active() || trail != null && trail.segment() != null; }

    HunterDetourPassages begun(String node, HunterBranchState trail) { return new HunterDetourPassages(node, withTried(node), trail, false); }

    HunterDetourPassages attempted(String node) { return new HunterDetourPassages(current, withTried(node), trail, lost); }

    HunterDetourPassages ended() { return new HunterDetourPassages(null, tried, null, false); }

    HunterDetourPassages trailLost() { return new HunterDetourPassages(null, tried, null, true); }

    private List<String> withTried(String node) {
        if (tried.contains(node)) return tried;
        List<String> grown = new ArrayList<>(tried);
        grown.add(node);
        return grown;
    }
}
