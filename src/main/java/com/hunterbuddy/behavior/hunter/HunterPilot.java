package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.util.math.BlockPos;

final class HunterPilot {
    static final int FLIGHT_FAILURES_PER_GOAL = 3;
    private static final int CELL_BLOCKS = 16;
    private static final int LOOKAHEAD_CELLS = 256;
    private static final int PROJECTION_WINDOW_CELLS = 4;
    private static final int MATCHED_AHEAD_CELLS = 6;
    private static final double CURSOR_EPSILON = .001;
    private static final long NO_FRONT = Long.MIN_VALUE;
    private final HunterRoute route;
    private final HunterCourseSearch search = new HunterCourseSearch();
    private final HunterPilotDiagnostics diagnostics;
    private final List<String> searchRefusals = new ArrayList<>();
    private final Map<String, Set<Long>> refused = new HashMap<>();
    private final Map<String, Set<Long>> reached = new HashMap<>();
    private final Map<String, Map<Long, Integer>> failures = new HashMap<>();
    private final Map<Long, HunterCellKnowledge> knowledge = new HashMap<>();
    private String branch;
    private String memory;
    private HunterGrid grid;
    private HunterGroundPoint player;
    private double margin;
    private int radius;
    private List<Long> line = List.of();
    private double playerCursor;
    private Long followCandidate;
    private BlockPos destination;
    private boolean flewToDestination;
    private boolean failedGoal;
    private boolean perceptionPending = true;
    private long stableSince = -1;
    private long stableRevision = -1;
    private Long stableEnd;
    private HunterGroundPoint stablePlayer;
    private long waitSince = -1;
    private long waitSeenAt = -1;
    private long waitRevision = -1;
    private Long waitEnd;
    private HunterGroundPoint waitPlayer;
    private boolean grounded;
    private boolean relaunchPending;
    private boolean failedEnded;
    private boolean endConfirmed;
    private boolean mapLost;
    private long evaluatedAt = Long.MIN_VALUE;
    private long relocationAt = Long.MIN_VALUE;
    private boolean relocation;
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

    private record Peek(String exit, String front, long started, String result, boolean received, int newExits) {
        boolean back() { return result != null; }
        String target() { return back() ? front : exit; }
        Peek returnToFront(String kind, boolean loaded, int discovered) { return new Peek(exit, front, started, kind, loaded, discovered); }
    }
    private long lastFront = NO_FRONT;
    private String foundFrontExit;
    private final HunterFrontGoal goals = new HunterFrontGoal();
    private HunterFrontPath.Found found = HunterFrontPath.NOWHERE;
    private HunterFrontPath.Found searched = HunterFrontPath.NOWHERE;
    private HunterFrontGoal.Goal goal;
    private HunterFrontGoal.Goal produced;
    private long foundRevision = -1;
    private long foundCell;
    private boolean holdLogged;
    private String decided = "";
    private String refusals = "";
    private final Set<String> skipped = new HashSet<>();

    HunterPilot(HunterRoute route) {
        this.route = route;
        diagnostics = new HunterPilotDiagnostics(route);
        exits = new HunterExitRegistry(message -> route.runtime.log(message), cell -> !touchesUnreceived(cell));
        exits.planning(() -> route.selection.active() || route.lineActive(), () -> HunterMapOrders.go(route.runtime.world().server(), "exit limit reached: new exits not kept", false));
        forks = new HunterForkExits(exits, message -> route.runtime.log(message), line -> route.trailExclusions().towardHighway(line));
        lineTrails = new HunterLineTrails(exits, forks, message -> route.runtime.log(message),
            line -> route.trailExclusions().permitted(line).size() == line.size());
        picker = new HunterReturnPick(message -> route.runtime.log(message));
        beyond = new HunterContinueBeyond(message -> route.runtime.log(message));
        known = new HunterKnownFollow(message -> route.runtime.log(message));
    }

    boolean endConfirmed() { return endConfirmed; }
    HunterActivity.Target activityTarget() {
        return destination != null ? HunterActivity.Target.block(destination, "trail")
            : goal == null ? null : HunterActivity.Target.cell(goal.target(), "trail");
    }
    boolean activityReturning() { return returning != null; }
    String activityReason() {
        if (route.selection.active()) return "Following selection " + Math.min(route.selection.plan().index() + 1, route.selection.plan().steps().size()) + "/" + route.selection.plan().steps().size();
        if (returning != null) return "The current trail has no open front";
        if (goal == null) return "Waiting for a usable trail goal";
        return switch (found.outcome()) {
            case FRONT -> "Unvisited trail ahead";
            case REACH -> "Continuing to the known trail edge";
            case RETURN -> "Returning to an open exit";
            case DEAD_END -> "Checking the trail end";
            case CLOSED -> "The known trail is finished";
            default -> "Waiting for trail data";
        };
    }

    List<Long> returnPath() { return returning == null || found.outcome() != HunterFrontPath.Outcome.RETURN ? List.of() : List.copyOf(found.path()); }
    boolean endMode() {
        if (route.selection.active()) return !route.selection.following();
        return !route.following() || endConfirmed || route.returningToAnchor() || route.frontierChosen() || route.returnToTrailDue()
            || relocationDue();
    }

    private boolean relocationDue() {
        if (relocationAt != route.clockTick) {
            relocationAt = route.clockTick;
            relocation = route.crossingDueNow() || route.inspectionPending() || route.requestDue();
        }
        return relocation;
    }

    void evaluate(Sensors sensors) {
        if (evaluatedAt == route.clockTick) return;
        if (evaluatedAt < route.clockTick - 1) stableSince = route.clockTick;
        evaluatedAt = route.clockTick;
        applyMapOrders();
        searchRefusals.clear();
        rememberRejection();
        goal = null;
        found = HunterFrontPath.NOWHERE;
        if (route.selection.active()) prepareFlightFacts(sensors);
        else if (prepareBranch()) evaluateCourse(sensors);
        diagnose();
    }

    private void applyMapOrders() {
        String server = route.runtime.world().server();
        boolean waiting = route.deferOrders();
        if (!waiting) waitingNoted.clear();
        List<HunterMapOrders.Order> held = new ArrayList<>();
        for (HunterMapOrders.Order order : HunterMapOrders.drain(server)) {
            if (order.selection()) { held.add(order); continue; }
            if (order.kind() == HunterMapOrders.Kind.FORGET_POINT || order.kind() == HunterMapOrders.Kind.FORGET_VISIBLE) { forget(server, order); continue; }
            if (route.selection.active()) { held.add(order); continue; }
            if (waiting && order.kind() != HunterMapOrders.Kind.CANCEL) {
                held.add(order);
                noteWaiting(server, order);
                continue;
            }
            switch (order.kind()) {
                case GO_POINT -> {
                    if (resumedForOrder(order.exits().getFirst())) goOrder(order.exits().getFirst());
                }
                case GO_CELL -> {
                    if (resumedForOrder(order.dimension() + ":cell:" + HunterExitRegistry.text(order.cell()))) goCell(order.dimension(), order.cell(), order.exits().isEmpty() ? null : order.exits().getFirst());
                }
                case CROSS_PORTAL -> crossOrder(order);
                case CROSS_CELL -> {
                    if (resumedForOrder(order.dimension() + ":cross-cell:" + HunterExitRegistry.text(order.cell()), true)) crossCellOrder(order);
                }
                case CANCEL -> {
                    route.cancelLine();
                    clearClick("cancel");
                    cancelOrder();
                    cancelCrossingByUser();
                }
                default -> forget(server, order);
            }
        }
        HunterMapOrders.requeue(server, held);
        orderHeld = !held.isEmpty();
        driveOrder();
    }

    private void noteWaiting(String server, HunterMapOrders.Order order) {
        if (!waitingNoted.add(order)) return;
        String label = order.kind() == HunterMapOrders.Kind.CROSS_PORTAL ? "cross portal" : order.kind() == HunterMapOrders.Kind.CROSS_CELL ? "cross here" : order.kind() == HunterMapOrders.Kind.GO_POINT || order.kind() == HunterMapOrders.Kind.GO_CELL ? "go to point" : null;
        if (label == null) return;
        route.runtime.log("MAP_ORDER kind=" + order.kind().label + " state=waiting reason=not following a trail yet");
        HunterMapOrders.go(server, label + ": waiting: not following a trail yet", true);
    }

    private void forget(String server, HunterMapOrders.Order order) {
        int forgotten = 0;
        for (String id : order.exits()) {
            if (exits.byId(id).filter(HunterExit::open).isEmpty()) continue;
            exits.forget(id);
            forgotten++;
        }
        HunterMapOrders.applied(server, forgotten);
        route.runtime.log("MAP_ORDER kind=" + order.kind().label + " points=" + forgotten);
    }

