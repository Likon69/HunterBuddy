package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapSelection;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchChoice;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.flight.following.HunterFollowGoal;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.route.orders.HunterOrderState;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongPredicate;

public final class HunterSelectionRun {
    private final HunterBranchChoice choice;
    private final HunterExitRegistry exits;
    private final HunterRouteSession session;
    private final HunterRouteRuntime runtime;
    private final HunterPlayerView player;

    enum Phase { PENDING, ACCESS, FOLLOW }
    enum Span { SEEN, ADDED, UNCOVERED, AGAIN }
    private final Map<String, HunterTrailMap.Branch> prepared = new HashMap<>();
    private HunterSelectionSeen seen;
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
    private boolean relaunched;
    private int cutNoted = -1;

    public boolean active() { return plan != null; }
    boolean relaunched() { return relaunched; }
    void noteRelaunched() { relaunched = true; }
    boolean noteCut(int apex) {
        if (apex == cutNoted) return false;
        cutNoted = apex;
        return true;
    }
    boolean finished() { return active() && plan.finished(); }
    boolean pending() { return active() && !finished() && phase == Phase.PENDING; }
    public boolean accessing() { return active() && !finished() && phase == Phase.ACCESS; }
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
        install(value, branches, "selection planned " + value.steps().size());
    }

    private void install(HunterSelectionPlan value, Map<String, HunterTrailMap.Branch> branches, String accepted) {
        plan = value;
        phase = Phase.PENDING;
        relaunched = false;
        cutNoted = -1;
        seen = null;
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
        HunterMapOrders.noted(runtime.world().server(), HunterOrderState.ACCEPTED, accepted);
        showRunning("selection planned " + plan.steps().size());
    }

    public void restore(HunterSelectionPlan value) {
        if (value == null) return;
        if (!value.valid() || value.dimension() != session.dimension()) {
            runtime.log("SELECTION_LOST reason=" + (!value.valid() ? "invalid-saved-plan" : "other-dimension"));
            return;
        }
        Map<String, HunterTrailMap.Branch> bits = new HashMap<>();
        value.steps().stream().filter(step -> step.path() != null && step.path().size() >= 2).forEach(step -> bits.put(step.id(), step.branch()));
        install(new HunterSelectionPlan(value.dimension(), List.copyOf(value.steps()), value.index(), value.vertex(), value.skipped()), bits,
            "selection resumed " + Math.min(value.index() + 1, value.steps().size()) + "/" + value.steps().size());
        List<String> unread = value.steps().stream().filter(step -> step.path() == null && step.start() != null).map(HunterSelectionPlan.Step::id).distinct().toList();
        if (!unread.isEmpty()) reading = runtime.regions().selectionBranches(unread);
        showRunning("selection resumed " + Math.min(value.index() + 1, value.steps().size()) + "/" + value.steps().size());
    }

    void access(List<Long> cells) {
        line = List.copyOf(cells);
        seen = HunterSelectionSeen.of(line);
        budget = choice.budgetTicks(HunterPolyline.length(line) * 16
            + Math.hypot(player.x() - (HunterCell.x(line.getFirst()) + .5) * 16, player.z() - (HunterCell.z(line.getFirst()) + .5) * 16));
        phase = Phase.ACCESS;
        goal = null;
    }

    void prepared(HunterSelectionPlan.Step step, HunterTrailMap.Branch branch) {
        if (prepared.put(step.id(), branch) == null) corridor.addAll(HunterSelectionCorridor.of(branch, step));
    }

    void noteExitLimit() {
        if (!active() || limitShown || exits.forgottenOldest() == forgottenAtStart) return;
        limitShown = true;
        showRunning("exit limit reached: oldest forgotten");
    }

    private void logExits() {
        runtime.log("SELECTION_EXITS added=" + (exits.created() - createdAtStart) + " open=" + exits.open());
    }

    void follow() { phase = Phase.FOLLOW; waiting = false; }
    void vertex(int value) { plan = plan.at(value); }

    void noteSeen(double x, double z, double radius, LongPredicate loaded) {
        if (seen != null) seen.mark(x, z, radius, loaded);
    }

    Span skipSpan(int from, int to) {
        HunterSelectionPlan.Step step = plan.current();
        List<Long> span = line.subList(from, Math.min(to + 1, line.size()));
        String detail = "branch=" + step.id() + " from=" + from + " to=" + to + " cells=" + span.size();
        if (seen != null && seen.covers(span)) {
            runtime.log("SELECTION_SPAN_SEEN " + detail);
            return Span.SEEN;
        }
        if (HunterRejoinStep.is(step)) return Span.AGAIN;
        if (span.size() < 2) {
            plan = plan.withSkip(new HunterSelectionPlan.Skip(step.id(), plan.index() + 1, from, to, "too-short-to-rejoin"));
            runtime.log("SELECTION_SPAN_REMAINING " + detail + " rejoin=no");
            return Span.UNCOVERED;
        }
        double width = HunterSelectionApex.width(prepared.get(step.id()));
        String id = HunterRejoinStep.id(plan, step.id(), from);
        HunterSelectionPlan.Step added = new HunterSelectionPlan.Step(id, false, span.getFirst(), span.getLast(), span, step.id(), width);
        plan = plan.withStepAfterCurrent(added);
        prepared(added, added.branch());
        runtime.log("SELECTION_SPAN_REMAINING " + detail + " rejoin=" + id);
        return Span.ADDED;
    }

    void advance(String reason) {
        int number = plan.index() + 1;
        String finished = plan.current().id();
        if (plan.steps().stream().skip(plan.index() + 1).noneMatch(step -> step.id().equals(finished))) prepared.remove(finished);
        if (reason == null) runtime.log("SELECTION_BRANCH " + number + "/" + plan.steps().size() + " id=" + plan.current().id() + " done");
        else {
            runtime.log("SELECTION_SKIP " + number + " id=" + plan.current().id() + " reason=" + reason);
            plan = plan.withSkip(new HunterSelectionPlan.Skip(plan.current().id(), number, plan.vertex(), Math.max(plan.vertex(), line.size() - 1), reason));
        }
        plan = plan.next();
        phase = Phase.PENDING;
        relaunched = false;
        cutNoted = -1;
        waiting = false;
        line = List.of();
        goal = null;
        showRunning(reason == null ? "selection " + Math.min(plan.index() + 1, plan.steps().size()) + "/" + plan.steps().size()
            : "skipped " + number + ": " + reason);
    }

    public void releaseAfterStop() {
        if (!active()) return;
        cancel("stopped");
        HunterMapSelection.clear(runtime.world().server());
    }

    private List<HunterSelectionPlan.Skip> notCovered() {
        List<HunterSelectionPlan.Skip> all = new ArrayList<>(plan.skipped());
        for (int at = Math.min(plan.index(), plan.steps().size()); at < plan.steps().size(); at++) {
            HunterSelectionPlan.Step step = plan.steps().get(at);
            if (!HunterRejoinStep.is(step) || step.path() == null) continue;
            int from = HunterRejoinStep.vertex(step);
            all.add(new HunterSelectionPlan.Skip(step.id(), at + 1, from, from + step.path().size() - 1, "not-followed"));
        }
        return all;
    }

    private void logNotCovered(List<HunterSelectionPlan.Skip> sections) {
        sections.forEach(skip -> runtime.log("SELECTION_SECTION_NOT_COVERED branch=" + skip.id() + " from=" + skip.from() + " to=" + skip.to() + " reason=" + skip.reason()));
    }

    void cancel(String reason) {
        if (!active()) return;
        List<HunterSelectionPlan.Skip> sections = notCovered();
        Map<String, String> texts = plan.skippedTexts();
        runtime.log("SELECTION_CANCEL reason=" + reason + (sections.isEmpty() ? "" : " sections=" + sections.size()));
        logNotCovered(sections);
        logExits();
        corridor.clear();
        reading = null;
        waiting = false;
        plan = null;
        prepared.clear();
        line = List.of();
        goal = null;
        String text = "selection " + reason + (sections.isEmpty() ? "" : "; " + sections.size() + " section(s) not covered");
        HunterMapOrders.noted(runtime.world().server(), HunterOrderState.CANCELLED, reason);
        showEnded(text, texts);
    }

    void complete() {
        List<HunterSelectionPlan.Skip> sections = plan.skipped();
        Map<String, String> texts = plan.skippedTexts();
        runtime.log("SELECTION_DONE" + (sections.isEmpty() ? "" : " partial=" + sections.size()));
        logNotCovered(sections);
        logExits();
        corridor.clear();
        reading = null;
        waiting = false;
        plan = null;
        prepared.clear();
        line = List.of();
        goal = null;
        String partial = sections.size() + " section(s) not covered";
        HunterMapOrders.noted(runtime.world().server(), HunterOrderState.DONE, sections.isEmpty() ? "" : "partial: " + partial);
        showEnded(sections.isEmpty() ? "done: selection followed" : "done: " + partial, texts);
    }

    void showRunning(String text) {
        HunterSelectionView.show(runtime.world().server(), plan, text, plan == null ? Map.of() : plan.skippedTexts());
        HunterMapOrders.running(runtime.world().server(), text);
    }

    void showEnded(String text, Map<String, String> skippedTexts) {
        HunterSelectionView.show(runtime.world().server(), plan, text, skippedTexts);
        HunterMapOrders.ended(runtime.world().server(), text);
    }

    void showRefused(String text) {
        HunterSelectionView.show(runtime.world().server(), plan, text, Map.of());
        HunterMapOrders.refuse(runtime.world().server(), text);
    }

    public HunterSelectionRun(HunterBranchChoice choice, HunterExitRegistry exits, HunterRouteSession session, HunterRouteRuntime runtime, HunterPlayerView player) {
        this.choice = choice;
        this.exits = exits;
        this.session = session;
        this.runtime = runtime;
        this.player = player;
    }

}
