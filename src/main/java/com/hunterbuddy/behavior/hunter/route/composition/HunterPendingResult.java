package com.hunterbuddy.behavior.hunter.route.composition;

import java.util.List;

public final class HunterPendingResult {
    private enum Result { NONE, SUCCEEDED, FAILED }

    private String node = "";
    private List<String> classes = List.of();
    private Result result = Result.NONE;

    public void launched(String crossedNode, List<String> crossedClasses) {
        node = crossedNode;
        classes = List.copyOf(crossedClasses);
        result = Result.NONE;
    }

    public void restore(String savedNode, List<String> savedClasses) { launched(savedNode, savedClasses); }

    public boolean awaiting() { return !node.isEmpty() && result == Result.NONE; }

    public boolean resolved() { return !node.isEmpty() && result != Result.NONE; }

    public boolean succeededAfterCrossing() { return result == Result.SUCCEEDED; }

    public void succeed() { if (awaiting()) result = Result.SUCCEEDED; }

    public void fail() { if (awaiting()) result = Result.FAILED; }

    public String node() { return awaiting() ? node : ""; }

    public String crossedNode() { return node; }

    public List<String> classes() { return awaiting() ? classes : List.of(); }

    public List<String> crossedClasses() { return classes; }

    public void clear() {
        node = "";
        classes = List.of();
        result = Result.NONE;
    }
}