    private boolean resumedForOrder(String id) { return resumedForOrder(id, false); }

    private boolean resumedForOrder(String id, boolean cross) {
        if (route.lineActive()) {
            refuseOrder(id, "busy: flying the crossing line", cross);
            return false;
        }
        if (cross || route.following()) return true;
        boolean parked = route.requestParked();
        if (parked && route.resumeFollowing()) return true;
        refuseOrder(id, !route.acquired ? "not following a trail yet" : parked ? "no trail to resume from" : route.frontierChosen() ? "busy: transit to a frontier" : route.returningToAnchor() ? "busy: anchor return" : "busy: not following a trail", cross);
        return false;
    }

    private void refuseOrder(String id, String reason, boolean cross) {
        if (!cross) {
            refuseClick(id, reason);
            return;
        }
        crossText = "cross here";
        noteCrossing(id, "refused", reason);
    }

    private void goCell(HunterDimension dimension, long cell, String branch) {
        String id = dimension + ":cell:" + HunterExitRegistry.text(cell);
        String refusal = dimension != route.dimension() ? "other-dimension" : route.trailExclusions().forbidden(cell) ? "toward-highway" : null;
        if (refusal != null) refuseClick(id, refusal);
        else if (!route.trailCell(cell)) exploreToward(id, cell);
        else {
            String user = exits.registerUser(dimension, cell);
            clearClick("replaced");
            replaceOrder(user);
            cancelCrossing();
            forced = user;
            forcedBranch = branch;
        }
    }

    private void exploreToward(String id, long click) {
        exploreToward(id, click, null);
    }

    private void exploreToward(String id, long click, String earlierRefusal) {
        long here = cellOf(player);
        HunterExit best = null;
        for (HunterExit exit : exits.open(route.dimension())) {
            if (exit.status() != HunterExit.Status.EXPLORE || HunterExitRegistry.user(exit)) continue;
            int gap = HunterFrontPath.cellsApart(exit.attach(), click);
            if (best == null || gap < HunterFrontPath.cellsApart(best.attach(), click)
                || gap == HunterFrontPath.cellsApart(best.attach(), click) && HunterFrontPath.cellsApart(exit.attach(), here) < HunterFrontPath.cellsApart(best.attach(), here)) best = exit;
        }
        boolean player = best == null || HunterFrontPath.cellsApart(here, click) <= HunterFrontPath.cellsApart(best.attach(), click);
        boolean fronts = found.outcome() == HunterFrontPath.Outcome.FRONT || found.outcome() == HunterFrontPath.Outcome.REACH;
        if (player && !fronts && best == null) {
            refuseClick(id, (earlierRefusal == null ? "" : earlierRefusal + ", ") + "no open trail end to explore from");
            return;
        }
        cancelOrder();
        cancelCrossing();
        clearClick("replaced");
        clickTarget = click;
        clickOrder = id;
        route.runtime.log("CLICK_HEADING set target=" + (player ? "player" : best.id()));
        if (player) noteOrder(id, "accepted", "exploring toward click");
        else {
            forced = best.id();
            forcedBranch = null;
            noteOrder(forced, "accepted", "");
        }
    }

    private void clearClick(String reason) {
        if (clickTarget == NO_FRONT) return;
        clickTarget = NO_FRONT;
        clickOrder = null;
        route.runtime.log("CLICK_HEADING cleared reason=" + reason);
    }

    private void endClick(String message) {
        noteOrder(clickOrder, "done", message);
        clearClick(message.equals("click in view") ? "in-view" : "no-trail");
    }

    double clickHeading() {
        if (clickTarget == NO_FRONT || forced != null) return Double.NaN;
        return Math.atan2(HunterCell.z(clickTarget) - route.z(), HunterCell.x(clickTarget) - route.x());
    }

    private void controlClick(HunterFrontPath.Found raw, long here, HunterFrontTerrain terrain) {
        if (clickTarget == NO_FRONT || forced != null) return;
        if (!clickOrder.startsWith(route.dimension() + ":")) clearClick("dimension");
        else if (HunterFrontPath.cellsApart(here, clickTarget) <= HunterTrailFronts.radius(grid, route.player.viewDistance())) endClick("click in view");
        else if (raw.outcome() == HunterFrontPath.Outcome.CLOSED && followKnown(here, terrain, "closed", false).isEmpty()) endClick("no more trail toward the click");
    }

    private void crossOrder(HunterMapOrders.Order order) {
        String id = order.exits().getFirst();
        HunterNode node = order.dimension() != route.dimension() ? null : route.skips.stream().filter(known -> id.equals(known.portalFrame) && known.dimension == route.dimension() && known.skip == null).findFirst().orElse(null);
        String refusal = order.dimension() != route.dimension() ? "other-dimension" : node == null ? "node-not-found" : HunterPortalMaterials.refusal(route);
        if (refusal == null) refusal = route.skipMemory.refusal(node);
        if (refusal != null) {
            noteCrossing(id, "refused", refusal);
            return;
        }
        cancelOrder();
        cancelCrossing();
        clearClick("replaced");
        crossing = id;
        crossNode = node.id;
        crossActive = false;
        crossSelected = false;
        crossText = "cross portal";
        crossFrom = route.dimension();
        route.stayAfterUserCrossing = false;
    }

    String crossSelectionOrder(HunterMapOrders.Order cellOrder, List<HunterLineTrack> tracks, String text) {
        selectionTracks = tracks;
        selectionText = text;
        try {
            return crossCellOrder(cellOrder);
        } finally {
            selectionTracks = null;
        }
    }

    private String crossCellOrder(HunterMapOrders.Order order) {
        long cell = order.cell();
        String id = order.dimension() + ":cross-cell:" + HunterExitRegistry.text(cell);
        String refusal = order.dimension() != route.dimension() ? "other-dimension" : !route.trailCell(cell) ? "not-trail"
            : route.trailExclusions().forbidden(cell) ? "toward-highway" : HunterPortalMaterials.refusal(route);
        HunterNode node = null;
        if (refusal == null) {
            node = new HunterNode(route.dimension(), HunterCell.x(cell), HunterCell.z(cell), HunterNode.Kind.STOP, HunterNode.Square.NONE, 0,
                route.navigation.era(grid, route.dimension(), HunterCell.x(cell), HunterCell.z(cell)), List.of(), route.player.epochMs())
                .withPortalFrame(HunterNode.USER_FRAME + HunterExitRegistry.text(cell));
            node.decision = HunterCrossingValue.CROSS;
            refusal = route.skipMemory.refusal(node);
        }
        if (refusal != null) {
            crossText = selectionTracks == null ? "cross here" : "cross and follow selection";
            noteCrossing(id, "refused", refusal);
            return refusal;
        }
        cancelOrder();
        cancelCrossing();
        clearClick("replaced");
        crossUserNode = node;
        crossSelection = selectionTracks != null;
        crossCell = cell;
        crossing = id;
        crossNode = node.id;
        crossActive = false;
        crossSelected = false;
        crossText = selectionTracks == null ? "cross here" : "cross and follow selection";
        crossFrom = route.dimension();
        route.stayAfterUserCrossing = false;
        route.crossHeadingNode = node.id;
        HunterTrailMap.Branch branch = order.exits().isEmpty() ? null : grid.trailMap.branch(order.exits().getFirst());
        if (branch == null) branch = grid.trailMap.nearest(new HunterGroundPoint(HunterCell.x(cell) + .5, HunterCell.z(cell) + .5),
            HunterTrailFronts.radius(grid, route.player.viewDistance()));
        route.crossHeading = crossHeading(branch, cell);
        if (selectionTracks != null) route.planTracks(selectionTracks, HunterLineTracks.heading(selectionTracks.getFirst()), selectionText, true);
        else if (branch != null) route.planLine(branch.id(), branch.line(), route.dimension(), route.crossHeading, cell);
        else route.clearPlannedLine();
        if (branch == null && selectionTracks == null) route.lineText = "no branch here: no line";
        return null;
    }

    private double crossHeading(HunterTrailMap.Branch branch, long cell) {
        double approach = Math.atan2(HunterCell.z(cell) - route.z(), HunterCell.x(cell) - route.x());
        double tangent = branch == null ? Double.NaN : grid.trailMap.tangentAt(branch.id(), cell);
        if (!Double.isFinite(tangent)) return approach;
        return Math.cos(tangent - approach) < 0 ? tangent + Math.PI : tangent;
    }

    private void cancelCrossingByUser() {
        if (crossing == null) return;
        if (route.skip != null) noteCrossing(crossing, "refused", "crossing in progress");
        else cancelCrossing();
    }

