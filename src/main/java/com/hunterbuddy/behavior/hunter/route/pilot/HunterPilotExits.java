package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkipMemory;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBranchRequests;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterAcquisition;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingRun;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionRun;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineRun;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterMeasurements;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.route.orders.HunterPilotCrossingOrders;
import com.hunterbuddy.behavior.hunter.route.orders.HunterPilotOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterContinueBeyond;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExit;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitReturn;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterForkExits;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterReturnPick;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontTerrain;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterKnownFollow;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailFronts;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public final class HunterPilotExits {
    private final HunterPilotPosition position;
    private final HunterPilotGoals goalsRun;
    private final HunterExitRegistry exits;
    private final HunterForkExits forks;
    private final HunterRouteRuntime runtime;
    private final HunterRouteSession session;
    private final HunterNavigation navigation;
    private final HunterLineRun lineRun;
    private final HunterPlayerView player;
    private final HunterBranchRun branch;
    private final HunterSelectionRun selection;
    private final HunterSettings settings;
    private final HunterRunState runState;
    private final HunterCrossingRun crossingRun;
    private final HunterPilot pilot;
    private final HunterAcquisition acquisition;
    private final HunterBranchRequests requests;
    private final HunterSearchSlots search;
    private final HunterSkipMemory skipMemory;
    private final HunterPassageZones passageZones;

    private static final long NO_FRONT = Long.MIN_VALUE;




    private final HunterReturnPick picker;

    private final HunterContinueBeyond beyond;

    private final HunterKnownFollow known;

    private String returning;

    private long trailAheadLogged = -1;

    private long stallCell = NO_FRONT;

    private long stallSince;

    private boolean stallLogged;

    private static final long TRAIL_AHEAD_STALL_TICKS = 200;

    private static final double TRAIL_AHEAD_CONE_COS = Math.cos(Math.toRadians(60));

    private final Set<String> arrivedThisPass = new HashSet<>();

    private final Set<String> skipNoted = new HashSet<>();

    private int settleDepth;

    private String departingFront;

    private final Set<String> leftFronts = new HashSet<>();

    private final HunterExitPeeks peeks = new HunterExitPeeks();

    private final Set<String> newExits = new HashSet<>();




    private long lastFront = NO_FRONT;

    private long behindCell = NO_FRONT;

    private String foundFrontExit;

    private final Set<String> skipped = new HashSet<>();

    private final HunterReturnWhy why = new HunterReturnWhy();

    boolean activityReturning() { return returning != null; }

    List<Long> returnPath() { return returning == null || goalsRun.frontPlan().outcome() != HunterFrontPath.Outcome.RETURN ? List.of() : List.copyOf(goalsRun.frontPlan().path()); }

    int exitsCreated() { return exits.created(); }

    int exitsForgotten() { return exits.forgottenOldest(); }

    int exitsOpen() { return exits.open(); }

    void observeSelectionExits() {
        position.refreshGrid();
        if (position.grid() == null) return;
        navigation.fronts().refresh(position.grid(), HunterCell.key(navigation.x(), navigation.z()),
            HunterTrailFronts.radius(position.grid(), player.viewDistance()));
        HunterFrontPath.Found observed = HunterFrontPath.search(
            new HunterFrontTerrain(navigation, player, session, pilot, position.grid()),
            HunterCell.key(navigation.x(), navigation.z()), null, branch.heading());
        List<HunterFrontPath.Other> others = new ArrayList<>(observed.others().stream().filter(other -> !selection.contains(other.cell())).toList());
        if (!observed.path().isEmpty() && !selection.contains(observed.path().getLast())) {
            long attach = observed.path().getFirst();
            others.add(new HunterFrontPath.Other(observed.path().getLast(), attach, observed.path().size(), observed.path(), List.of(attach), "fork"));
        }
        forks.register(session.dimension(), new HunterFrontPath.Found(observed.outcome(), List.of(), observed.tie(), others, observed.census()));
    }

    List<HunterExit> exitState() { return exits.snapshot(); }




    boolean noOpenExits(HunterDimension dimension) { return exits.open(dimension).isEmpty(); }

    void restoreExits(List<HunterExit> saved) {
        leftFronts.clear();
        known.clear();
        if (lineRun.lineActive()) lineRun.abandonLine("RESTORE");
        else lineRun.clearPlannedLine();
        crossingRun.noteCrossHeadingNode(null);
        orders.cancelDirect("restore");
        newExits.clear();
        peeks.reset();
        exits.restore(saved.stream().filter(exit -> !HunterExitRegistry.user(exit)).toList());
    }

    private HunterExitReturn.Terrain returnTerrain() {
        Set<Long> remembered = new HashSet<>();
        exits.open(session.dimension()).forEach(exit -> { remembered.addAll(exit.fragment()); remembered.addAll(exit.cells()); remembered.addAll(exit.backbone()); });
        return new HunterExitReturn.Terrain() {
            @Override public boolean known(long cell) { return remembered.contains(cell) || position.grid().wasFlown(cell); }
            @Override public boolean step(long from, long cell) {
                return !navigation.trailExclusions().forbidden(cell) && navigation.trailExclusions().allowedStep(from, cell); }
        };
    }

    HunterFrontPath.Found settle(HunterFrontPath.Found result, long here, HunterFrontTerrain terrain) {
        if (settleDepth++ == 0) {
            arrivedThisPass.clear();
            skipNoted.clear();
        }
        try { return settleOnce(result, here, terrain); }
        finally { settleDepth--; }
    }

    private HunterFrontPath.Found settleOnce(HunterFrontPath.Found result, long here, HunterFrontTerrain terrain) {
        if (result.outcome() == HunterFrontPath.Outcome.FRONT) known.frontFound();
        if (peeks.current() != null) {
            Optional<HunterExit> target = exits.byId(peeks.current().target()).filter(HunterExit::open);
            if (target.isEmpty()) {
                abortPeek("exit-unavailable");
                return HunterFrontPath.NOWHERE;
            }
            if (!within(target.get(), here)) return returnTo(result, here, terrain, "peek");
            if (!peeks.current().back()) {
                if (!finishPeek(result, target.get(), here)) return HunterFrontPath.NOWHERE;
                return returnTo(result, here, terrain, "peek");
            }
            arrive(target.get());
        }
        boolean reaching = result.outcome() == HunterFrontPath.Outcome.FRONT || result.outcome() == HunterFrontPath.Outcome.REACH;
        boolean returnKept = keepsReturn(result);
        if (result.outcome() == HunterFrontPath.Outcome.FRONT && !returnKept) lastFront = result.path().getLast();
        if (reaching && !returnKept) endFoundReturn(result);
        if (reaching || !result.others().isEmpty()) {
            Set<String> known = settings.exitsAtOnce() && reaching && returning == null
                ? exits.snapshot().stream().map(HunterExit::id).collect(java.util.stream.Collectors.toSet()) : null;
            forks.register(session.dimension(), result);
            if (known != null) exits.open(session.dimension()).stream().map(HunterExit::id).filter(id -> !known.contains(id)).forEach(newExits::add);
            closeReceived();
        }
        if (orders.forcedActive() && returning == null && departingFront == null && peeks.current() == null) {
            HunterFrontPath.Found departure = reaching && !result.path().isEmpty() ? forcedDeparture(result, here, terrain) : returnTo(result, here, terrain, "order");
            if (departure != result) return departure;
        }
        if (settings.exitsAtOnce() && reaching && returning == null && departingFront == null && !result.path().isEmpty()) {
            HunterFrontPath.Found departure = exitAtOnce(result, here, terrain);
            if (departure != result) return departure;
        }
        if (returnKept) return returnTo(result, here, terrain, "kept");
        if (result.outcome() == HunterFrontPath.Outcome.DEAD_END) return deadEnd(result, here, terrain);
        return result.outcome() == HunterFrontPath.Outcome.CLOSED ? returnTo(result, here, terrain, "closed") : result;
    }

    private HunterFrontPath.Found forcedDeparture(HunterFrontPath.Found result, long here, HunterFrontTerrain terrain) {
        orders.departFront(forks.registerFront(session.dimension(), result, here, forks.frontCells(result)));
        return returnTo(result, here, terrain, "order");
    }

    private HunterFrontPath.Found exitAtOnce(HunterFrontPath.Found result, long here, HunterFrontTerrain terrain) {
        List<Long> front = forks.frontCells(result);
        boolean other = exits.open(session.dimension()).stream().anyMatch(exit -> exit.status() == HunterExit.Status.EXPLORE && earlyExit(exit) && !exit.overlaps(front));
        if (!other) return result;
        String left = forks.registerFront(session.dimension(), result, here, front);
        if (left == null) return result;
        leftFronts.add(left);
        if (exits.open(session.dimension()).stream().noneMatch(exit -> exit.status() == HunterExit.Status.EXPLORE && earlyExit(exit))) return result;
        departingFront = left;
        try { return returnTo(result, here, terrain, "closed"); }
        finally { departingFront = null; }
    }

    private boolean earlyExit(HunterExit exit) {
        return newExits.contains(exit.id()) && !leftFronts.contains(exit.id()) && !peeks.wasPeeked(exit.id());
    }

    private boolean keepsReturn(HunterFrontPath.Found result) {
        return returning != null && (result.outcome() == HunterFrontPath.Outcome.REACH
            || result.outcome() == HunterFrontPath.Outcome.FRONT && (returning.equals(orders.requestedExit()) || sameFront(result.path().getLast()) || returnRepeated()));
    }

    private boolean returnRepeated() {
        return returning != null && returning.equals(foundFrontExit);
    }

    private void endFoundReturn(HunterFrontPath.Found result) {
        boolean frontFound = result.outcome() == HunterFrontPath.Outcome.FRONT;
        boolean returnEnded = frontFound && returning != null;
        if (returning != null) newExits.clear();
        if (returnEnded) foundFrontExit = returning;
        endReturn(frontFound ? "front-found" : "reach-found");
    }

    private boolean sameFront(long front) {
        return lastFront != NO_FRONT && HunterFrontPath.cellsApart(front, lastFront) <= HunterFrontPath.SAME_FRONT_CELLS;
    }

    private HunterFrontPath.Found deadEnd(HunterFrontPath.Found found, long here, HunterFrontTerrain terrain) {
        long end = found.path().getLast();
        if (!goalsRun.isReached(end) && HunterFrontPath.cellsApart(end, here) > marginCells() && goalsRun.reachable(found, terrain, goalsRun::unavailable)) return found;
        goalsRun.noteReached(end);
        return returnTo(new HunterFrontPath.Found(HunterFrontPath.Outcome.CLOSED, List.of(), false, found.others(), found.census()), here, terrain, "dead-end");
    }

    private HunterFrontPath.Found returnTo(HunterFrontPath.Found closed, long here, HunterFrontTerrain terrain, String cause) {
        why.begin(cause, closed.census(), settleDepth, returning != null, departingFront != null, peeks.current() != null, orders.forcedActive(), crossingOrders.active());
        String orderId = returning;
        boolean wasOrder = returning != null && returning.equals(orders.requestedExit());
        reachExit(here);
        boolean arrived = wasOrder && returning == null;
        boolean keptArrival = "kept".equals(cause) && orderId != null && !wasOrder && returning == null;
        if (returning == null) closeReached(here);
        closeReceived();
        if (returning != null && exits.byId(returning).filter(HunterExit::open).isEmpty()) endReturn("exit-closed");
        skipped.clear();
        if (departingFront != null && (peeks.current() == null || !peeks.current().back())) skipped.add(departingFront);
        why.arrival(arrived, keptArrival, returning != null);
        Optional<HunterFrontPath.Found> following = followKnown(here, terrain, cause, arrived);
        if (following.isPresent()) {
            if (arrived) runtime.log("ORDER_ARRIVAL used=known angle=" + branchAngle(following.get(), here));
            return following.get();
        }
        why.known(known.stopped());
        if (arrived && known.stopped().equals("already-followed")) orders.noteOrder(orderId, "done", "branch already followed this session");
        if (arrived) {
            boolean reaching = closed.outcome() == HunterFrontPath.Outcome.FRONT || closed.outcome() == HunterFrontPath.Outcome.REACH;
            String angle = branchAngle(closed, here);
            runtime.log("ORDER_ARRIVAL used=" + (reaching ? "front" : "fallback") + " angle=" + angle);
            if (reaching && !closed.path().isEmpty()) runtime.log("ORDER_FRONTS view=" + closed.census().view() + " angles=" + frontAngles(closed, here));
            if (reaching) return closed;
        }
        if (keptArrival && reaching(closed)) {
            runtime.log("KEPT_ARRIVAL used=" + (closed.outcome() == HunterFrontPath.Outcome.FRONT ? "front" : "reach"));
            return closed;
        }
        List<HunterExit> ahead = continuation(closed, here);
        Optional<HunterReturnPick.Pick> onward = ahead.isEmpty() ? Optional.empty() : timedPick(ahead, here);
        why.ahead(ahead.size(), onward.isPresent());
        if (onward.isEmpty() && cause.equals("closed") && known.stopped().equals("gap")) {
            long unknown = unknownAhead(here);
            why.gap(unknown);
            if (unknown > 0) {
                runtime.log("KNOWN_STOP reason=gap continued=true unknown=" + unknown);
                return HunterFrontPath.NOWHERE;
            }
        }
        boolean gliding = position.gliding();
        why.gliding(gliding);
        if (onward.isEmpty() && gliding && returnsWhileTrailContinues(cause)) {
            long trail = unflownTrailAhead(here);
            why.trail(trail);
            if (trail > 0 && !trailAheadStalled(here)) {
                if (trail != trailAheadLogged) runtime.log("TRAIL_AHEAD_CONTINUE trail=" + trail + " cause=" + cause);
                trailAheadLogged = trail;
                return HunterFrontPath.NOWHERE;
            }
        }
        trailAheadLogged = -1;
        if (onward.isPresent()) return follow(onward.get(), closed, here, terrain);
        Optional<HunterFrontPath.Found> behind = behindFront(closed, here, terrain, cause);
        return behind.isPresent() ? behind.get() : pickReturn(closed, here, terrain);
    }

    private static boolean reaching(HunterFrontPath.Found result) {
        return (result.outcome() == HunterFrontPath.Outcome.FRONT || result.outcome() == HunterFrontPath.Outcome.REACH) && !result.path().isEmpty();
    }

    private Optional<HunterFrontPath.Found> behindFront(HunterFrontPath.Found closed, long here, HunterFrontTerrain terrain, String cause) {
        boolean applies = returning == null && peeks.current() == null && !orders.forcedActive() && departingFront == null
            && ("closed".equals(cause) || "dead-end".equals(cause))
            && (closed.outcome() == HunterFrontPath.Outcome.CLOSED || closed.outcome() == HunterFrontPath.Outcome.DEAD_END);
        Optional<HunterFrontPath.Found> found = applies ? behindPlan(closed, here, terrain) : Optional.empty();
        why.behind(applies, found.isPresent());
        if (found.isEmpty()) {
            behindCell = NO_FRONT;
            return found;
        }
        long chosen = found.get().path().getLast();
        if (chosen != behindCell) {
            behindCell = chosen;
            runtime.log("BEHIND_FRONT_TAKEN depth=" + closed.others().stream().filter(other -> other.cell() == chosen).mapToInt(HunterFrontPath.Other::depth).findFirst().orElse(-1) + " path=" + found.get().path().size() + " cause=" + cause);
        }
        return found;
    }

    private Optional<HunterFrontPath.Found> behindPlan(HunterFrontPath.Found closed, long here, HunterFrontTerrain terrain) {
        HunterFrontPath.Other nearest = null;
        for (HunterFrontPath.Other other : closed.others()) {
            if ("fork".equals(other.origin()) && other.attach() == here && (nearest == null || other.depth() < nearest.depth())) nearest = other;
        }
        if (nearest == null || nearest.fragment().size() < 2) return Optional.empty();
        List<Long> path = List.copyOf(nearest.fragment().subList(1, nearest.fragment().size()));
        HunterFrontPath.Other taken = nearest;
        List<HunterFrontPath.Other> rest = closed.others().stream().filter(other -> other != taken).toList();
        HunterFrontPath.Found plan = new HunterFrontPath.Found(HunterFrontPath.Outcome.FRONT, path, false, rest, closed.census());
        return goalsRun.reachable(plan, terrain, goalsRun::unavailable) ? Optional.of(plan) : Optional.empty();
    }

    private Optional<HunterReturnPick.Pick> timedPick(List<HunterExit> targets, long here) {
        long started = System.nanoTime();
        Optional<HunterReturnPick.Pick> pick = picker.pick(targets, returning, here, returnTerrain());
        if (orders.forcedActive()) runState.noteTiming(HunterMeasurements::pick, System.nanoTime() - started);
        return pick;
    }

    private String frontAngles(HunterFrontPath.Found result, long here) {
        double tangent = position.grid().trailMap().tangent();
        double base = Double.isFinite(tangent) ? tangent : branch.acquisitionHeading();
        int radius = HunterTrailFronts.radius(position.grid(), player.viewDistance());
        List<Long> fronts = new ArrayList<>(List.of(result.path().getLast()));
        result.others().stream().map(HunterFrontPath.Other::cell).filter(cell -> HunterFrontPath.cellsApart(cell, here) <= radius).forEach(fronts::add);
        return fronts.stream().map(cell -> Math.round(Math.toDegrees(Math.abs(Math.IEEEremainder(Math.atan2(HunterCell.z(cell) - HunterCell.z(here),
            HunterCell.x(cell) - HunterCell.x(here)) - base, 2 * Math.PI))))
            + (orders.departedFront() != null && exits.byId(orders.departedFront()).filter(exit -> exit.overlaps(List.of(cell))).isPresent() ? "L" : "")).toList().toString();
    }

    private String branchAngle(HunterFrontPath.Found result, long here) {
        double tangent = position.grid().trailMap().tangent();
        if (result.path().isEmpty() || !Double.isFinite(tangent)) return "na";
        long goal = result.path().getLast();
        double heading = Math.atan2(HunterCell.z(goal) - HunterCell.z(here), HunterCell.x(goal) - HunterCell.x(here));
        return String.valueOf(Math.round(Math.toDegrees(Math.abs(Math.IEEEremainder(heading - tangent, 2 * Math.PI)))));
    }

    public Optional<HunterFrontPath.Found> followKnown(long here, HunterFrontTerrain terrain, String cause, boolean arrived) {
        if (returning != null || peeks.current() != null || orders.forcedActive() || crossingOrders.active() || !arrived && !"closed".equals(cause) && !"dead-end".equals(cause)) {
            known.clearStopped();
            return Optional.empty();
        }
        return known.plan(position.grid().trailMap(), terrain, here, HunterTrailFronts.radius(position.grid(), player.viewDistance()),
            plan -> goalsRun.reachable(plan, terrain, goalsRun::unavailable));
    }

    private List<HunterExit> continuation(HunterFrontPath.Found closed, long here) {
        if (returning != null || peeks.current() != null || orders.forcedActive()) return List.of();
        return beyond.narrow(forks.groups(closed), openExits().stream().filter(exit -> !exit.id().equals(orders.departedFront())).toList(), here,
            branchTangent(), position.grid().trailMap().followedHeading(), branch.acquisitionHeading(), midView());
    }

    private Double branchTangent() {
        Double established = position.grid().trailMap().establishedTangent();
        if (established != null) return established;
        double tangent = position.grid().trailMap().tangent();
        return Double.isFinite(tangent) ? tangent : null;
    }

    private boolean returnsWhileTrailContinues(String cause) {
        return returning == null && peeks.current() == null && !orders.forcedActive() && ("closed".equals(cause) || "dead-end".equals(cause));
    }

    private boolean trailAheadStalled(long here) {
        long now = runState.clockTick();
        if (here != stallCell) {
            stallCell = here;
            stallSince = now;
            stallLogged = false;
        }
        if (now - stallSince < TRAIL_AHEAD_STALL_TICKS) return false;
        if (!stallLogged) runtime.log("TRAIL_AHEAD_STALLED ticks=" + (now - stallSince));
        stallLogged = true;
        return true;
    }

    private long unflownTrailAhead(long here) {
        Double tangent = branchTangent();
        double base = tangent != null ? tangent : branch.acquisitionHeading();
        int radius = midView();
        long trail = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double along = dx * Math.cos(base) + dz * Math.sin(base);
                if (along <= 0 || along < Math.hypot(dx, dz) * TRAIL_AHEAD_CONE_COS) continue;
                long cell = HunterCell.key(HunterCell.x(here) + dx, HunterCell.z(here) + dz);
                if (navigation.knowledge(position.grid(), session.dimension(), cell).trail() && !position.grid().wasFlown(cell)) trail++;
            }
        }
        return trail;
    }

    private long unknownAhead(long here) {
        Double tangent = branchTangent();
        double base = tangent != null ? tangent : branch.acquisitionHeading();
        int radius = midView();
        long unknown = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * Math.cos(base) + dz * Math.sin(base) <= 0) continue;
                long cell = HunterCell.key(HunterCell.x(here) + dx, HunterCell.z(here) + dz);
                if (navigation.knowledge(position.grid(), session.dimension(), cell).open()) unknown++;
            }
        }
        return unknown;
    }

    double forwardHeading() {
        return position.grid() != null && branch.following() && !selection.active() && !lineRun.lineActive() && !crossingOrders.active()
            && returning == null && peeks.current() == null && !orders.forcedActive() && !orders.directActive()
            ? branchHeading() : Double.NaN;
    }

    private double branchHeading() {
        double tangent = position.grid().trailMap().tangent();
        return Double.isFinite(tangent) ? tangent : position.grid().trailMap().travelHeading();
    }

    private double carriedHeading() {
        Double flown = position.grid().trailMap().followedHeading();
        return flown != null ? flown : branch.acquisitionHeading();
    }

    private int midView() {
        return Math.max(1, HunterTrailFronts.radius(position.grid(), player.viewDistance()) / 2);
    }

    private HunterFrontPath.Found pickReturn(HunterFrontPath.Found closed, long here, HunterFrontTerrain terrain) {
        List<HunterExit> open = openExits();
        why.candidates(open.size());
        Optional<HunterReturnPick.Pick> pick = timedPick(open, here);
        if (pick.isPresent()) return follow(pick.get(), closed, here, terrain);
        if (peeks.current() != null) {
            abortPeek("no-path");
            return HunterFrontPath.NOWHERE;
        }
        if (returning == null) {
            if (orders.forcedActive() && exits.byId(orders.requestedExit()).filter(HunterExitRegistry::user).isPresent()) {
                orders.flyDirectToUserPoint();
                return closed;
            }
            if (orders.forcedActive()) orders.finishOrder(orders.requestedExit(), "refused", "no flown path to this point yet");
            return exhausted(closed);
        }
        skipped.add(returning);
        endReturn("no-path");
        return pickReturn(closed, here, terrain);
    }

    private HunterFrontPath.Found exhausted(HunterFrontPath.Found closed) {
        if (!closed.others().isEmpty()) runtime.log("RETURN_ALL_REFUSED open=" + exits.open(session.dimension()).size() + " far=" + closed.census().far());
        return closed;
    }

    private HunterFrontPath.Found follow(HunterReturnPick.Pick pick, HunterFrontPath.Found closed, long here, HunterFrontTerrain terrain) {
        HunterFrontPath.Found plan = new HunterFrontPath.Found(HunterFrontPath.Outcome.RETURN, pick.path(), false, List.of(), HunterFrontPath.NONE);
        if (goalsRun.reachable(plan, terrain, goalsRun::unavailable)) {
            beginReturn(pick);
            noteExitAtOnce(pick.exit());
            if (peeks.current() != null && within(pick.exit(), here)) {
                arrivedThisPass.add(pick.exit().id());
                arrive(pick.exit());
                return settle(HunterFrontPath.search(terrain, here, goalsRun.producedGoal(), branch.acquisitionHeading()), here, terrain);
            }
            return plan;
        }
        if (within(pick.exit(), here)) {
            noteExitAtOnce(pick.exit());
            arrivedThisPass.add(pick.exit().id());
            arrive(pick.exit());
            return settle(HunterFrontPath.search(terrain, here, goalsRun.producedGoal(), branch.acquisitionHeading()), here, terrain);
        }
        runtime.log("RETURN_REFUSED exit=" + pick.exit().id() + " reason=no-goal");
        if (peeks.current() != null) {
            abortPeek("no-goal");
            return HunterFrontPath.NOWHERE;
        }
        skipped.add(pick.exit().id());
        endReturn("no-goal");
        return pickReturn(closed, here, terrain);
    }

    private void noteExitAtOnce(HunterExit exit) {
        if (departingFront == null || peeks.current() != null) return;
        peeks.begin(exit.id(), departingFront, runState.clockTick());
        runtime.log("EXITS_AT_ONCE left=" + departingFront + " to=" + exit.id());
        runtime.log("PEEK_BEGIN id=" + exit.id() + " from=" + departingFront);
    }

    private boolean finishPeek(HunterFrontPath.Found result, HunterExit exit, long here) {
        if (result.outcome() != HunterFrontPath.Outcome.FRONT && result.outcome() != HunterFrontPath.Outcome.REACH
            && result.outcome() != HunterFrontPath.Outcome.DEAD_END && result.outcome() != HunterFrontPath.Outcome.CLOSED) {
            abortPeek("search-" + result.outcome().name().toLowerCase(Locale.ROOT));
            return false;
        }
        Optional<HunterExit> front = exits.byId(peeks.current().front()).filter(HunterExit::open);
        if (front.isEmpty()) {
            abortPeek("exit-unavailable");
            return false;
        }
        boolean received = exit.cells().stream().noneMatch(position::touchesUnreceived);
        if (received) exits.close(exit.id(), "peek-received");
        else {
            peeks.retainBranch(exit.id());
            exits.release(exit.id());
        }
        int discovered = forks.registerBeyond(session.dimension(), result, exit, front.get(), here);
        String kind = received && discovered == 0 ? "zone" : "branch";
        peeks.returnToFront(kind, received, discovered);
        newExits.clear();
        endReturn("peek-inspected");
        return true;
    }

    void abortPeek(String reason) {
        if (peeks.current() == null) return;
        runtime.log("PEEK_ABORT id=" + peeks.current().exit() + " reason=" + reason + " ticks=" + (runState.clockTick() - peeks.current().started()));
        peeks.clear();
        newExits.clear();
        endReturn("peek-aborted");
    }

    private boolean reservedForPeek(HunterExit exit) {
        return exit.id().equals(departingFront) || peeks.retainsBranch(exit.id())
            || peeks.current() != null && (exit.id().equals(peeks.current().exit()) || exit.id().equals(peeks.current().front()));
    }

    private void reachExit(long here) {
        if (returning == null) return;
        exits.byId(returning).filter(HunterExit::open).filter(exit -> within(exit, here)).ifPresent(this::arrive);
    }

    private boolean within(HunterExit exit, long here) {
        return exit.cells().stream().anyMatch(cell -> HunterFrontPath.cellsApart(cell, here) <= marginCells());
    }

    private void arrive(HunterExit exit) {
        if (peeks.current() != null) {
            if (!peeks.current().back()) return;
            runtime.log("PEEK_END id=" + peeks.current().exit() + " result=" + peeks.current().result() + " ticks="
                + (runState.clockTick() - peeks.current().started())
                + " received=" + peeks.current().received() + " newExits=" + peeks.current().newExits());
            peeks.clear();
            departingFront = null;
        }
        peeks.forgetBranch(exit.id());
        newExits.clear();
        exits.engage(exit.id());
        endReturn("reached");
    }

    private int marginCells() { return (int) Math.ceil(position.landingMargin() / HunterPilotCourse.CELL_BLOCKS); }

    private void closeReached(long here) {
        exits.open(session.dimension()).stream().filter(exit -> !reservedForPeek(exit)
            && !HunterExitRegistry.user(exit)).filter(exit -> exit.cells().contains(here)).map(HunterExit::id).forEach(exits::close);
    }

    private void closeReceived() {
        exits.open(session.dimension()).stream().filter(exit -> !reservedForPeek(exit)
            && !HunterExitRegistry.user(exit)).filter(exit -> exit.cells().stream().noneMatch(position::touchesUnreceived))
            .map(HunterExit::id).forEach(id -> exits.close(id, "received"));
    }

    private void noteKept(HunterExit exit) {
        exit.cells().stream().filter(position::touchesUnreceived).findFirst().ifPresent(cell -> exits.keep(exit, cell));
    }


    private List<HunterExit> openExits() {
        if (orders.forcedActive()) return exits.open(session.dimension()).stream().filter(exit -> exit.id().equals(orders.requestedExit())
            && !skipped.contains(exit.id())).toList();
        return exits.open(session.dimension()).stream().filter(exit -> !skipped.contains(exit.id()) && !HunterExitRegistry.user(exit))
            .filter(exit -> !arrivedThisPass(exit))
            .filter(exit -> peeks.current() != null ? exit.id().equals(peeks.current().target()) : departingFront == null || earlyExit(exit)).toList();
    }

    private boolean arrivedThisPass(HunterExit exit) {
        if (!arrivedThisPass.contains(exit.id())) return false;
        if (skipNoted.add(exit.id())) runtime.log("EXIT_ARRIVED_SKIP exit=" + exit.id());
        return true;
    }

    private void beginReturn(HunterReturnPick.Pick pick) {
        HunterExit exit = pick.exit();
        if (exit.id().equals(returning)) return;
        returning = exit.id();
        orders.leaveFront(exit.id());
        runtime.log(why.text());
        runtime.log("RETURN_BEGIN exit=" + exit.id() + " attach=" + HunterExitRegistry.text(exit.attach()) + " path=" + pick.path().size()
            + " reason=" + (exit.id().equals(orders.requestedExit()) ? "order" : why.cause()) + " heading="
                + HunterContinueBeyond.degrees(HunterPilotCourse.cellOf(position.point()), pick.path(), midView(), carriedHeading())
            + " near=" + why.census().view() + " far=" + why.census().far());
        noteKept(exit);
    }

    public void endReturn(String reason) {
        if (returning == null) return;
        runtime.log("RETURN_END exit=" + returning + " reason=" + reason);
        if (returning.equals(orders.requestedExit())) orders.finishOrder(returning, "reached".equals(reason) || "exit-closed".equals(reason) ? "done" : "refused", reason);
        returning = null;
    }

    private final HunterPilotOrders orders;
    private final HunterPilotCrossingOrders crossingOrders;


    public HunterExitRegistry registry() {
        return exits;
    }

    public HunterKnownFollow known() {
        return known;
    }

    HunterPilotOrders orders() {
        return orders;
    }

    public String returning() {
        return returning;
    }

    boolean peeking() {
        return peeks.current() != null;
    }

    void clearNewExits() {
        newExits.clear();
    }


    HunterPilotExits(HunterPilotPosition position, HunterPilotGoals goalsRun, HunterExitRegistry exits,
                     HunterForkExits forks, HunterRouteRuntime runtime, HunterRouteSession session, HunterNavigation navigation,
                     HunterLineRun lineRun, HunterPlayerView player, HunterBranchRun branch, HunterSelectionRun selection,
                     HunterSettings settings, HunterRunState runState, HunterCrossingRun crossingRun, HunterPilot pilot,
                     HunterAcquisition acquisition, HunterBranchRequests requests, HunterSearchSlots search,
                     HunterSkipMemory skipMemory, HunterPassageZones passageZones) {
        this.position = position;
        this.goalsRun = goalsRun;
        this.exits = exits;
        this.runtime = runtime;
        this.session = session;
        this.navigation = navigation;
        this.lineRun = lineRun;
        this.player = player;
        this.branch = branch;
        this.selection = selection;
        this.settings = settings;
        this.runState = runState;
        this.crossingRun = crossingRun;
        this.pilot = pilot;
        this.acquisition = acquisition;
        this.requests = requests;
        this.search = search;
        this.skipMemory = skipMemory;
        this.passageZones = passageZones;
        exits.planning(() -> pilot.guidedFlight() || lineRun.lineActive(), () -> HunterMapOrders.go(runtime.world().server(),
            "exit limit reached: new exits not kept", false));
        this.forks = forks;
        picker = new HunterReturnPick(message -> runtime.log(message));
        beyond = new HunterContinueBeyond(message -> runtime.log(message));
        known = new HunterKnownFollow(message -> runtime.log(message));
        orders = new HunterPilotOrders(position, this, runtime, session, navigation, acquisition, selection, requests, lineRun,
            branch, player, search, settings, skipMemory, crossingRun, passageZones);
        crossingOrders = orders.crossings();
    }

}
