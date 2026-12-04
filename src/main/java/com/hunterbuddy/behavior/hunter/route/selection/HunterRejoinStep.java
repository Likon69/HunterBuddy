package com.hunterbuddy.behavior.hunter.route.selection;

import java.util.ArrayList;
import java.util.List;

final class HunterRejoinStep {
    private static final String PREFIX = "rejoin:";

    private HunterRejoinStep() {}

    static boolean is(HunterSelectionPlan.Step step) { return step.id().startsWith(PREFIX); }

    static int vertex(HunterSelectionPlan.Step step) {
        String id = step.id();
        return Integer.parseInt(id.substring(id.lastIndexOf(':') + 1));
    }

    static HunterSelectionPlan dropPending(HunterSelectionPlan plan) {
        if (plan.steps().stream().noneMatch(HunterRejoinStep::is)) return plan;
        List<HunterSelectionPlan.Step> kept = new ArrayList<>();
        List<HunterSelectionPlan.Skip> skipped = new ArrayList<>(plan.skipped());
        int index = 0;
        boolean droppedCurrent = false;
        for (int at = 0; at < plan.steps().size(); at++) {
            HunterSelectionPlan.Step step = plan.steps().get(at);
            if (!is(step)) {
                kept.add(step);
                if (at < plan.index()) index = kept.size();
                continue;
            }
            if (at >= plan.index()) {
                int from = vertex(step);
                skipped.add(new HunterSelectionPlan.Skip(step.parent(), at + 1, from, from + (step.path() == null ? 0 : step.path().size() - 1), "rejoin-not-resumed"));
            }
            if (at == plan.index()) droppedCurrent = true;
        }
        return new HunterSelectionPlan(plan.dimension(), List.copyOf(kept), index, droppedCurrent ? 0 : plan.vertex(), skipped);
    }
}