    private void driveCrossing() {
        if (crossing == null) return;
        if (crossActive && route.dimension() != crossFrom && route.crossings.stream()
            .anyMatch(known -> known.from() == crossFrom && known.to() == route.dimension() && known.candidate().equals(crossNode))) {
            finishCrossing("done", "crossed");
            return;
        }
        boolean selected = route.skip != null && route.skip.skipNode != null && route.skip.skipNode.id.equals(crossNode);
        if (selected) {
            if (!crossSelected) route.crossingFailure = null;
            crossSelected = true;
            noteCrossing(crossing, "accepted", route.lineText.isEmpty() ? "crossing in progress" : "crossing in progress (" + route.lineText + ")");
        } else if (crossSelected) finishCrossing(route.dimension() != crossFrom ? "done" : "refused", route.dimension() != crossFrom ? "crossed" : crossFailureText("crossing failed"));
        else if (crossActive && route.crossingRefused) finishCrossing("refused", String.valueOf(route.crossingRefusal));
        else if (crossCurrent() == null || crossCurrent().skip != null) finishCrossing("refused", crossFailureText("node-gone"));
        else if (!crossActive) {
            String busy = route.orderBusy();
            if (busy != null) {
                noteCrossing(crossing, "waiting", busy);
                return;
            }
            if (crossUserNode != null) {
                route.skips.removeIf(known -> known.user());
                route.skips.add(crossUserNode);
                crossUserNode = null;
            }
            route.skipMemory.force(crossCurrent());
            crossActive = true;
            noteCrossing(crossing, "accepted", route.lineText);
        }
    }

    private String crossFailureText(String fallback) {
        return route.crossingFailure != null ? "crossing failed: " + route.crossingFailure : fallback;
    }

    boolean selectionCrossing() { return crossing != null && crossSelection; }

    long crossCell() { return crossCell; }

    boolean crossingOrdered(HunterNode node) { return crossing != null && node.id.equals(crossNode); }

    private HunterNode crossCurrent() {
        if (crossUserNode != null) return crossUserNode;
        return route.skips.stream().filter(known -> known.dimension == route.dimension() && known.id.equals(crossNode)).findFirst().orElse(null);
    }

    private void cancelCrossing() {
        if (crossing != null) finishCrossing("cancelled", "");
    }

    private void finishCrossing(String state, String reason) {
        String id = crossing;
        crossing = null;
        crossSelection = false;
        crossSelected = false;
        crossUserNode = null;
        route.crossHeadingNode = null;
        if (!route.lineActive()) route.clearPlannedLine();
        route.skips.removeIf(known -> known.user());
        route.skipMemory.force(null);
        noteCrossing(id, state, reason);
    }

    private void noteCrossing(String id, String state, String reason) {
        String key = id + ":" + state + ":" + reason;
        if (key.equals(crossNote)) return;
        crossNote = key;
        route.runtime.log("MAP_ORDER kind=" + (crossText.equals("cross portal") ? "cross-portal" : "cross-cell") + " portal=" + id + " state=" + state + " reason=" + (reason.isEmpty() ? "none" : reason));
        HunterMapOrders.go(route.runtime.world().server(), crossText + ": " + (reason.isEmpty() ? state : state + ": " + reason), state.equals("accepted") || state.equals("waiting"));
    }

    private void goOrder(String id) {
        HunterExit exit = exits.byId(id).orElse(null);
        String refusal = exit == null ? "unknown-point" : exit.dimension() != route.dimension() ? "other-dimension" : !exit.open() ? "closed" : null;
        if (refusal != null) refuseClick(id, refusal);
        else {
            clearClick("replaced");
            replaceOrder(id);
            cancelCrossing();
            forced = id;
            forcedBranch = null;
        }
    }

    private void replaceOrder(String next) {
        clearClick("replaced");
        if (forced == null || forced.equals(next)) return;
        releaseUser(forced);
        noteOrder(forced, "cancelled", "replaced");
    }

    private void cancelOrder() {
        if (forced == null) return;
        String id = forced;
        forced = null;
        forcedBranch = null;
        orderLeftFront = null;
        if (id.equals(returning)) endReturn("order-cancelled");
        releaseUser(id);
        noteOrder(id, "cancelled", "");
    }

    void cancelMapOrder() {
        cancelOrder();
        clearClick("replaced by selection");
        cancelCrossing();
        known.clear();
        if (returning != null) endReturn("selection");
    }

    void enterSelectedBranch(String id) {
        grid = route.runtime.regions().grid();
        resetBranch(id);
        known.clear();
    }

    int exitsCreated() { return exits.created(); }
    int exitsForgotten() { return exits.forgottenOldest(); }
    int exitsOpen() { return exits.open(); }

    void observeSelectionExits() {
        grid = route.runtime.regions().grid();
        if (grid == null) return;
        route.fronts.refresh(grid, HunterCell.key(route.x(), route.z()), HunterTrailFronts.radius(grid, route.player.viewDistance()));
        HunterFrontPath.Found observed = HunterFrontPath.search(new HunterFrontTerrain(route, grid), HunterCell.key(route.x(), route.z()), null, route.heading);
        List<HunterFrontPath.Other> others = new ArrayList<>(observed.others().stream().filter(other -> !route.selection.contains(other.cell())).toList());
        if (!observed.path().isEmpty() && !route.selection.contains(observed.path().getLast())) {
            long attach = observed.path().getFirst();
            others.add(new HunterFrontPath.Other(observed.path().getLast(), attach, observed.path().size(), observed.path(), List.of(attach), "fork"));
        }
        forks.register(route.dimension(), new HunterFrontPath.Found(observed.outcome(), List.of(), observed.tie(), others, observed.census()));
    }

    private void driveOrder() {
        driveCrossing();
        if (forced == null) {
            if (crossing == null && !orderHeld && !route.selection.active()) HunterMapOrders.release(route.runtime.world().server());
            return;
        }
        if (exits.byId(forced).filter(HunterExit::open).isEmpty()) {
            finishOrder(forced, "refused", "closed");
            return;
        }
        String busy = route.orderBusy();
        noteOrder(forced, busy == null ? "accepted" : "waiting", busy == null ? "" : busy);
        if (busy == null && returning != null && !returning.equals(forced)) endReturn("order-preempted");
    }

    private void releaseUser(String id) {
        if (exits.byId(id).filter(HunterExitRegistry::user).isPresent()) exits.close(id, "user-done");
    }

    private boolean forcedActive() { return forced != null && route.orderBusy() == null; }

    private void orientOnArrival(String branchId) {
        HunterTrailMap.Branch branch = grid.trailMap.branch(branchId);
        if (branch == null) return;
        Optional<HunterExit> left = orderLeftFront == null ? Optional.empty() : exits.byId(orderLeftFront);
        long end = NO_FRONT;
        for (String suffix : List.of(":A", ":B")) {
            HunterFrontier open = grid.frontier.get(branchId + suffix);
            if (open == null || route.ledger.ended(route.dimension(), open.id())) continue;
            if (left.isPresent() && left.get().overlaps(List.of(open.target()))) continue;
            if (end == NO_FRONT || HunterFrontPath.cellsApart(open.target(), cellOf(player)) > HunterFrontPath.cellsApart(end, cellOf(player))) end = open.target();
        }
        if (end != NO_FRONT) grid.trailMap.orient(branchId, end);
    }

    private void finishOrder(String id, String state, String reason) {
        if ("done".equals(state) && forcedBranch != null) orientOnArrival(forcedBranch);
        forcedBranch = null;
        if (!"done".equals(state)) orderLeftFront = null;
        forced = null;
        releaseUser(id);
        noteOrder(id, state, reason);
        if (clickOrder == null) return;
        if ("done".equals(state)) noteOrder(clickOrder, "accepted", "exploring toward click");
        else clearClick(state);
    }

    private void dropOrder(String id) {
        forced = null;
        forcedBranch = null;
        orderLeftFront = null;
        releaseUser(id);
    }

    private void refuseClick(String id, String reason) {
        route.runtime.log("MAP_ORDER kind=go-point exit=" + id + " state=refused reason=" + reason + (forced != null ? ";previous-order-kept" : ""));
        HunterMapOrders.go(route.runtime.world().server(), "go to point: refused: " + reason + (forced != null ? "; previous order kept" : ""), forced != null);
    }

    private void noteOrder(String id, String state, String reason) {
        String key = id + ":" + state + ":" + reason;
        if (key.equals(orderNote)) return;
        orderNote = key;
        route.runtime.log("MAP_ORDER kind=go-point exit=" + id + " state=" + state + " reason=" + (reason.isEmpty() ? "none" : reason));
        HunterMapOrders.go(route.runtime.world().server(), "go to point: " + (reason.isEmpty() ? state : state + ": " + reason), state.equals("accepted") || state.equals("waiting"));
    }

