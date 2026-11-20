package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterMeasurements;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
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
import com.hunterbuddy.behavior.hunter.trail.exits.HunterLineTrails;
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
    private static final long NO_FRONT = Long.MIN_VALUE;

    private final HunterExitRegistry exits;

    private final HunterForkExits forks;

    private final HunterLineTrails lineTrails;

    private final HunterReturnPick picker;

    private final HunterContinueBeyond beyond;

    private final HunterKnownFollow known;

    private String returning;

    private String departingFront;

    private final Set<String> leftFronts = new HashSet<>();

    private final Set<String> newExits = new HashSet<>();

    private final Set<String> peekedExits = new HashSet<>();

    private final Set<String> peekBranches = new HashSet<>();

    private Peek peek;

    private long lastFront = NO_FRONT;

    private String foundFrontExit;

    private final Set<String> skipped = new HashSet<>();

    private String returnCause = "closed";

    private HunterFrontPath.Census returnCensus = HunterFrontPath.NONE;

    private record Peek(String exit, String front, long started, String result, boolean received, int newExits) {
        boolean back() { return result != null; }
        String target() { return back() ? front : exit; }
        Peek returnToFront(String kind, boolean loaded, int discovered) { return new Peek(exit, front, started, kind, loaded, discovered); }
    }

    boolean activityReturning() { return returning != null; }

    List<Long> returnPath() { return returning == null || goalsRun.frontPlan().outcome() != HunterFrontPath.Outcome.RETURN ? List.of() : List.copyOf(goalsRun.frontPlan().path()); }

    int exitsCreated() { return exits.created(); }

    int exitsForgotten() { return exits.forgottenOldest(); }

    int exitsOpen() { return exits.open(); }

    void observeSelectionExits() {
        position.refreshGrid();
        if (position.grid() == null) return;
        route.navigation().fronts().refresh(position.grid(), HunterCell.key(route.navigation().x(), route.navigation().z()), HunterTrailFronts.radius(position.grid(), route.player().viewDistance()));
        HunterFrontPath.Found observed = HunterFrontPath.search(new HunterFrontTerrain(route, position.grid()), HunterCell.key(route.navigation().x(), route.navigation().z()), null, route.branch().heading());
        List<HunterFrontPath.Other> others = new ArrayList<>(observed.others().stream().filter(other -> !route.selection().contains(other.cell())).toList());
        if (!observed.path().isEmpty() && !route.selection().contains(observed.path().getLast())) {
            long attach = observed.path().getFirst();
            others.add(new HunterFrontPath.Other(observed.path().getLast(), attach, observed.path().size(), observed.path(), List.of(attach), "fork"));
        }
        forks.register(route.session().dimension(), new HunterFrontPath.Found(observed.outcome(), List.of(), observed.tie(), others, observed.census()));
    }

    List<HunterExit> exitState() { return exits.snapshot(); }

    void beginLineTrails() { lineTrails.begin(HunterCell.key(route.navigation().x(), route.navigation().z())); }

    int lineTrailsSeen() { return lineTrails.count(); }

    void observeLineTrails() {
        if (!route.lineRun().lineActive() || route.runtime().world().dimension() != route.session().dimension()) return;
        position.refreshGrid();
        if (position.grid() == null || route.lineRun().lineCells().size() < 2) return;
        long started = System.nanoTime();
        try {
            lineTrails.observe(position.grid(), route.session().dimension(), route.lineRun().lineCells(), route.lineRun().lineCells().get(Math.clamp(route.lineRun().lineIndex(), 0, route.lineRun().lineCells().size() - 1)),
                HunterCell.key(route.navigation().x(), route.navigation().z()), HunterTrailFronts.radius(position.grid(), route.player().viewDistance()), route.settings().decimal("crossing-angle"));
        } finally {
            route.noteTiming(HunterMeasurements::lineTrails, System.nanoTime() - started);
        }
    }

    boolean noOpenExits(HunterDimension dimension) { return exits.open(dimension).isEmpty(); }

    void restoreExits(List<HunterExit> saved) {
        leftFronts.clear();
        known.clear();
        if (route.lineRun().lineActive()) route.lineRun().abandonLine("RESTORE");
        else route.lineRun().clearPlannedLine();
        route.crossingRun().noteCrossHeadingNode(null);
        orders.clearClick("restore");
        newExits.clear();
        peekedExits.clear();
        peekBranches.clear();
        peek = null;
        exits.restore(saved.stream().filter(exit -> !HunterExitRegistry.user(exit)).toList());
    }

    private HunterExitReturn.Terrain returnTerrain() {
        Set<Long> remembered = new HashSet<>();
        exits.open(route.session().dimension()).forEach(exit -> { remembered.addAll(exit.fragment()); remembered.addAll(exit.cells()); remembered.addAll(exit.backbone()); });
        return new HunterExitReturn.Terrain() {
            @Override public boolean known(long cell) { return remembered.contains(cell) || position.grid().wasFlown(cell); }
            @Override public boolean step(long from, long cell) { return !route.navigation().trailExclusions().forbidden(cell) && route.navigation().trailExclusions().allowedStep(from, cell); }
        };
    }

    HunterFrontPath.Found settle(HunterFrontPath.Found result, long here, HunterFrontTerrain terrain) {
        if (result.outcome() == HunterFrontPath.Outcome.FRONT) known.frontFound();
        if (peek != null) {
            Optional<HunterExit> target = exits.byId(peek.target()).filter(HunterExit::open);
            if (target.isEmpty()) {
                abortPeek("exit-unavailable");
                return HunterFrontPath.NOWHERE;
            }
            if (!within(target.get(), here)) return returnTo(result, here, terrain, "peek");
            if (!peek.back()) {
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
            Set<String> known = route.settings().exitsAtOnce() && reaching && returning == null
                ? exits.snapshot().stream().map(HunterExit::id).collect(java.util.stream.Collectors.toSet()) : null;
            forks.register(route.session().dimension(), result);
            if (known != null) exits.open(route.session().dimension()).stream().map(HunterExit::id).filter(id -> !known.contains(id)).forEach(newExits::add);
            closeReceived();
        }
        if (orders.forcedActive() && returning == null && departingFront == null && peek == null) {
            HunterFrontPath.Found departure = reaching && !result.path().isEmpty() ? forcedDeparture(result, here, terrain) : returnTo(result, here, terrain, "order");
            if (departure != result) return departure;
        }
        if (route.settings().exitsAtOnce() && reaching && returning == null && departingFront == null && !result.path().isEmpty()) {
            HunterFrontPath.Found departure = exitAtOnce(result, here, terrain);
            if (departure != result) return departure;
        }
        if (returnKept) return returnTo(result, here, terrain, "kept");
        if (result.outcome() == HunterFrontPath.Outcome.DEAD_END) return deadEnd(result, here, terrain);
        return result.outcome() == HunterFrontPath.Outcome.CLOSED ? returnTo(result, here, terrain, "closed") : result;
    }

    private HunterFrontPath.Found forcedDeparture(HunterFrontPath.Found result, long here, HunterFrontTerrain terrain) {
        orders.departFront(forks.registerFront(route.session().dimension(), result, here, forks.frontCells(result)));
        return returnTo(result, here, terrain, "order");
    }

    private HunterFrontPath.Found exitAtOnce(HunterFrontPath.Found result, long here, HunterFrontTerrain terrain) {
        List<Long> front = forks.frontCells(result);
        boolean other = exits.open(route.session().dimension()).stream().anyMatch(exit -> exit.status() == HunterExit.Status.EXPLORE && earlyExit(exit) && !exit.overlaps(front));
        if (!other) return result;
        String left = forks.registerFront(route.session().dimension(), result, here, front);
        if (left == null) return result;
        leftFronts.add(left);
        if (exits.open(route.session().dimension()).stream().noneMatch(exit -> exit.status() == HunterExit.Status.EXPLORE && earlyExit(exit))) return result;
        departingFront = left;
        try { return returnTo(result, here, terrain, "closed"); }
        finally { departingFront = null; }
    }

    private boolean earlyExit(HunterExit exit) {
        return newExits.contains(exit.id()) && !leftFronts.contains(exit.id()) && !peekedExits.contains(exit.id());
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
        returnCause = cause;
        returnCensus = closed.census();
        String orderId = returning;
        boolean wasOrder = returning != null && returning.equals(orders.requestedExit());
        reachExit(here);
        boolean arrived = wasOrder && returning == null;
        if (returning == null) closeReached(here);
        closeReceived();
        if (returning != null && exits.byId(returning).filter(HunterExit::open).isEmpty()) endReturn("exit-closed");
        skipped.clear();
        if (departingFront != null && (peek == null || !peek.back())) skipped.add(departingFront);
        Optional<HunterFrontPath.Found> following = followKnown(here, terrain, cause, arrived);
        if (following.isPresent()) {
            if (arrived) route.runtime().log("ORDER_ARRIVAL used=known angle=" + branchAngle(following.get(), here));
            return following.get();
        }
        if (arrived && known.stopped().equals("already-followed")) orders.noteOrder(orderId, "done", "branch already followed this session");
        if (arrived) {
            boolean reaching = closed.outcome() == HunterFrontPath.Outcome.FRONT || closed.outcome() == HunterFrontPath.Outcome.REACH;
            String angle = branchAngle(closed, here);
            route.runtime().log("ORDER_ARRIVAL used=" + (reaching ? "front" : "fallback") + " angle=" + angle);
            if (reaching && !closed.path().isEmpty()) route.runtime().log("ORDER_FRONTS view=" + closed.census().view() + " angles=" + frontAngles(closed, here));
            if (reaching) return closed;
        }
        List<HunterExit> ahead = continuation(closed, here);
        Optional<HunterReturnPick.Pick> onward = ahead.isEmpty() ? Optional.empty() : timedPick(ahead, here);
        return onward.isPresent() ? follow(onward.get(), closed, here, terrain) : pickReturn(closed, here, terrain);
    }

    private Optional<HunterReturnPick.Pick> timedPick(List<HunterExit> targets, long here) {
        long started = System.nanoTime();
        Optional<HunterReturnPick.Pick> pick = picker.pick(targets, returning, here, returnTerrain());
        if (orders.forcedActive()) route.noteTiming(HunterMeasurements::pick, System.nanoTime() - started);
        return pick;
    }

    private String frontAngles(HunterFrontPath.Found result, long here) {
        double tangent = position.grid().trailMap().tangent();
        double base = Double.isFinite(tangent) ? tangent : route.acquisition().acquisitionHeading();
        int radius = HunterTrailFronts.radius(position.grid(), route.player().viewDistance());
        List<Long> fronts = new ArrayList<>(List.of(result.path().getLast()));
        result.others().stream().map(HunterFrontPath.Other::cell).filter(cell -> HunterFrontPath.cellsApart(cell, here) <= radius).forEach(fronts::add);
        return fronts.stream().map(cell -> Math.round(Math.toDegrees(Math.abs(Math.IEEEremainder(Math.atan2(HunterCell.z(cell) - HunterCell.z(here), HunterCell.x(cell) - HunterCell.x(here)) - base, 2 * Math.PI))))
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
        if (returning != null || peek != null || orders.forcedActive() || crossingOrders.active() || !arrived && !"closed".equals(cause) && !"dead-end".equals(cause)) {
            known.clearStopped();
            return Optional.empty();
        }
        return known.plan(position.grid().trailMap(), terrain, here, HunterTrailFronts.radius(position.grid(), route.player().viewDistance()), plan -> goalsRun.reachable(plan, terrain, goalsRun::unavailable));
    }

    private List<HunterExit> continuation(HunterFrontPath.Found closed, long here) {
        if (returning != null || peek != null || orders.forcedActive()) return List.of();
        return beyond.narrow(forks.groups(closed), openExits().stream().filter(exit -> !exit.id().equals(orders.departedFront())).toList(), here, position.grid().trailMap().establishedTangent(), position.grid().trailMap().followedHeading(), route.acquisition().acquisitionHeading(), midView());
    }

    double forwardHeading() {
        return position.grid() != null && route.branch().following() && !route.selection().active() && !route.lineRun().lineActive() && !crossingOrders.active()
            && returning == null && peek == null && !orders.forcedActive() && !orders.exploringClick()
            ? position.grid().trailMap().travelHeading() : Double.NaN;
    }

    private double carriedHeading() {
        Double flown = position.grid().trailMap().followedHeading();
        return flown != null ? flown : route.acquisition().acquisitionHeading();
    }

    private int midView() {
        return Math.max(1, HunterTrailFronts.radius(position.grid(), route.player().viewDistance()) / 2);
    }

    private HunterFrontPath.Found pickReturn(HunterFrontPath.Found closed, long here, HunterFrontTerrain terrain) {
        Optional<HunterReturnPick.Pick> pick = timedPick(openExits(), here);
        if (pick.isPresent()) return follow(pick.get(), closed, here, terrain);
        if (peek != null) {
            abortPeek("no-path");
            return HunterFrontPath.NOWHERE;
        }
        if (returning == null) {
            if (orders.forcedActive() && exits.byId(orders.requestedExit()).filter(HunterExitRegistry::user).isPresent()) {
                String order = orders.requestedExit();
                long click = exits.byId(order).orElseThrow().attach();
                orders.dropOrder(order);
                orders.exploreToward(order, click, "no flown path to this point yet");
                return orders.requestedExit() != null ? pickReturn(closed, here, terrain) : exhausted(closed);
            }
            if (orders.forcedActive()) orders.finishOrder(orders.requestedExit(), "refused", "no flown path to this point yet");
            return exhausted(closed);
        }
        skipped.add(returning);
        endReturn("no-path");
        return pickReturn(closed, here, terrain);
    }

    private HunterFrontPath.Found exhausted(HunterFrontPath.Found closed) {
        if (!closed.others().isEmpty()) route.runtime().log("RETURN_ALL_REFUSED open=" + exits.open(route.session().dimension()).size() + " far=" + closed.census().far());
        return closed;
    }

    private HunterFrontPath.Found follow(HunterReturnPick.Pick pick, HunterFrontPath.Found closed, long here, HunterFrontTerrain terrain) {
        HunterFrontPath.Found plan = new HunterFrontPath.Found(HunterFrontPath.Outcome.RETURN, pick.path(), false, List.of(), HunterFrontPath.NONE);
        if (goalsRun.reachable(plan, terrain, goalsRun::unavailable)) {
            beginReturn(pick);
            noteExitAtOnce(pick.exit());
            if (peek != null && within(pick.exit(), here)) {
                arrive(pick.exit());
                return settle(HunterFrontPath.search(terrain, here, goalsRun.producedGoal(), route.acquisition().acquisitionHeading()), here, terrain);
            }
            return plan;
        }
        if (within(pick.exit(), here)) {
            noteExitAtOnce(pick.exit());
            arrive(pick.exit());
            return settle(HunterFrontPath.search(terrain, here, goalsRun.producedGoal(), route.acquisition().acquisitionHeading()), here, terrain);
        }
        route.runtime().log("RETURN_REFUSED exit=" + pick.exit().id() + " reason=no-goal");
        if (peek != null) {
            abortPeek("no-goal");
            return HunterFrontPath.NOWHERE;
        }
        skipped.add(pick.exit().id());
        endReturn("no-goal");
        return pickReturn(closed, here, terrain);
    }

    private void noteExitAtOnce(HunterExit exit) {
        if (departingFront == null || peek != null) return;
        peek = new Peek(exit.id(), departingFront, route.runState().clockTick(), null, false, 0);
        peekedExits.add(exit.id());
        route.runtime().log("EXITS_AT_ONCE left=" + departingFront + " to=" + exit.id());
        route.runtime().log("PEEK_BEGIN id=" + exit.id() + " from=" + departingFront);
    }

    private boolean finishPeek(HunterFrontPath.Found result, HunterExit exit, long here) {
        if (result.outcome() != HunterFrontPath.Outcome.FRONT && result.outcome() != HunterFrontPath.Outcome.REACH
            && result.outcome() != HunterFrontPath.Outcome.DEAD_END && result.outcome() != HunterFrontPath.Outcome.CLOSED) {
            abortPeek("search-" + result.outcome().name().toLowerCase(Locale.ROOT));
            return false;
        }
        Optional<HunterExit> front = exits.byId(peek.front()).filter(HunterExit::open);
        if (front.isEmpty()) {
            abortPeek("exit-unavailable");
            return false;
        }
        boolean received = exit.cells().stream().noneMatch(this::touchesUnreceived);
        if (received) exits.close(exit.id(), "peek-received");
        else {
            peekBranches.add(exit.id());
            exits.release(exit.id());
        }
        int discovered = forks.registerBeyond(route.session().dimension(), result, exit, front.get(), here);
        String kind = received && discovered == 0 ? "zone" : "branch";
        peek = peek.returnToFront(kind, received, discovered);
        newExits.clear();
        endReturn("peek-inspected");
        return true;
    }

    void abortPeek(String reason) {
        if (peek == null) return;
        route.runtime().log("PEEK_ABORT id=" + peek.exit() + " reason=" + reason + " ticks=" + (route.runState().clockTick() - peek.started()));
        peek = null;
        newExits.clear();
        endReturn("peek-aborted");
    }

    private boolean reservedForPeek(HunterExit exit) {
        return exit.id().equals(departingFront) || peekBranches.contains(exit.id())
            || peek != null && (exit.id().equals(peek.exit()) || exit.id().equals(peek.front()));
    }

    private void reachExit(long here) {
        if (returning == null) return;
        exits.byId(returning).filter(HunterExit::open).filter(exit -> within(exit, here)).ifPresent(this::arrive);
    }

    private boolean within(HunterExit exit, long here) {
        return exit.cells().stream().anyMatch(cell -> HunterFrontPath.cellsApart(cell, here) <= marginCells());
    }

    private void arrive(HunterExit exit) {
        if (peek != null) {
            if (!peek.back()) return;
            route.runtime().log("PEEK_END id=" + peek.exit() + " result=" + peek.result() + " ticks=" + (route.runState().clockTick() - peek.started())
                + " received=" + peek.received() + " newExits=" + peek.newExits());
            peek = null;
            departingFront = null;
        }
        peekBranches.remove(exit.id());
        newExits.clear();
        exits.engage(exit.id());
        endReturn("reached");
    }

    private int marginCells() { return (int) Math.ceil(position.landingMargin() / HunterPilotCourse.CELL_BLOCKS); }

    private void closeReached(long here) {
        exits.open(route.session().dimension()).stream().filter(exit -> !reservedForPeek(exit) && !HunterExitRegistry.user(exit)).filter(exit -> exit.cells().contains(here)).map(HunterExit::id).forEach(exits::close);
    }

    private void closeReceived() {
        exits.open(route.session().dimension()).stream().filter(exit -> !reservedForPeek(exit) && !HunterExitRegistry.user(exit)).filter(exit -> exit.cells().stream().noneMatch(this::touchesUnreceived))
            .map(HunterExit::id).forEach(id -> exits.close(id, "received"));
    }

    private void noteKept(HunterExit exit) {
        exit.cells().stream().filter(this::touchesUnreceived).findFirst().ifPresent(cell -> exits.keep(exit, cell));
    }

    private boolean touchesUnreceived(long cell) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (!position.grid().wasReceived(HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz))) return true;
        }
        return false;
    }

    private List<HunterExit> openExits() {
        if (orders.forcedActive()) return exits.open(route.session().dimension()).stream().filter(exit -> exit.id().equals(orders.requestedExit()) && !skipped.contains(exit.id())).toList();
        return exits.open(route.session().dimension()).stream().filter(exit -> !skipped.contains(exit.id()) && !HunterExitRegistry.user(exit))
            .filter(exit -> peek != null ? exit.id().equals(peek.target()) : departingFront == null || earlyExit(exit)).toList();
    }

    private void beginReturn(HunterReturnPick.Pick pick) {
        HunterExit exit = pick.exit();
        if (exit.id().equals(returning)) return;
        returning = exit.id();
        orders.leaveFront(exit.id());
        route.runtime().log("RETURN_BEGIN exit=" + exit.id() + " attach=" + HunterExitRegistry.text(exit.attach()) + " path=" + pick.path().size()
            + " reason=" + (exit.id().equals(orders.requestedExit()) ? "order" : returnCause) + " heading=" + HunterContinueBeyond.degrees(HunterPilotCourse.cellOf(position.point()), pick.path(), midView(), carriedHeading())
            + " near=" + returnCensus.view() + " far=" + returnCensus.far());
        noteKept(exit);
    }

    public void endReturn(String reason) {
        if (returning == null) return;
        route.runtime().log("RETURN_END exit=" + returning + " reason=" + reason);
        if (returning.equals(orders.requestedExit())) orders.finishOrder(returning, "reached".equals(reason) || "exit-closed".equals(reason) ? "done" : "refused", reason);
        returning = null;
    }

    private final HunterRoute route;
    private final HunterPilotPosition position;
    private final HunterPilotGoals goalsRun;
    private final HunterPilotOrders orders;
    private final HunterPilotCrossingOrders crossingOrders;

    HunterPilotExits(HunterRoute route, HunterPilotPosition position, HunterPilotGoals goalsRun) {
        this.route = route;
        this.position = position;
        this.goalsRun = goalsRun;
        exits = new HunterExitRegistry(message -> route.runtime().log(message), cell -> !touchesUnreceived(cell));
        exits.planning(() -> route.selection().active() || route.lineRun().lineActive(), () -> HunterMapOrders.go(route.runtime().world().server(), "exit limit reached: new exits not kept", false));
        forks = new HunterForkExits(exits, message -> route.runtime().log(message), line -> route.navigation().trailExclusions().towardHighway(line));
        lineTrails = new HunterLineTrails(exits, forks, message -> route.runtime().log(message),
            line -> route.navigation().trailExclusions().permitted(line).size() == line.size());
        picker = new HunterReturnPick(message -> route.runtime().log(message));
        beyond = new HunterContinueBeyond(message -> route.runtime().log(message));
        known = new HunterKnownFollow(message -> route.runtime().log(message));
        orders = new HunterPilotOrders(route, position, goalsRun, this);
        crossingOrders = orders.crossings();
    }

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
        return peek != null;
    }

    void clearNewExits() {
        newExits.clear();
    }

}
