package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingRun;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkipMemory;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchChoice;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineRun;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionRun;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterAcquisition;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilotCourse;
import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilotExits;
import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilotGoals;
import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilotPosition;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExit;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontTerrain;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterKnownFollow;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailFronts;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public final class HunterPilotOrders {
    private final HunterPilotPosition position;
    private final HunterPilotGoals goalsRun;
    private final HunterPilotExits exitsRun;
    private final HunterRouteRuntime runtime;
    private final HunterRouteSession session;
    private final HunterNavigation navigation;
    private final HunterAcquisition acquisition;
    private final HunterSelectionRun selection;
    private final HunterBranchRequests requests;
    private final HunterLineRun lineRun;
    private final HunterBranchRun branch;
    private final HunterPlayerView player;
    private final HunterBranchChoice choice;
    private final HunterSearchSlots search;
    private final HunterSettings settings;
    private final HunterSkipMemory skipMemory;
    private final HunterCrossingRun crossingRun;
    private final HunterPassageZones passageZones;

    private String forced;

    private String forcedBranch;

    private String orderLeftFront;

    private long clickTarget = NO_FRONT;

    private String clickOrder;

    private String orderNote = "";

    private boolean orderHeld;

    private final Set<HunterMapOrders.Order> waitingNoted = Collections.newSetFromMap(new IdentityHashMap<>());

    private boolean deferOrders() {
        boolean acquisitionNotWaiting = (branch.lastKnown() != null || acquisition.settled()
            || search.active() || branch.frontierChosen() || lineRun.lineActive());
        if (acquisitionNotWaiting) acquisition.closeStartWindow();
        return acquisition.startWindowOpen();
    }

    public void applyMapOrders() {
        String server = runtime.world().server();
        boolean waiting = deferOrders();
        if (!waiting) waitingNoted.clear();
        List<HunterMapOrders.Order> held = new ArrayList<>();
        for (HunterMapOrders.Order order : HunterMapOrders.drain(server)) {
            if (order.selection()) { held.add(order); continue; }
            if (order.kind() == HunterMapOrders.Kind.FORGET_POINT || order.kind() == HunterMapOrders.Kind.FORGET_VISIBLE) { forget(server, order); continue; }
            if (selection.active()) { held.add(order); continue; }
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
                    if (resumedForOrder(order.dimension() + ":cell:" + HunterExitRegistry.text(order.cell()))) goCell(order.dimension(), order.cell(),
                        order.exits().isEmpty() ? null : order.exits().getFirst());
                }
                case CROSS_PORTAL -> crossingOrders.crossOrder(order);
                case CROSS_CELL -> {
                    if (resumedForOrder(order.dimension() + ":cross-cell:" + HunterExitRegistry.text(order.cell()), true)) crossingOrders.crossCellOrder(order);
                }
                case CANCEL -> {
                    lineRun.cancelLine();
                    clearClick("cancel");
                    cancelOrder();
                    crossingOrders.cancelCrossingByUser();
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
        String label;
        if (order.kind() == HunterMapOrders.Kind.CROSS_PORTAL) {
            label = "cross portal";
        } else {
            if (order.kind() == HunterMapOrders.Kind.CROSS_CELL) {
                label = "cross here";
            } else {
                if (order.kind() == HunterMapOrders.Kind.GO_POINT || order.kind() == HunterMapOrders.Kind.GO_CELL) {
                    label = "go to point";
                } else {
                    label = null;
                }
            }
        }
        if (label == null) return;
        runtime.log("MAP_ORDER kind=" + order.kind().label + " state=waiting reason=not following a trail yet");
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
        runtime.log("MAP_ORDER kind=" + order.kind().label + " points=" + forgotten);
    }

    private boolean resumedForOrder(String id) { return resumedForOrder(id, false); }

    private boolean resumedForOrder(String id, boolean cross) {
        if (lineRun.lineActive()) {
            refuseOrder(id, "busy: flying the crossing line", cross);
            return false;
        }
        if (cross || branch.following()) return true;
        boolean parked = requests.requestParked();
        if (parked && requests.resumeFollowing()) return true;
        refuseOrder(id, orderResumeRefusal(parked), cross);
        return false;
    }

    private void refuseOrder(String id, String reason, boolean cross) {
        if (!cross) {
            refuseClick(id, reason);
            return;
        }
        crossingOrders.refuseOrder(id, reason);
    }

    private void goCell(HunterDimension dimension, long cell, String branch) {
        String id = dimension + ":cell:" + HunterExitRegistry.text(cell);
        String refusal = dimension != session.dimension() ? "other-dimension" : navigation.trailExclusions().forbidden(cell) ? "toward-highway" : null;
        if (refusal != null) refuseClick(id, refusal);
        else if (!navigation.trailCell(cell)) exploreToward(id, cell);
        else {
            String user = exits.registerUser(dimension, cell);
            clearClick("replaced");
            replaceOrder(user);
            crossingOrders.cancelCrossing();
            forced = user;
            forcedBranch = branch;
        }
    }

    public void exploreToward(String id, long click) {
        exploreToward(id, click, null);
    }

    public void exploreToward(String id, long click, String earlierRefusal) {
        long here = HunterPilotCourse.cellOf(position.point());
        HunterExit best = null;
        for (HunterExit exit : exits.open(session.dimension())) {
            if (exit.status() != HunterExit.Status.EXPLORE || HunterExitRegistry.user(exit)) continue;
            int gap = HunterFrontPath.cellsApart(exit.attach(), click);
            boolean closerExit = (best == null || gap < HunterFrontPath.cellsApart(best.attach(), click)
                || gap == HunterFrontPath.cellsApart(best.attach(), click) && HunterFrontPath.cellsApart(exit.attach(), here) < HunterFrontPath.cellsApart(best.attach(), here));
            if (closerExit) best = exit;
        }
        boolean player = best == null || HunterFrontPath.cellsApart(here, click) <= HunterFrontPath.cellsApart(best.attach(), click);
        boolean fronts = goalsRun.frontPlan().outcome() == HunterFrontPath.Outcome.FRONT || goalsRun.frontPlan().outcome() == HunterFrontPath.Outcome.REACH;
        if (player && !fronts && best == null) {
            refuseClick(id, (earlierRefusal == null ? "" : earlierRefusal + ", ") + "no open trail end to explore from");
            return;
        }
        cancelOrder();
        crossingOrders.cancelCrossing();
        clearClick("replaced");
        clickTarget = click;
        clickOrder = id;
        runtime.log("CLICK_HEADING set target=" + (player ? "player" : best.id()));
        if (player) noteOrder(id, "accepted", "exploring toward click");
        else {
            forced = best.id();
            forcedBranch = null;
            noteOrder(forced, "accepted", "");
        }
    }

    public void clearClick(String reason) {
        if (clickTarget == NO_FRONT) return;
        clickTarget = NO_FRONT;
        clickOrder = null;
        runtime.log("CLICK_HEADING cleared reason=" + reason);
    }

    private void endClick(String message) {
        noteOrder(clickOrder, "done", message);
        clearClick(message.equals("click in view") ? "in-view" : "no-trail");
    }

    public double clickHeading() {
        if (clickTarget == NO_FRONT || forced != null) return Double.NaN;
        return Math.atan2(HunterCell.z(clickTarget) - navigation.z(), HunterCell.x(clickTarget) - navigation.x());
    }

    public void controlClick(HunterFrontPath.Found raw, long here, HunterFrontTerrain terrain) {
        if (clickTarget == NO_FRONT || forced != null) return;
        if (!clickOrder.startsWith(session.dimension() + ":")) clearClick("dimension");
        else if (HunterFrontPath.cellsApart(here, clickTarget) <= HunterTrailFronts.radius(position.grid(), player.viewDistance())) endClick("click in view");
        else if (raw.outcome() == HunterFrontPath.Outcome.CLOSED && exitsRun.followKnown(here, terrain, "closed", false).isEmpty()) endClick("no more trail toward the click");
    }

    private void goOrder(String id) {
        HunterExit exit = exits.byId(id).orElse(null);
        String refusal = exit == null ? "unknown-point" : exit.dimension() != session.dimension() ? "other-dimension" : !exit.open() ? "closed" : null;
        if (refusal != null) refuseClick(id, refusal);
        else {
            clearClick("replaced");
            replaceOrder(id);
            crossingOrders.cancelCrossing();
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
        if (id.equals(exitsRun.returning())) exitsRun.endReturn("order-cancelled");
        releaseUser(id);
        noteOrder(id, "cancelled", "");
    }

    public void cancelMapOrder() {
        cancelOrder();
        clearClick("replaced by selection");
        crossingOrders.cancelCrossing();
        known.clear();
        if (exitsRun.returning() != null) exitsRun.endReturn("selection");
    }

    private void driveOrder() {
        crossingOrders.driveCrossing();
        if (forced == null) {
            if (!crossingOrders.active() && !orderHeld && !selection.active()) HunterMapOrders.release(runtime.world().server());
            return;
        }
        if (exits.byId(forced).filter(HunterExit::open).isEmpty()) {
            finishOrder(forced, "refused", "closed");
            return;
        }
        String busy = requests.orderBusy();
        noteOrder(forced, busy == null ? "accepted" : "waiting", busy == null ? "" : busy);
        if (busy == null && exitsRun.returning() != null && !exitsRun.returning().equals(forced)) exitsRun.endReturn("order-preempted");
    }

    private void releaseUser(String id) {
        if (exits.byId(id).filter(HunterExitRegistry::user).isPresent()) exits.close(id, "user-done");
    }

    public boolean forcedActive() { return forced != null && requests.orderBusy() == null; }

    private void orientOnArrival(String branchId) {
        HunterTrailMap.Branch branch = position.grid().trailMap().branch(branchId);
        if (branch == null) return;
        Optional<HunterExit> left = orderLeftFront == null ? Optional.empty() : exits.byId(orderLeftFront);
        long end = NO_FRONT;
        for (String suffix : List.of(":A", ":B")) {
            HunterFrontier open = position.grid().frontier().get(branchId + suffix);
            if (open == null || choice.ledger().ended(session.dimension(), open.id())) continue;
            if (left.isPresent() && left.get().overlaps(List.of(open.target()))) continue;
            if (end == NO_FRONT || HunterFrontPath.cellsApart(open.target(), HunterPilotCourse.cellOf(position.point())) > HunterFrontPath.cellsApart(end,
                HunterPilotCourse.cellOf(position.point()))) end = open.target();
        }
        if (end != NO_FRONT) position.grid().trailMap().orient(branchId, end);
    }

    public void finishOrder(String id, String state, String reason) {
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

    public void dropOrder(String id) {
        forced = null;
        forcedBranch = null;
        orderLeftFront = null;
        releaseUser(id);
    }

    private void refuseClick(String id, String reason) {
        runtime.log("MAP_ORDER kind=go-point exit=" + id + " state=refused reason=" + reason + (forced != null ? ";previous-order-kept" : ""));
        HunterMapOrders.go(runtime.world().server(), "go to point: refused: " + reason + (forced != null ? "; previous order kept" : ""), forced != null);
    }

    public void noteOrder(String id, String state, String reason) {
        String key = id + ":" + state + ":" + reason;
        if (key.equals(orderNote)) return;
        orderNote = key;
        runtime.log("MAP_ORDER kind=go-point exit=" + id + " state=" + state + " reason=" + (reason.isEmpty() ? "none" : reason));
        HunterMapOrders.go(runtime.world().server(), "go to point: " + (reason.isEmpty() ? state : state + ": " + reason),
            state.equals("accepted") || state.equals("waiting"));
    }

    private static final long NO_FRONT = Long.MIN_VALUE;
    private final HunterExitRegistry exits;
    private final HunterKnownFollow known;
    private final HunterPilotCrossingOrders crossingOrders;


    public HunterPilotCrossingOrders crossings() {
        return crossingOrders;
    }

    public String requestedExit() {
        return forced;
    }

    public String departedFront() {
        return orderLeftFront;
    }

    public boolean exploringClick() {
        return clickTarget != NO_FRONT;
    }

    public void departFront(String id) {
        orderLeftFront = id;
    }

    public void leaveFront(String id) {
        if (id.equals(orderLeftFront)) orderLeftFront = null;
    }


    private String orderResumeRefusal(boolean parked) {
        if (!acquisition.acquired()) {
            return "not following a trail yet";
        }
        if (parked) {
            return "no trail to resume from";
        }
        if (branch.frontierChosen()) {
            return "busy: transit to a frontier";
        }
        if (acquisition.returningToAnchor()) {
            return "busy: anchor return";
        }
        return "busy: not following a trail";
    }


    public HunterPilotOrders(HunterPilotPosition position, HunterPilotGoals goalsRun, HunterPilotExits exitsRun,
                             HunterRouteRuntime runtime, HunterRouteSession session, HunterNavigation navigation,
                             HunterAcquisition acquisition, HunterSelectionRun selection, HunterBranchRequests requests,
                             HunterLineRun lineRun, HunterBranchRun branch, HunterPlayerView player, HunterBranchChoice choice,
                             HunterSearchSlots search, HunterSettings settings, HunterSkipMemory skipMemory, HunterCrossingRun crossingRun,
                             HunterPassageZones passageZones) {
        this.position = position;
        this.goalsRun = goalsRun;
        this.exitsRun = exitsRun;
        this.runtime = runtime;
        this.session = session;
        this.navigation = navigation;
        this.acquisition = acquisition;
        this.selection = selection;
        this.requests = requests;
        this.lineRun = lineRun;
        this.branch = branch;
        this.player = player;
        this.choice = choice;
        this.search = search;
        this.settings = settings;
        this.skipMemory = skipMemory;
        this.crossingRun = crossingRun;
        this.passageZones = passageZones;
        exits = exitsRun.registry();
        known = exitsRun.known();
        crossingOrders = new HunterPilotCrossingOrders(position::grid, this::cancelOrder, this::clearClick, skipMemory, crossingRun,
            session, lineRun, navigation, runtime, player, passageZones, requests, settings);
    }

}