    void noteMovement(Sensors sensors) {
        HunterGroundPoint here = new HunterGroundPoint(sensors.x() / CELL_BLOCKS, sensors.z() / CELL_BLOCKS);
        if (stablePlayer == null || here.distanceTo(stablePlayer) * CELL_BLOCKS <= route.settings.integer("stalled-move-blocks")) return;
        stableSince = route.clockTick;
        stablePlayer = here;
    }

    private void evaluateCourse(Sensors sensors) {
        prepareFlightFacts(sensors);
        long extending = System.nanoTime();
        extendCourse();
        route.noteTiming(HunterMeasurements::extend, System.nanoTime() - extending);
        if (!projectCourse()) return;
        long selecting = System.nanoTime();
        updateCandidates();
        route.noteTiming(HunterMeasurements::candidates, System.nanoTime() - selecting);
        trackStall();
        trackWait();
    }

    List<HunterExit> exitState() { return exits.snapshot(); }

    void beginLineTrails() { lineTrails.begin(HunterCell.key(route.x(), route.z())); }

    int lineTrailsSeen() { return lineTrails.count(); }

    void observeLineTrails() {
        if (!route.lineActive() || route.runtime.world().dimension() != route.dimension()) return;
        grid = route.runtime.regions().grid();
        if (grid == null || route.lineCells.size() < 2) return;
        long started = System.nanoTime();
        try {
            lineTrails.observe(grid, route.dimension(), route.lineCells, route.lineCells.get(Math.clamp(route.lineIndex, 0, route.lineCells.size() - 1)),
                HunterCell.key(route.x(), route.z()), HunterTrailFronts.radius(grid, route.player.viewDistance()), route.settings.decimal("crossing-angle"));
        } finally {
            route.noteTiming(HunterMeasurements::lineTrails, System.nanoTime() - started);
        }
    }

    boolean noOpenExits(HunterDimension dimension) { return exits.open(dimension).isEmpty(); }

    void restoreExits(List<HunterExit> saved) {
        leftFronts.clear();
        known.clear();
        if (route.lineActive()) route.abandonLine("RESTORE");
        else route.clearPlannedLine();
        route.crossHeadingNode = null;
        clearClick("restore");
        newExits.clear();
        peekedExits.clear();
        peekBranches.clear();
        peek = null;
        exits.restore(saved.stream().filter(exit -> !HunterExitRegistry.user(exit)).toList());
    }

    private void trackStall() {
        boolean arrived = grounded && !reached.getOrDefault(memory, Set.of()).isEmpty() && player.distanceTo(HunterPolyline.point(route.course.end())) <= grid.trailMap.width() / 2 + 1;
        boolean unmoved = stablePlayer != null && player.distanceTo(stablePlayer) * CELL_BLOCKS <= route.settings.integer("stalled-move-blocks");
        boolean unchanged = unmoved && Objects.equals(stableEnd, route.course.end()) && stableRevision == grid.perceptionRevision();
        if (!arrived || !unchanged || stableSince < 0) {
            stableSince = route.clockTick;
            stablePlayer = player;
        }
        stableEnd = route.course.end();
        stableRevision = grid.perceptionRevision();
    }

    private void trackWait() {
        boolean continuing = perceptionPending && waitPlayer != null && route.clockTick - waitSeenAt <= 1
            && player.distanceTo(waitPlayer) * CELL_BLOCKS <= route.settings.integer("stalled-move-blocks")
            && Objects.equals(waitEnd, route.course.end()) && waitRevision == grid.perceptionRevision();
        waitSeenAt = route.clockTick;
        if (!continuing) {
            waitSince = route.clockTick;
            waitPlayer = player;
            waitEnd = route.course.end();
            waitRevision = grid.perceptionRevision();
            return;
        }
        if (route.clockTick - waitSince < route.settings.integer("stalled-wait-ticks")) return;
        waitSince = route.clockTick;
        if (route.knownGroupAvailable()) {
            route.suspendForMissingData(waitRevision);
            return;
        }
        route.runtime.log("PERCEPTION_WAIT tick=" + route.clockTick + " player=" + describe(cellOf(player)) + " revision=" + waitRevision
            + " reason=data-unavailable alternative=none action=wait backoff=" + route.settings.integer("stalled-wait-ticks"));
    }

    void restartStall() { stableSince = route.clockTick; }

    int stalledTicks() {
        if (evaluatedAt < route.clockTick - 1) return 0;
        return stableSince < 0 ? 0 : (int) (route.clockTick - stableSince);
    }

    private void diagnose() {
        String candidates = " follow=" + describe(followCandidate) + " observe=none near=none";
        String state = "branch=" + branch + " following=" + route.following() + " pending=" + perceptionPending
            + " end=" + endConfirmed + " endMode=" + endMode() + candidates;
        diagnostics.note("PILOT_DECISION", state, state + " index=" + route.course.index() + " cursor=" + playerCursor
            + " tip=" + (route.course.empty() ? "none" : describe(route.course.end())) + " size=" + route.course.line().size()
            + " width=" + (grid == null ? "none" : grid.trailMap.width()) + " margin=" + margin
            + " search=" + searchRefusals + " candidateChecks={}");
    }

    void noteGoal(BlockPos actual) {
        String goal = actual == null ? "none" : actual.toShortString();
        diagnostics.note("FOLLOW_GOAL", branch + ":" + goal + ":" + endMode(), "branch=" + branch + " destination=" + goal
            + " endMode=" + endMode() + " selected=" + describe(followCandidate));
    }

    private static String describe(Long cell) {
        return cell == null ? "none" : HunterCell.x(cell) + "," + HunterCell.z(cell);
    }

    private boolean prepareBranch() {
        grid = route.runtime.regions().grid();
        if (grid == null) {
            awaitPerception();
            return false;
        }
        if (!route.following()) return false;
        return engageBranch(grid.trailMap.engaged());
    }

    private boolean engageBranch(String engaged) {
        if (engaged == null) return keepBranch();
        mapLost = false;
        if (!sameDimension()) resetBranch(engaged);
        else if (!Objects.equals(branch, engaged)) {
            if (representsSameTrail(engaged)) adoptBranch(engaged);
            else resetBranch(engaged);
        }
        return !endMode() || endConfirmed;
    }

    private boolean keepBranch() {
        if (!sameDimension()) {
            awaitPerception();
            return false;
        }
        if (!mapLost) route.runtime.log("MAP_ENGAGED_LOST tick=" + route.clockTick + " keep=" + branch);
        mapLost = true;
        return !endMode() || endConfirmed;
    }

    private boolean sameDimension() { return memory != null && memory.startsWith(route.dimension() + ":"); }

    private boolean representsSameTrail(String engaged) {
        HunterTrailMap.Branch replacement = grid.trailMap.branch(engaged);
        if (replacement == null || route.course.empty() || !route.course.belongsTo(branch)) return false;
        List<Long> course = route.course.line();
        int held = route.course.index();
        return Stream.of(held, Math.min(course.size() - 1, held + MATCHED_AHEAD_CELLS)).allMatch(at ->
            HunterPolyline.project(replacement.line(), HunterPolyline.point(course.get(at))).distance() <= replacement.width() / 2 + 1);
    }

    private void adoptBranch(String engaged) {
        newExits.clear();
        branch = engaged;
        route.course.rebind(engaged);
    }

    private void resetBranch(String engaged) {
        if (!sameDimension()) abortPeek("dimension-changed");
        newExits.clear();
        goals.reset();
        branch = engaged;
        memory = route.dimension() + ":" + branch;
        destination = null;
        followCandidate = null;
        endConfirmed = false;
    }

    private void prepareFlightFacts(Sensors sensors) {
        knowledge.clear();
        player = new HunterGroundPoint(sensors.x() / CELL_BLOCKS, sensors.z() / CELL_BLOCKS);
        margin = HunterTrailCourse.landingRisk(sensors, route.settings);
        radius = Math.max(1, Math.min(HunterCourseSearch.VIEW_CHUNKS, route.player.viewDistance()));
        grounded = sensors.onGround() && !sensors.gliding();
    }

    private boolean projectCourse() {
        if (route.course.empty()) {
            perceptionPending = true;
            endConfirmed = false;
            return false;
        }
        line = route.course.line();
        int first = route.course.index();
        playerCursor = first + HunterPolyline.project(line.subList(first, Math.min(line.size(), first + 5)), player).cursor();
        return true;
    }

    private void updateCandidates() {
        perceptionPending = new HunterFrontTerrain(route, grid).waiting();
        selectCandidates();
        confirmEnd();
        route.course.judge();
    }

    private void confirmEnd() {
        boolean confirmed = !perceptionPending && found.outcome() == HunterFrontPath.Outcome.CLOSED && found.others().isEmpty();
        int open = exits.open(route.dimension()).size();
        if (confirmed && !endConfirmed) route.runtime.log("TRAIL_END tick=" + route.clockTick + " player=" + describe(cellOf(player)) + " reason=" + (open == 0 ? "closed" : "all-refused") + " open=" + open);
        endConfirmed = confirmed;
    }

