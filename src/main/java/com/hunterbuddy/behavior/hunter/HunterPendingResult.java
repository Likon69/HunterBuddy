package com.hunterbuddy.behavior.hunter;

import java.util.List;

final class HunterPendingResult {
    private enum Result { NONE, SUCCEEDED, FAILED }

    private String node = "";
    private List<String> classes = List.of();
    private Result result = Result.NONE;

    void launched(String crossedNode, List<String> crossedClasses) {
        node = crossedNode;
        classes = List.copyOf(crossedClasses);
        result = Result.NONE;
    }

    void restore(String savedNode, List<String> savedClasses) { launched(savedNode, savedClasses); }

    boolean awaiting() { return !node.isEmpty() && result == Result.NONE; }

    boolean resolved() { return !node.isEmpty() && result != Result.NONE; }

    boolean succeededAfterCrossing() { return result == Result.SUCCEEDED; }

    void succeed() { if (awaiting()) result = Result.SUCCEEDED; }

    void fail() { if (awaiting()) result = Result.FAILED; }

    String node() { return awaiting() ? node : ""; }

    String crossedNode() { return node; }

    List<String> classes() { return awaiting() ? classes : List.of(); }

    List<String> crossedClasses() { return classes; }

    void clear() {
        node = "";
        classes = List.of();
        result = Result.NONE;
    }
}
