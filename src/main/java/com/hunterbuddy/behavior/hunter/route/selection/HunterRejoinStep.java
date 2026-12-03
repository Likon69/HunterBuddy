package com.hunterbuddy.behavior.hunter.route.selection;

final class HunterRejoinStep {
    private static final String PREFIX = "rejoin:";

    private HunterRejoinStep() {}

    static boolean is(HunterSelectionPlan.Step step) { return step.id().startsWith(PREFIX); }

    static String id(HunterSelectionPlan plan, String branch, int vertex) {
        String prefix = PREFIX + branch + ":";
        long present = plan.steps().stream().filter(step -> step.id().startsWith(prefix)).count();
        return prefix + (present + 1) + ":" + vertex;
    }

    static int vertex(HunterSelectionPlan.Step step) {
        String id = step.id();
        return Integer.parseInt(id.substring(id.lastIndexOf(':') + 1));
    }
}