    private boolean withinZone(Sensors sensors) {
        return destination != null && Math.hypot(sensors.x() - destination.getX(), sensors.z() - destination.getZ()) <= margin;
    }

    private void missEpisode(Sensors sensors) {
        long cell = cellOf(destination);
        int attempts = countFailure(cell);
        double distance = Math.hypot(sensors.x() - destination.getX(), sensors.z() - destination.getZ());
        route.runtime.log("FLIGHT_MISSED tick=" + route.clockTick + " goal=" + destination.toShortString() + " reason=landed-out-of-zone distance=" + Math.round(distance) + " limit=" + Math.round(margin) + " attempts=" + attempts);
        if (attempts >= FLIGHT_FAILURES_PER_GOAL) abandonGoal(cell);
        relaunchPending = true;
        flewToDestination = failedGoal = false;
        destination = null;
    }

    private void abandonGoal(long cell) {
        refused.computeIfAbsent(memory, key -> new HashSet<>()).add(cell);
        route.runtime.log("TRANSIT_ABANDONED tick=" + route.clockTick + " goal=" + HunterCell.x(cell) + "," + HunterCell.z(cell) + " reason=budget-exhausted");
    }

    private int countFailure(long cell) {
        return failures.computeIfAbsent(memory, key -> new HashMap<>()).merge(cell, 1, Integer::sum);
    }

    private void selectCandidates() {
        route.fronts.refresh(grid, cellOf(player), HunterTrailFronts.radius(grid, route.player.viewDistance()));
        noteHold();
        if (route.fronts.held()) {
            found = searched;
            goal = produced;
        } else produce();
        followCandidate = goal == null ? null : goal.target();
        noteDecision();
    }

    private void noteHold() {
        if (route.fronts.held() == holdLogged) return;
        holdLogged = route.fronts.held();
        route.runtime.log("FRONTS_HOLD " + (holdLogged ? "begin" : "end") + " tick=" + route.clockTick);
    }

    private HunterExitReturn.Terrain returnTerrain() {
        Set<Long> remembered = new HashSet<>();
        exits.open(route.dimension()).forEach(exit -> { remembered.addAll(exit.fragment()); remembered.addAll(exit.cells()); remembered.addAll(exit.backbone()); });
        return new HunterExitReturn.Terrain() {
            @Override public boolean known(long cell) { return remembered.contains(cell) || grid.wasFlown(cell); }
            @Override public boolean step(long from, long cell) { return !route.trailExclusions().forbidden(cell) && route.trailExclusions().allowedStep(from, cell); }
        };
    }

