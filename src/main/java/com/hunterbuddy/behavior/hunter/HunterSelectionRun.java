package com.hunterbuddy.behavior.hunter;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class HunterSelectionRun {
    enum Phase { PENDING, ACCESS, FOLLOW }
    private final HunterRoute route;
    private final Map<String, String> skipped = new HashMap<>();
    private final Map<String, HunterTrailMap.Branch> prepared = new HashMap<>();
    private HunterSelectionPlan plan;
    private Phase phase = Phase.PENDING;
    private List<Long> line = List.of();
    private Set<Long> cells = Set.of();
    private HunterFollowGoal goal;
    private int budget;

    HunterSelectionRun(HunterRoute route) { this.route = route; }

    boolean active() { return plan != null; }
    boolean finished() { return active() && plan.finished(); }
    boolean pending() { return active() && !finished() && phase == Phase.PENDING; }
    boolean accessing() { return active() && !finished() && phase == Phase.ACCESS; }
    boolean following() { return active() && !finished() && phase == Phase.FOLLOW; }
    HunterSelectionPlan plan() { return plan; }
    List<Long> line() { return line; }
    boolean contains(long cell) { return cells.contains(cell); }
    HunterTrailMap.Branch branch(String id) { return prepared.get(id); }
    HunterFollowGoal goal() { return goal; }
    int budget() { return budget; }
    void goal(HunterFollowGoal value) { goal = value; }

    void install(HunterSelectionPlan value) {
        install(value, Map.of());
    }

    void install(HunterSelectionPlan value, Map<String, HunterTrailMap.Branch> branches) {
        plan = value;
        phase = Phase.PENDING;
        skipped.clear();
        prepared.clear();
        prepared.putAll(branches);
        line = List.of();
        cells = Set.of();
        goal = null;
        show("selection planned " + plan.steps().size(), true);
    }

    void restore(HunterSelectionPlan value) {
        if (value == null) return;
        if (!value.valid() || value.dimension() != route.dimension()) {
            show("selection lost: " + (!value.valid() ? "invalid saved plan" : "other dimension"), false);
            route.runtime.log("SELECTION_LOST reason=" + (!value.valid() ? "invalid-saved-plan" : "other-dimension"));
            return;
        }
        install(new HunterSelectionPlan(value.dimension(), List.copyOf(value.steps()), value.index(), value.vertex()));
        show("selection resumed " + Math.min(value.index() + 1, value.steps().size()) + "/" + value.steps().size(), true);
    }

    void access(List<Long> cells) {
        line = List.copyOf(cells);
        this.cells = Set.copyOf(cells);
        budget = route.budgetTicks(HunterPolyline.length(line) * 16
            + Math.hypot(route.player.x() - (HunterCell.x(line.getFirst()) + .5) * 16, route.player.z() - (HunterCell.z(line.getFirst()) + .5) * 16));
        phase = Phase.ACCESS;
        goal = null;
    }

    void follow() { phase = Phase.FOLLOW; }
    void vertex(int value) { plan = plan.at(value); }

    void advance(String reason) {
        int number = plan.index() + 1;
        prepared.remove(plan.current().id());
        if (reason == null) route.runtime.log("SELECTION_BRANCH " + number + "/" + plan.steps().size() + " id=" + plan.current().id() + " done");
        else {
            route.runtime.log("SELECTION_SKIP " + number + " id=" + plan.current().id() + " reason=" + reason);
            skipped.put(plan.current().id(), "skipped " + number + ": " + reason);
        }
        plan = plan.next();
        phase = Phase.PENDING;
        line = List.of();
        cells = Set.of();
        goal = null;
        show(reason == null ? "selection " + Math.min(plan.index() + 1, plan.steps().size()) + "/" + plan.steps().size()
            : "skipped " + number + ": " + reason, true);
    }

    void cancel(String reason) {
        if (!active()) return;
        show("selection " + reason, false);
        route.runtime.log("SELECTION_CANCEL reason=" + reason);
        plan = null;
        prepared.clear();
        line = List.of();
        cells = Set.of();
        goal = null;
    }

    void complete() {
        show("done: selection followed", false);
        route.runtime.log("SELECTION_DONE");
        plan = null;
        prepared.clear();
        line = List.of();
        cells = Set.of();
        goal = null;
    }

    void show(String text, boolean active) {
        String server = route.runtime.world().server();
        HunterSelectionView.show(server, plan, text, skipped);
        HunterMapOrders.go(server, text, active);
    }
}
