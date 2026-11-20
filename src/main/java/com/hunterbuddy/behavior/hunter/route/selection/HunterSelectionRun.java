package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.flight.following.HunterFollowGoal;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public final class HunterSelectionRun {
    enum Phase { PENDING, ACCESS, FOLLOW }
    private final HunterRoute route;
    private final HunterExitRegistry exits;
    private final Map<String, String> skipped = new HashMap<>();
    private final Map<String, HunterTrailMap.Branch> prepared = new HashMap<>();
    private HunterSelectionPlan plan;
    private Phase phase = Phase.PENDING;
    private List<Long> line = List.of();
    private final Set<Long> corridor = new HashSet<>();
    private CompletableFuture<Map<String, HunterTrailMap.Branch>> reading;
    private boolean waiting;
    private int createdAtStart;
    private int forgottenAtStart;
    private boolean limitShown;
    private HunterFollowGoal goal;
    private int budget;

    public HunterSelectionRun(HunterRoute route, HunterExitRegistry exits) { this.route = route; this.exits = exits; }

    public boolean active() { return plan != null; }
    boolean finished() { return active() && plan.finished(); }
    boolean pending() { return active() && !finished() && phase == Phase.PENDING; }
    boolean accessing() { return active() && !finished() && phase == Phase.ACCESS; }
    public boolean following() { return active() && !finished() && phase == Phase.FOLLOW; }
    public HunterSelectionPlan plan() { return plan; }
    List<Long> line() { return line; }
    public boolean contains(long cell) { settle(); return corridor.contains(cell); }
    boolean waiting() { return waiting; }
    void waiting(boolean value) { waiting = value; }

    private void settle() {
        if (reading == null || !reading.isDone()) return;
        CompletableFuture<Map<String, HunterTrailMap.Branch>> done = reading;
        reading = null;
        if (done.isCompletedExceptionally() || plan == null) return;
        Map<String, HunterTrailMap.Branch> branches = done.getNow(Map.of());
        plan.steps().stream().filter(step -> step.start() != null && branches.containsKey(step.id()) && !prepared.containsKey(step.id())).forEach(step -> {
            prepared.put(step.id(), branches.get(step.id()));
            corridor.addAll(HunterSelectionCorridor.of(branches.get(step.id()), step));
        });
    }
    HunterTrailMap.Branch branch(String id) { return prepared.get(id); }
    public HunterFollowGoal goal() { return goal; }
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
        goal = null;
        waiting = false;
        reading = null;
        corridor.clear();
        prepared.forEach((id, branch) -> plan.steps().stream().filter(step -> step.id().equals(id) && step.start() != null)
            .forEach(step -> corridor.addAll(HunterSelectionCorridor.of(branch, step))));
        createdAtStart = exits.created();
        forgottenAtStart = exits.forgottenOldest();
        limitShown = false;
        show("selection planned " + plan.steps().size(), true);
    }

    public void restore(HunterSelectionPlan value) {
        if (value == null) return;
        if (!value.valid() || value.dimension() != route.session().dimension()) {
            show("selection lost: " + (!value.valid() ? "invalid saved plan" : "other dimension"), false);
            route.runtime().log("SELECTION_LOST reason=" + (!value.valid() ? "invalid-saved-plan" : "other-dimension"));
            return;
        }
        Map<String, HunterTrailMap.Branch> bits = new HashMap<>();
        value.steps().stream().filter(step -> step.path() != null && step.path().size() >= 2).forEach(step -> bits.put(step.id(), step.branch()));
        install(new HunterSelectionPlan(value.dimension(), List.copyOf(value.steps()), value.index(), value.vertex()), bits);
        List<String> unread = value.steps().stream().filter(step -> step.path() == null && step.start() != null).map(HunterSelectionPlan.Step::id).distinct().toList();
        if (!unread.isEmpty()) reading = route.runtime().regions().selectionBranches(unread);
        show("selection resumed " + Math.min(value.index() + 1, value.steps().size()) + "/" + value.steps().size(), true);
    }

    void access(List<Long> cells) {
        line = List.copyOf(cells);
        budget = route.choice().budgetTicks(HunterPolyline.length(line) * 16
            + Math.hypot(route.player().x() - (HunterCell.x(line.getFirst()) + .5) * 16, route.player().z() - (HunterCell.z(line.getFirst()) + .5) * 16));
        phase = Phase.ACCESS;
        goal = null;
    }

    void prepared(HunterSelectionPlan.Step step, HunterTrailMap.Branch branch) {
        if (prepared.put(step.id(), branch) == null) corridor.addAll(HunterSelectionCorridor.of(branch, step));
    }

    void noteExitLimit() {
        if (!active() || limitShown || exits.forgottenOldest() == forgottenAtStart) return;
        limitShown = true;
        show("exit limit reached: oldest forgotten", true);
    }

    private void logExits() {
        route.runtime().log("SELECTION_EXITS added=" + (exits.created() - createdAtStart) + " open=" + exits.open());
    }

    void follow() { phase = Phase.FOLLOW; waiting = false; }
    void vertex(int value) { plan = plan.at(value); }

    void advance(String reason) {
        int number = plan.index() + 1;
        String finished = plan.current().id();
        if (plan.steps().stream().skip(plan.index() + 1).noneMatch(step -> step.id().equals(finished))) prepared.remove(finished);
        if (reason == null) route.runtime().log("SELECTION_BRANCH " + number + "/" + plan.steps().size() + " id=" + plan.current().id() + " done");
        else {
            route.runtime().log("SELECTION_SKIP " + number + " id=" + plan.current().id() + " reason=" + reason);
            skipped.put(plan.current().id(), "skipped " + number + ": " + reason);
        }
        plan = plan.next();
        phase = Phase.PENDING;
        waiting = false;
        line = List.of();
        goal = null;
        show(reason == null ? "selection " + Math.min(plan.index() + 1, plan.steps().size()) + "/" + plan.steps().size()
            : "skipped " + number + ": " + reason, true);
    }

    void cancel(String reason) {
        if (!active()) return;
        route.runtime().log("SELECTION_CANCEL reason=" + reason);
        logExits();
        corridor.clear();
        reading = null;
        waiting = false;
        plan = null;
        prepared.clear();
        line = List.of();
        goal = null;
        show("selection " + reason, false);
    }

    void complete() {
        route.runtime().log("SELECTION_DONE");
        logExits();
        corridor.clear();
        reading = null;
        waiting = false;
        plan = null;
        prepared.clear();
        line = List.of();
        goal = null;
        show("done: selection followed", false);
    }

    void show(String text, boolean active) {
        String server = route.runtime().world().server();
        HunterSelectionView.show(server, plan, text, skipped);
        HunterMapOrders.go(server, text, active);
    }
}