    private HunterFrontPath.Found settle(HunterFrontPath.Found result, long here, HunterFrontTerrain terrain) {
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
            Set<String> known = route.settings.exitsAtOnce() && reaching && returning == null
                ? exits.snapshot().stream().map(HunterExit::id).collect(java.util.stream.Collectors.toSet()) : null;
            forks.register(route.dimension(), result);
            if (known != null) exits.open(route.dimension()).stream().map(HunterExit::id).filter(id -> !known.contains(id)).forEach(newExits::add);
            closeReceived();
        }
        if (forcedActive() && returning == null && departingFront == null && peek == null) {
            HunterFrontPath.Found departure = reaching && !result.path().isEmpty() ? forcedDeparture(result, here, terrain) : returnTo(result, here, terrain, "order");
            if (departure != result) return departure;
        }
        if (route.settings.exitsAtOnce() && reaching && returning == null && departingFront == null && !result.path().isEmpty()) {
            HunterFrontPath.Found departure = exitAtOnce(result, here, terrain);
            if (departure != result) return departure;
        }
        if (returnKept) return returnTo(result, here, terrain, "kept");
        if (result.outcome() == HunterFrontPath.Outcome.DEAD_END) return deadEnd(result, here, terrain);
        return result.outcome() == HunterFrontPath.Outcome.CLOSED ? returnTo(result, here, terrain, "closed") : result;
    }

    private HunterFrontPath.Found forcedDeparture(HunterFrontPath.Found result, long here, HunterFrontTerrain terrain) {
        orderLeftFront = forks.registerFront(route.dimension(), result, here, forks.frontCells(result));
        return returnTo(result, here, terrain, "order");
    }

    private HunterFrontPath.Found exitAtOnce(HunterFrontPath.Found result, long here, HunterFrontTerrain terrain) {
        List<Long> front = forks.frontCells(result);
        boolean other = exits.open(route.dimension()).stream().anyMatch(exit -> exit.status() == HunterExit.Status.EXPLORE && earlyExit(exit) && !exit.overlaps(front));
        if (!other) return result;
        String left = forks.registerFront(route.dimension(), result, here, front);
        if (left == null) return result;
        leftFronts.add(left);
        if (exits.open(route.dimension()).stream().noneMatch(exit -> exit.status() == HunterExit.Status.EXPLORE && earlyExit(exit))) return result;
        departingFront = left;
        try { return returnTo(result, here, terrain, "closed"); }
        finally { departingFront = null; }
    }

    private boolean earlyExit(HunterExit exit) {
        return newExits.contains(exit.id()) && !leftFronts.contains(exit.id()) && !peekedExits.contains(exit.id());
    }

    private boolean keepsReturn(HunterFrontPath.Found result) {
        return returning != null && (result.outcome() == HunterFrontPath.Outcome.REACH
            || result.outcome() == HunterFrontPath.Outcome.FRONT && (returning.equals(forced) || sameFront(result.path().getLast()) || returnRepeated()));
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
        if (!isReached(end) && HunterFrontPath.cellsApart(end, here) > marginCells() && goals.reachable(found, terrain, this::unavailable)) return found;
        reached.computeIfAbsent(memory, key -> new HashSet<>()).add(end);
        return returnTo(new HunterFrontPath.Found(HunterFrontPath.Outcome.CLOSED, List.of(), false, found.others(), found.census()), here, terrain, "dead-end");
    }

    private HunterFrontPath.Found returnTo(HunterFrontPath.Found closed, long here, HunterFrontTerrain terrain, String cause) {
        returnCause = cause;
        returnCensus = closed.census();
        String orderId = returning;
        boolean wasOrder = returning != null && returning.equals(forced);
        reachExit(here);
        boolean arrived = wasOrder && returning == null;
        if (returning == null) closeReached(here);
        closeReceived();
        if (returning != null && exits.byId(returning).filter(HunterExit::open).isEmpty()) endReturn("exit-closed");
        skipped.clear();
        if (departingFront != null && (peek == null || !peek.back())) skipped.add(departingFront);
        Optional<HunterFrontPath.Found> following = followKnown(here, terrain, cause, arrived);
        if (following.isPresent()) {
            if (arrived) route.runtime.log("ORDER_ARRIVAL used=known angle=" + branchAngle(following.get(), here));
            return following.get();
        }
        if (arrived && known.stopped().equals("already-followed")) noteOrder(orderId, "done", "branch already followed this session");
        if (arrived) {
            boolean reaching = closed.outcome() == HunterFrontPath.Outcome.FRONT || closed.outcome() == HunterFrontPath.Outcome.REACH;
            String angle = branchAngle(closed, here);
            route.runtime.log("ORDER_ARRIVAL used=" + (reaching ? "front" : "fallback") + " angle=" + angle);
            if (reaching && !closed.path().isEmpty()) route.runtime.log("ORDER_FRONTS view=" + closed.census().view() + " angles=" + frontAngles(closed, here));
            if (reaching) return closed;
        }
        List<HunterExit> ahead = continuation(closed, here);
        Optional<HunterReturnPick.Pick> onward = ahead.isEmpty() ? Optional.empty() : timedPick(ahead, here);
        return onward.isPresent() ? follow(onward.get(), closed, here, terrain) : pickReturn(closed, here, terrain);
    }

    private Optional<HunterReturnPick.Pick> timedPick(List<HunterExit> targets, long here) {
        long started = System.nanoTime();
        Optional<HunterReturnPick.Pick> pick = picker.pick(targets, returning, here, returnTerrain());
        if (forcedActive()) route.noteTiming(HunterMeasurements::pick, System.nanoTime() - started);
        return pick;
    }

    private String frontAngles(HunterFrontPath.Found result, long here) {
        double tangent = grid.trailMap.tangent();
        double base = Double.isFinite(tangent) ? tangent : route.acquisitionHeading();
        int radius = HunterTrailFronts.radius(grid, route.player.viewDistance());
        List<Long> fronts = new ArrayList<>(List.of(result.path().getLast()));
        result.others().stream().map(HunterFrontPath.Other::cell).filter(cell -> HunterFrontPath.cellsApart(cell, here) <= radius).forEach(fronts::add);
        return fronts.stream().map(cell -> Math.round(Math.toDegrees(Math.abs(Math.IEEEremainder(Math.atan2(HunterCell.z(cell) - HunterCell.z(here), HunterCell.x(cell) - HunterCell.x(here)) - base, 2 * Math.PI))))
            + (orderLeftFront != null && exits.byId(orderLeftFront).filter(exit -> exit.overlaps(List.of(cell))).isPresent() ? "L" : "")).toList().toString();
    }

    private String branchAngle(HunterFrontPath.Found result, long here) {
        double tangent = grid.trailMap.tangent();
        if (result.path().isEmpty() || !Double.isFinite(tangent)) return "na";
        long goal = result.path().getLast();
        double heading = Math.atan2(HunterCell.z(goal) - HunterCell.z(here), HunterCell.x(goal) - HunterCell.x(here));
        return String.valueOf(Math.round(Math.toDegrees(Math.abs(Math.IEEEremainder(heading - tangent, 2 * Math.PI)))));
    }

    private Optional<HunterFrontPath.Found> followKnown(long here, HunterFrontTerrain terrain, String cause, boolean arrived) {
        if (returning != null || peek != null || forcedActive() || crossing != null || !arrived && !"closed".equals(cause) && !"dead-end".equals(cause)) {
            known.clearStopped();
            return Optional.empty();
        }
        return known.plan(grid.trailMap, terrain, here, HunterTrailFronts.radius(grid, route.player.viewDistance()), plan -> goals.reachable(plan, terrain, this::unavailable));
    }

    private List<HunterExit> continuation(HunterFrontPath.Found closed, long here) {
        if (returning != null || peek != null || forcedActive()) return List.of();
        return beyond.narrow(forks.groups(closed), openExits().stream().filter(exit -> !exit.id().equals(orderLeftFront)).toList(), here, grid.trailMap.establishedTangent(), grid.trailMap.followedHeading(), route.acquisitionHeading(), midView());
    }

    double forwardHeading() {
        return grid != null && route.following() && !route.selection.active() && !route.lineActive() && crossing == null
            && returning == null && peek == null && !forcedActive() && clickTarget == NO_FRONT
            ? grid.trailMap.travelHeading() : Double.NaN;
    }

    void noteBehindFronts(int count, boolean closed) {
        diagnostics.note("FRONT_BEHIND", count + ":" + closed, "reason=" + (closed ? "no-forward-front" : "rear-fronts-deferred") + " count=" + count);
    }

    private double carriedHeading() {
        Double flown = grid.trailMap.followedHeading();
        return flown != null ? flown : route.acquisitionHeading();
    }

    private int midView() {
        return Math.max(1, HunterTrailFronts.radius(grid, route.player.viewDistance()) / 2);
    }

    private HunterFrontPath.Found pickReturn(HunterFrontPath.Found closed, long here, HunterFrontTerrain terrain) {
        Optional<HunterReturnPick.Pick> pick = timedPick(openExits(), here);
        if (pick.isPresent()) return follow(pick.get(), closed, here, terrain);
        if (peek != null) {
            abortPeek("no-path");
            return HunterFrontPath.NOWHERE;
        }
        if (returning == null) {
            if (forcedActive() && exits.byId(forced).filter(HunterExitRegistry::user).isPresent()) {
                String order = forced;
                long click = exits.byId(order).orElseThrow().attach();
                dropOrder(order);
                exploreToward(order, click, "no flown path to this point yet");
                return forced != null ? pickReturn(closed, here, terrain) : exhausted(closed);
            }
            if (forcedActive()) finishOrder(forced, "refused", "no flown path to this point yet");
            return exhausted(closed);
        }
        skipped.add(returning);
        endReturn("no-path");
        return pickReturn(closed, here, terrain);
    }

    private HunterFrontPath.Found exhausted(HunterFrontPath.Found closed) {
        if (!closed.others().isEmpty()) route.runtime.log("RETURN_ALL_REFUSED open=" + exits.open(route.dimension()).size() + " far=" + closed.census().far());
        return closed;
    }

    private HunterFrontPath.Found follow(HunterReturnPick.Pick pick, HunterFrontPath.Found closed, long here, HunterFrontTerrain terrain) {
        HunterFrontPath.Found plan = new HunterFrontPath.Found(HunterFrontPath.Outcome.RETURN, pick.path(), false, List.of(), HunterFrontPath.NONE);
        if (goals.reachable(plan, terrain, this::unavailable)) {
            beginReturn(pick);
            noteExitAtOnce(pick.exit());
            if (peek != null && within(pick.exit(), here)) {
                arrive(pick.exit());
                return settle(HunterFrontPath.search(terrain, here, produced, route.acquisitionHeading()), here, terrain);
            }
            return plan;
        }
        if (within(pick.exit(), here)) {
            noteExitAtOnce(pick.exit());
            arrive(pick.exit());
            return settle(HunterFrontPath.search(terrain, here, produced, route.acquisitionHeading()), here, terrain);
        }
        route.runtime.log("RETURN_REFUSED exit=" + pick.exit().id() + " reason=no-goal");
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
        peek = new Peek(exit.id(), departingFront, route.clockTick, null, false, 0);
        peekedExits.add(exit.id());
        route.runtime.log("EXITS_AT_ONCE left=" + departingFront + " to=" + exit.id());
        route.runtime.log("PEEK_BEGIN id=" + exit.id() + " from=" + departingFront);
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
        int discovered = forks.registerBeyond(route.dimension(), result, exit, front.get(), here);
        String kind = received && discovered == 0 ? "zone" : "branch";
        peek = peek.returnToFront(kind, received, discovered);
        newExits.clear();
        endReturn("peek-inspected");
        return true;
    }

    private void abortPeek(String reason) {
        if (peek == null) return;
        route.runtime.log("PEEK_ABORT id=" + peek.exit() + " reason=" + reason + " ticks=" + (route.clockTick - peek.started()));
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
            route.runtime.log("PEEK_END id=" + peek.exit() + " result=" + peek.result() + " ticks=" + (route.clockTick - peek.started())
                + " received=" + peek.received() + " newExits=" + peek.newExits());
            peek = null;
            departingFront = null;
        }
        peekBranches.remove(exit.id());
        newExits.clear();
        exits.engage(exit.id());
        endReturn("reached");
    }

    private int marginCells() { return (int) Math.ceil(margin / CELL_BLOCKS); }

    private void closeReached(long here) {
        exits.open(route.dimension()).stream().filter(exit -> !reservedForPeek(exit) && !HunterExitRegistry.user(exit)).filter(exit -> exit.cells().contains(here)).map(HunterExit::id).forEach(exits::close);
    }

    private void closeReceived() {
        exits.open(route.dimension()).stream().filter(exit -> !reservedForPeek(exit) && !HunterExitRegistry.user(exit)).filter(exit -> exit.cells().stream().noneMatch(this::touchesUnreceived))
            .map(HunterExit::id).forEach(id -> exits.close(id, "received"));
    }

    private void noteKept(HunterExit exit) {
        exit.cells().stream().filter(this::touchesUnreceived).findFirst().ifPresent(cell -> exits.keep(exit, cell));
    }

    private boolean touchesUnreceived(long cell) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (!grid.wasReceived(HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz))) return true;
        }
        return false;
    }

    private List<HunterExit> openExits() {
        if (forcedActive()) return exits.open(route.dimension()).stream().filter(exit -> exit.id().equals(forced) && !skipped.contains(exit.id())).toList();
        return exits.open(route.dimension()).stream().filter(exit -> !skipped.contains(exit.id()) && !HunterExitRegistry.user(exit))
            .filter(exit -> peek != null ? exit.id().equals(peek.target()) : departingFront == null || earlyExit(exit)).toList();
    }

    private void beginReturn(HunterReturnPick.Pick pick) {
        HunterExit exit = pick.exit();
        if (exit.id().equals(returning)) return;
        returning = exit.id();
        if (exit.id().equals(orderLeftFront)) orderLeftFront = null;
        route.runtime.log("RETURN_BEGIN exit=" + exit.id() + " attach=" + HunterExitRegistry.text(exit.attach()) + " path=" + pick.path().size()
            + " reason=" + (exit.id().equals(forced) ? "order" : returnCause) + " heading=" + HunterContinueBeyond.degrees(cellOf(player), pick.path(), midView(), carriedHeading())
            + " near=" + returnCensus.view() + " far=" + returnCensus.far());
        noteKept(exit);
    }

    private void endReturn(String reason) {
        if (returning == null) return;
        route.runtime.log("RETURN_END exit=" + returning + " reason=" + reason);
        if (returning.equals(forced)) finishOrder(returning, "reached".equals(reason) || "exit-closed".equals(reason) ? "done" : "refused", reason);
        returning = null;
    }

    private String forced;
    private String forcedBranch;
    private String orderLeftFront;
    private long clickTarget = NO_FRONT;
    private String clickOrder;
    private String crossing;
    private String crossNode;
    private boolean crossActive;
    private boolean crossSelected;
    private HunterNode crossUserNode;
    private HunterDimension crossFrom;
    private String crossText = "cross portal";
    private List<HunterLineTrack> selectionTracks;
    private boolean crossSelection;
    private long crossCell;
    private String selectionText = "";
    private String crossNote = "";
    private String orderNote = "";
    private boolean orderHeld;
    private final java.util.Set<HunterMapOrders.Order> waitingNoted = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private String returnCause = "closed";
    private HunterFrontPath.Census returnCensus = HunterFrontPath.NONE;
    private String searchKey = "";
    static final int PASS_TICKS = 4;
    private long searchedAt = -PASS_TICKS;
    private long extendedAt = -PASS_TICKS;
    private int searchRuns;

    private void produce() {
        long started = System.nanoTime();
        long here = cellOf(player);
        HunterFrontTerrain terrain = new HunterFrontTerrain(route, grid);
        if ((grid.perceptionRevision() != foundRevision || here != foundCell) && route.clockTick - searchedAt >= PASS_TICKS) search(terrain, here);
        decide(terrain);
        if (goal == null && retryable()) {
            long refreshing = System.nanoTime();
            refresh(terrain, here);
            route.noteTiming(HunterMeasurements::refresh, System.nanoTime() - refreshing);
        }
        if (goal != null) produced = goal;
        long refusing = System.nanoTime();
        refusals = goal == null ? goals.refusals(found, terrain, this::unavailable) : "";
        route.noteTiming(HunterMeasurements::refusals, System.nanoTime() - refusing);
        route.noteTiming(HunterMeasurements::searches, searchRuns);
        searchRuns = 0;
        grid.measurements.fronts(System.nanoTime() - started);
    }

    private void decide(HunterFrontTerrain terrain) {
        long deciding = System.nanoTime();
        found = searched;
        goal = goals.choose(found, terrain, this::unavailable);
        route.noteTiming(HunterMeasurements::decide, System.nanoTime() - deciding);
    }

    private boolean retryable() {
        return found.outcome() == HunterFrontPath.Outcome.DEAD_END || found.outcome() == HunterFrontPath.Outcome.RETURN || known.active();
    }

    private void refresh(HunterFrontTerrain terrain, long here) {
        search(terrain, here);
        decide(terrain);
    }

    private void search(HunterFrontTerrain terrain, long here) {
        long searching = System.nanoTime();
        searchedAt = route.clockTick;
        searchRuns++;
        if (returning == null && peek == null && !endMode()) known.advance(grid.trailMap);
        HunterFrontPath.Found raw = HunterFrontPath.search(terrain, here, produced, route.acquisitionHeading());
        controlClick(raw, here, terrain);
        noteSearch(raw, System.nanoTime() - searching);
        searched = settle(raw, here, terrain);
        route.noteTiming(HunterMeasurements::search, System.nanoTime() - searching);
        foundRevision = grid.perceptionRevision();
        foundCell = here;
    }

    private void noteSearch(HunterFrontPath.Found raw, long nanos) {
        String key = raw.outcome() + ":" + raw.census().view() + ":" + raw.census().far() + ":" + raw.census().edges();
        if (key.equals(searchKey)) return;
        searchKey = key;
        route.runtime.log("FRONT_SEARCH outcome=" + raw.outcome() + " near=" + raw.census().view() + " beyond=" + raw.census().far()
            + " edges=" + raw.census().edges() + " visited=" + raw.census().visited() + String.format(java.util.Locale.ROOT, " ms=%.1f", nanos / 1e6));
    }

    private void noteDecision() {
        String reason = route.fronts.held() ? "map-open-hold" : goal == null ? "none" : goal.reason() + (found.tie() ? "-tie" : "");
        String key = reason + ":" + found.outcome() + ":" + describe(goal == null ? null : goal.target());
        if (reason.equals("none")) reason += "[" + refusals + "]";
        if (key.equals(decided)) return;
        decided = key;
        route.runtime.log("GOAL_DECISION tick=" + route.clockTick + " player=" + describe(cellOf(player)) + " outcome=" + found.outcome()
            + " front=" + describe(found.outcome() == HunterFrontPath.Outcome.FRONT ? found.path().getLast() : null) + " pathLen=" + found.path().size()
            + " view=" + found.census().view() + " far=" + found.census().far() + " edges=" + found.census().edges()
            + " goal=" + describe(goal == null ? null : goal.target()) + " reason=" + reason
            + (goal == null ? " cut=0 cutDx=unknown cutDz=unknown" : goal.sectionLog()) + goalMeasure());
        route.runtime.log("FRONT_VIEW tick=" + route.clockTick + " fronts=" + frontView());
    }

    private String goalMeasure() {
        if (goal == null) return " goalDistanceChunks=unknown depthBefore=unknown depthAfter=unknown";
        double distance = Math.hypot(HunterCell.x(goal.target()) + 0.5 - player.x(), HunterCell.z(goal.target()) + 0.5 - player.z());
        Integer before = found.sections() == null ? null : found.sections().depth(goal.cell());
        Integer after = found.sections() == null ? null : found.sections().depth(goal.target());
        return String.format(Locale.ROOT, " goalDistanceChunks=%.3f depthBefore=%s depthAfter=%s", distance,
            before == null ? "unknown" : before, after == null ? "unknown" : after);
    }

    private String frontView() {
        StringBuilder fronts = new StringBuilder();
        for (HunterFrontPath.Other other : found.others()) {
            if (!other.origin().equals("fork")) continue;
            if (fronts.length() > 0) fronts.append(";");
            fronts.append(describe(other.cell())).append(":").append(other.depth());
        }
        return fronts.toString();
    }

    HunterFollowGoal path(Sensors sensors) {
        evaluate(sensors);
        if (route.selection.following()) return route.selection.goal();
        if (goal == null || endMode()) return null;
        List<HunterGroundPoint> path = new ArrayList<>(List.of(new HunterGroundPoint(sensors.x(), sensors.z())));
        if (goal.centered() != null) {
            for (long cell : goal.centered().path()) path.add(center(cell));
        } else {
            for (long cell : found.path().subList(0, goal.index())) path.add(center(cell));
            path.add(center(goal.cell()));
        }
        return new HunterFollowGoal(HunterGoalSource.AHEAD, List.copyOf(path));
    }

    BlockPos destination(BlockPos proposed, Sensors sensors) {
        rememberRejection();
        if (destination != null && route.blockedFlightControlRequired(sensors)
            && route.rejectedFlight(destination) == null && route.flightTargetAllowed(destination)) return destination;
        noteFlight(sensors);
        renewAfterFailure();
        if (relaunchPending && destination != null && !route.outputs.completedElytra(destination)) relaunchPending = false;
        boolean finished = !relaunchPending && (destinationCompleted(sensors) || landedAfterFlight(sensors));
        boolean completed = finished && withinZone(sensors);
        if (finished && !completed) {
            missEpisode(sensors);
            return null;
        }
        if (completed) reached.computeIfAbsent(memory, key -> new HashSet<>()).add(cellOf(destination));
        if (proposed != null && unavailable(cellOf(proposed))) proposed = null;
        if (!completed && groundCommandHeld(sensors)) return destination;
        if (proposed != null) return adopt(proposed);
        if (destination != null && !unavailable(cellOf(destination)) && !completed
            && (route.baritone.elytraActive() || route.outputs.launchedElytra(destination))) {
            return destination;
        }
        return destination = null;
    }

    private void renewAfterFailure() {
        if (!failedGoal || destination == null) {
            failedEnded = false;
            return;
        }
        if (route.outputs.completedElytra(destination)) failedEnded = true;
        else if (failedEnded) failedGoal = flewToDestination = failedEnded = false;
    }

    private BlockPos adopt(BlockPos proposed) {
        if (destination != null && proposed.getX() == destination.getX() && proposed.getZ() == destination.getZ()
            && proposed.getY() < destination.getY() + HunterAirApproach.RETARGET_HEIGHT) return destination;
        if (!proposed.equals(destination)) flewToDestination = failedGoal = failedEnded = false;
        return destination = proposed.toImmutable();
    }

    private void noteFlight(Sensors sensors) {
        if (destination == null) return;
        if (sensors.gliding()) flewToDestination = true;
        if (flewToDestination && sensors.gliding() && !route.baritone.elytraActive() && route.outputs.launchedElytra(destination)) failedGoal = true;
    }

    private boolean landedAfterFlight(Sensors sensors) {
        return destination != null && flewToDestination && !failedGoal && sensors.onGround() && !sensors.gliding()
            && !route.baritone.elytraActive() && route.outputs.completedElytra(destination);
    }

    private boolean destinationCompleted(Sensors sensors) {
        return destination != null && !failedGoal && sensors.onGround() && !sensors.gliding() && route.outputs.completedElytra(destination)
            && Math.hypot(sensors.x() - destination.getX(), sensors.z() - destination.getZ()) <= margin;
    }

    private boolean groundCommandHeld(Sensors sensors) {
        return destination != null && sensors.onGround() && !sensors.gliding() && !unavailable(cellOf(destination))
            && route.outputs.launchedElytra(destination);
    }

    void noteFlightFailure() {
        if (destination == null || memory == null) return;
        failedGoal = true;
        long cell = cellOf(destination);
        int count = countFailure(cell);
        route.runtime.log("PILOT_FLIGHT_FAILURE goal=" + destination.toShortString() + " attempts=" + count);
        if (count >= FLIGHT_FAILURES_PER_GOAL) refused.computeIfAbsent(memory, key -> new HashSet<>()).add(cell);
    }

    private void rememberRejection() {
        if (destination != null && memory != null && route.rejectedFlight(destination) != null)
            refused.computeIfAbsent(memory, key -> new HashSet<>()).add(cellOf(destination));
    }

    private void awaitPerception() {
        perceptionPending = true;
        endConfirmed = false;
        followCandidate = null;
    }

    private boolean unavailable(long cell) {
        return refused.getOrDefault(memory, Set.of()).contains(cell) || isReached(cell)
            || route.rejectedFlight(route.navigation.point(cell, route.player.feet().getY())) != null;
    }

    private boolean isReached(long cell) { return reached.getOrDefault(memory, Set.of()).contains(cell); }

    private boolean tipInsideMargin(HunterCourse course) {
        return HunterPolyline.point(course.end()).distanceTo(player) * CELL_BLOCKS <= margin;
    }

    private boolean reviseDeadEnd(HunterCourse course, Set<Long> selectedLine) {
        int index = course.index();
        int limit = (int) Math.ceil(extensionRules(selectedLine).reach());
        List<Long> removed = new ArrayList<>();
        for (int cut = 1; cut <= limit && course.line().size() > 2; cut++) {
            removed.addAll(0, course.cutBack(1));
            HunterCourseSearch.Found found = search.extend(course, extensionRules(selectedLine));
            if (found.chain().isEmpty() || removed.contains(found.chain().getFirst())) continue;
            course.extend(found.chain(), found.open());
            noteAppend(found);
            return true;
        }
        course.restore(removed, index);
        return false;
    }

    private void extendCourse() {
        HunterCourse course = route.course;
        if (!seedCourse(course)) return;
        course.advance(player, grid.trailMap.width() / 2);
        if (route.clockTick - extendedAt >= PASS_TICKS) {
            extendedAt = route.clockTick;
            extendAhead(course);
        }
        course.advance(player, grid.trailMap.width() / 2);
    }

    private void extendAhead(HunterCourse course) {
        Set<Long> selectedLine = selectedFlightLine();
        int walked = 0;
        for (int segment = 0; segment < radius * 2; segment++) {
            walked++;
            HunterCourseSearch.Found found = search.extend(course, extensionRules(selectedLine));
            searchRefusals.add(found.refusals() + " appended=" + found.chain().size() + " open=" + found.open());
            course.extend(found.chain(), found.open());
            if (found.chain().isEmpty()) {
                if (segment == 0 && found.deadEnd() && tipInsideMargin(course) && reviseDeadEnd(course, selectedLine)) continue;
                break;
            }
            noteAppend(found);
        }
        route.noteTiming(HunterMeasurements::walks, walked);
    }

    private void noteAppend(HunterCourseSearch.Found found) {
        route.runtime.log("COURSE_APPEND tick=" + route.clockTick + " size=" + route.course.line().size() + " " + found.choice());
    }

    private boolean seedCourse(HunterCourse course) {
        if (!course.empty() && course.belongsTo(branch)) return true;
        Long seed = branchSeed();
        if (seed == null) return continuesLostBranch(course);
        course.seed(branch, seed);
        return true;
    }

    private Long branchSeed() {
        HunterTrailMap.Branch selected = grid.trailMap.branch(branch);
        return selected == null ? null : selected.line().stream().filter(cell -> cell(cell).trail())
            .min(Comparator.comparingDouble(cell -> HunterPolyline.point(cell).distanceTo(player))).orElse(null);
    }

    private boolean continuesLostBranch(HunterCourse course) {
        return !course.empty() && grid.trailMap.branch(course.branchId()) == null;
    }

    private Set<Long> selectedFlightLine() {
        HunterMapView view = route.modernTrail == null ? null : route.modernTrail.view();
        return view == null ? Set.of() : new HashSet<>(view.flightLine(LOOKAHEAD_CELLS));
    }

    private HunterCourseSearch.Rules extensionRules(Set<Long> selectedLine) {
        HunterTrailExclusions exclusions = route.trailExclusions();
        HunterCourseSearch.Cells cells = courseCells(selectedLine, exclusions);
        HunterCourseSearch.Progress progress = new HunterCourseSearch.Progress(cell -> !behind(cell), this::initialStep, this::senseGain);
        return new HunterCourseSearch.Rules(cells, progress, cellOf(player),
            Math.max(1, (int) Math.ceil(grid.trailMap.width() / 2)), grid.trailMap.width() / 2 + 1);
    }

    private boolean initialStep(long cell) {
        if (route.course.line().size() != 1) return true;
        double gain = senseGain(cell);
        return Double.isNaN(gain) || gain > CURSOR_EPSILON;
    }

    private double senseGain(long cell) {
        return route.course.index() == 0 ? branchGain(cell) : travelGain(cell);
    }

    private double travelGain(long cell) {
        double heading = grid.trailMap.travelHeading();
        if (!Double.isFinite(heading)) return Double.NaN;
        HunterGroundPoint tip = HunterPolyline.point(route.course.end());
        HunterGroundPoint to = HunterPolyline.point(cell);
        return (to.x() - tip.x()) * Math.cos(heading) + (to.z() - tip.z()) * Math.sin(heading);
    }

    private double branchGain(long cell) {
        List<Long> selected = grid.trailMap.courseLine();
        if (selected.size() < 2) return Double.NaN;
        HunterGroundPoint seed = HunterPolyline.point(route.course.line().getFirst());
        int at = Math.min((int) HunterPolyline.project(selected, seed).cursor(), selected.size() - 2);
        HunterGroundPoint from = HunterPolyline.point(selected.get(at));
        HunterGroundPoint next = HunterPolyline.point(selected.get(at + 1));
        HunterGroundPoint to = HunterPolyline.point(cell);
        return (to.x() - seed.x()) * (next.x() - from.x()) + (to.z() - seed.z()) * (next.z() - from.z());
    }

    private HunterCourseSearch.Cells courseCells(Set<Long> selectedLine, HunterTrailExclusions exclusions) {
        return new HunterCourseSearch.Cells(this::cell,
            cell -> !exclusions.forbidden(cell) && (route.course.contains(cell) || grid.trailMap.owner(cell) == null
                || Objects.equals(grid.trailMap.owner(cell), branch) || selectedLine.contains(cell)),
            this::flown, exclusions::allowedStep);
    }

    private boolean behind(long cell) {
        List<Long> course = route.course.line();
        if (course.size() < 2) return false;
        int first = route.course.index();
        int last = Math.min(course.size(), first + PROJECTION_WINDOW_CELLS + 1);
        double cursor = first + HunterPolyline.project(course.subList(first, last), player).cursor();
        List<Long> passed = course.subList(0, Math.min(course.size(), (int) Math.ceil(cursor) + 1));
        HunterPolyline.Projection there = HunterPolyline.project(passed, HunterPolyline.point(cell));
        return there.cursor() < cursor - CURSOR_EPSILON && there.distance() <= grid.trailMap.width() / 2 + 1
            && grid.trailMap.followed(cell, grid.trailMap.width() + 2);
    }

    private boolean flown(long cell) { return grid.trailMap.followed(cell, grid.trailMap.width()); }
    private HunterCellKnowledge cell(long cell) {
        return knowledge.computeIfAbsent(cell, key -> route.navigation.knowledge(grid, route.dimension(), key));
    }
    private static long cellOf(HunterGroundPoint point) { return HunterCell.key((int) Math.floor(point.x()), (int) Math.floor(point.z())); }
    private static long cellOf(BlockPos point) { return HunterCell.key(point.getX() >> 4, point.getZ() >> 4); }
    private static HunterGroundPoint center(long cell) {
        HunterGroundPoint point = HunterPolyline.point(cell);
        return new HunterGroundPoint(point.x() * CELL_BLOCKS, point.z() * CELL_BLOCKS);
    }
}
