package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.Map;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingRun;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkipMemory;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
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
import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilotPosition;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExit;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterKnownFollow;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailFronts;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

public final class HunterPilotOrders {
    private static final String SELECTION_APPROACH = ":selection-approach:";
    private final HunterPilotPosition position;
    private final HunterPilotExits exitsRun;
    private final HunterRouteRuntime runtime;
    private final HunterRouteSession session;
    private final HunterNavigation navigation;
    private final HunterAcquisition acquisition;
    private final HunterSelectionRun selection;
    private final HunterBranchRequests requests;
    private final HunterLineRun lineRun;
    private final HunterLineVisitOrders visits;
    private final HunterBranchRun branch;
    private final HunterPlayerView player;
    private final HunterSearchSlots search;
    private final HunterSettings settings;
    private final HunterSkipMemory skipMemory;
    private final HunterCrossingRun crossingRun;
    private final HunterPassageZones passageZones;

    private String forced;

    private String orderLeftFront;

    private final HunterDirectOrder direct = new HunterDirectOrder();

    private String orderNote = "";

    private boolean orderHeld;

    private final Set<HunterMapOrders.Order> heldNoted = Collections.newSetFromMap(new IdentityHashMap<>());

    private final Map<HunterMapOrders.Order, Integer> regionWaits = new IdentityHashMap<>();
    private final Set<HunterMapOrders.Order> waitingNoted = Collections.newSetFromMap(new IdentityHashMap<>());

    private boolean deferOrders() {
        boolean acquisitionNotWaiting = (branch.lastKnown() != null || acquisition.settled()
            || search.active() || branch.frontierChosen() || lineRun.lineActive());
        if (acquisitionNotWaiting) acquisition.closeStartWindow();
        return acquisition.startWindowOpen();
    }

    private boolean regionWaiting(HunterMapOrders.Order order) {
        boolean resident = regionLoaded(order);
        return HunterLoadWait.waiting(resident, resident ? 0 : regionWaits.merge(order, 1, Integer::sum));
    }

    private boolean regionLoaded(HunterMapOrders.Order order) {
        return runtime.regions().regionReadyPinned(order.dimension(), HunterCell.x(order.cell()) * 16.0 + 8, HunterCell.z(order.cell()) * 16.0 + 8);
    }

    public void applyMapOrders() {
        if (exitsRun.areaEnded()) return;
        String notReady = !session.stateRestored() ? "state restoration pending" : position.grid() == null ? "terrain memory not loaded"
            : position.point() == null ? "position unknown" : null;
        if (notReady != null) {
            holdAll(notReady);
            return;
        }
        String server = runtime.world().server();
        var view = HunterMapOrders.areaView(server);
        if (session.area() != null && view != null && view.eligible() < 0) publishAreaCounts(server);
        boolean waiting = deferOrders();
        if (!waiting) waitingNoted.clear();
        List<HunterMapOrders.Order> held = new ArrayList<>();
        for (HunterMapOrders.Order order : HunterMapOrders.drain(server)) {
            if (exitsRun.areaEnded()) { held.add(order); continue; }
            if (order.kind() == HunterMapOrders.Kind.CANCEL_AREA) {
                int remaining = session.area() == null ? 0 : exitsRun.remainingAreaExits();
                session.cancelArea();
                HunterMapOrders.hideArea(server);
                runtime.log("AREA_END result=cancelled remaining=" + remaining + " unreachable=0");
                continue;
            }
            if (order.kind() == HunterMapOrders.Kind.EXPLORE_AREA) {
                if (held.stream().anyMatch(previous -> previous.kind() == HunterMapOrders.Kind.CANCEL)) held.add(order);
                else exploreArea(server, order.area());
                continue;
            }
            if (order.kind() == HunterMapOrders.Kind.LAND) { held.add(order); continue; }
            if (order.selection()) { acquisition.clearViewStart(); held.add(order); continue; }
            if (order.kind() == HunterMapOrders.Kind.FORGET_POINT || order.kind() == HunterMapOrders.Kind.FORGET_VISIBLE) { forget(server, order); continue; }
            if (order.kind() == HunterMapOrders.Kind.ADD_VISIT || order.kind() == HunterMapOrders.Kind.REMOVE_VISIT) { visits.apply(order); continue; }
            if (selection.active()) {
                held.add(order);
                noteHeld(order, "selection active");
                continue;
            }
            if (order.kind() == HunterMapOrders.Kind.CROSS_LOOK && requests.obsidianHold().current().kind() == HunterObsidianHold.Kind.HOLD) {
                held.add(order);
                noteHeld(order, "regear-for-obsidian");
                continue;
            }
            if (order.kind() == HunterMapOrders.Kind.CROSS_LOOK && regionWaiting(order)) {
                held.add(order);
                noteHeld(order, "region of the cell not loaded");
                continue;
            }
            if (order.kind() == HunterMapOrders.Kind.CROSS_LOOK && !regionLoaded(order)) {
                crossingOrders.refuseOrder(order.dimension() + ":cross-cell:" + HunterExitRegistry.text(order.cell()), "region of the cell could not be loaded in time");
                regionWaits.remove(order);
                continue;
            }
            if (waiting && order.kind() != HunterMapOrders.Kind.CANCEL && !(goesDirect(order) && directAllowed())) {
                held.add(order);
                noteWaiting(server, order);
                continue;
            }
            if (order.kind() != HunterMapOrders.Kind.CANCEL) acquisition.clearViewStart();
            switch (order.kind()) {
                case GO_POINT -> {
                    if (directAllowed() || resumedForOrder(order.exits().getFirst())) {
                        goOrder(order.exits().getFirst());
                    }
                }
                case GO_CELL -> {
                    if (directAllowed() || resumedForOrder(order.dimension() + ":cell:" + HunterExitRegistry.text(order.cell()))) {
                        goCell(order.dimension(), order.cell(), order.exits().isEmpty() ? null : order.exits().getFirst());
                    }
                }
                case CROSS_LOOK -> {
                    if (resumedForOrder(order.dimension() + ":cross-look:" + HunterExitRegistry.text(order.cell()), true)) {
                        crossingOrders.crossLookOrder(order);
                    }
                }
                case CANCEL -> {
                    exitsRun.cancelArea();
                    HunterMapOrders.hideArea(server);
                    if (held.removeIf(landOrder -> landOrder.kind() == HunterMapOrders.Kind.LAND)) {
                        runtime.log("LAND_ORDER state=cancelled");
                        HunterMapOrders.ended(server, "land: cancelled");
                    }
                    lineRun.detour().release("cancelled");
                    lineRun.cancelLine();
                    cancelOrder();
                    crossingOrders.cancelCrossingByUser();
                }
                default -> forget(server, order);
            }
        }
        HunterMapOrders.requeue(server, held);
        orderHeld = !held.isEmpty();
        if (held.isEmpty()) heldNoted.clear();
        driveOrder();
    }

    private void exploreArea(String server, HunterExplorationArea area) {
        String refusal = areaRefusal(area);
        if (refusal != null) {
            runtime.log("AREA_REFUSED reason=" + refusal);
            HunterMapOrders.areaResult(server, HunterOrderState.REFUSED, refusal);
            return;
        }
        session.installArea(area);
        if (search.active()) search.end("EXPLORE_AREA");
        if (forced != null && exits.byId(forced).filter(exit -> !exits.inArea(exit)).isPresent())
            finishOrder(forced, HunterOrderState.REFUSED, "outside-area");
        if (direct.active() && (session.outsideArea(session.dimension(), direct.cell())
            || exits.byId(direct.id()).filter(exit -> !exits.inArea(exit)).isPresent()))
            finishDirect(HunterOrderState.REFUSED, "outside-area");
        HunterMapOrders.showArea(server, area);
        publishAreaCounts(server);
        var bounds = area.bounds();
        runtime.log("AREA_START dimension=" + area.dimension() + " min=" + bounds.minX() + "," + bounds.minZ()
            + " max=" + bounds.maxX() + "," + bounds.maxZ());
        HunterMapOrders.areaResult(server, HunterOrderState.ACCEPTED, "");
    }

    private void publishAreaCounts(String server) {
        HunterMapOrders.areaCounts(server, session.area(), exitsRun.remainingAreaExits(), exits.outside(session.dimension()));
    }

    private String areaRefusal(HunterExplorationArea area) {
        if (area == null) return "missing-area";
        if (area.dimension() != session.dimension() || area.dimension() != runtime.world().dimension()) return "other-dimension";
        return area.contains(player.feet()) ? null : "outside-area";
    }

    private static boolean goesDirect(HunterMapOrders.Order order) {
        return order.kind() == HunterMapOrders.Kind.GO_POINT || order.kind() == HunterMapOrders.Kind.GO_CELL;
    }

    private boolean directAllowed() { return !lineRun.lineActive() && !branch.following() && !requests.requestParked(); }

    private void holdAll(String reason) {
        String server = runtime.world().server();
        List<HunterMapOrders.Order> pending = HunterMapOrders.drain(server);
        pending.stream().filter(order -> order.kind() != HunterMapOrders.Kind.LAND).forEach(order -> noteHeld(order, reason));
        HunterMapOrders.requeue(server, pending);
    }

    private void noteHeld(HunterMapOrders.Order order, String reason) {
        if (!heldNoted.add(order)) return;
        runtime.log("MAP_ORDER kind=" + order.kind().label + " state=held reason=" + reason);
    }

    private void noteWaiting(String server, HunterMapOrders.Order order) {
        if (!waitingNoted.add(order)) return;
        String label;
        if (order.kind() == HunterMapOrders.Kind.CROSS_LOOK) label = "cross here and look";
        else if (order.kind() == HunterMapOrders.Kind.GO_POINT || order.kind() == HunterMapOrders.Kind.GO_CELL) label = "go to point";
        else label = null;
        if (label == null) return;
        runtime.log("MAP_ORDER kind=" + order.kind().label + " state=waiting reason=not following a trail yet");
        HunterMapOrders.running(server, label + ": waiting: not following a trail yet");
    }

    private void forget(String server, HunterMapOrders.Order order) {
        int forgotten = 0;
        for (String id : order.exits()) {
            if (direct.active() && direct.id().equals(id)) finishDirect(HunterOrderState.CANCELLED, "point forgotten");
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

    private void aim(long target) {
        acquisition.aimMission(HunterPilotCourse.cellOf(position.point()), target, "order-cell");
    }

    private String cellRefusal(HunterDimension dimension, long cell) {
        if (dimension != session.dimension()) return "other-dimension";
        if (session.outsideArea(dimension, cell)) return "outside-area";
        return navigation.trailExclusions().forbidden(cell) ? "toward-highway" : null;
    }

    private void goCell(HunterDimension dimension, long cell, String branch) {
        String id = dimension + ":cell:" + HunterExitRegistry.text(cell);
        String refusal = cellRefusal(dimension, cell);
        if (refusal == null) aim(cell);
        if (refusal != null) refuseClick(id, refusal);
        else if (!navigation.trailCell(cell)) flyDirect(id, cell, null);
        else {
            String user = exits.registerUser(dimension, cell);
            replaceOrder(user);
            crossingOrders.cancelCrossing();
            beginDirect(user, cell, branch);
        }
    }

    private void flyDirect(String id, long cell, String branch) {
        lineRun.detour().yieldToOrder();
        cancelOrder();
        crossingOrders.cancelCrossing();
        beginDirect(id, cell, branch);
    }

    private void beginDirect(String id, long cell, String branchId) {
        search.end("DIRECT_ORDER");
        direct.begin(id, cell, branchId);
        noteOrder(id, HunterOrderState.ACCEPTED, "direct flight to the click");
    }

    public void flyDirectToUserPoint() {
        String id = forced;
        long cell = exits.byId(id).orElseThrow().attach();
        forced = null;
        orderLeftFront = null;
        beginDirect(id, cell, null);
    }

    public boolean directTargets(long cell) { return direct.active() && direct.cell() == cell; }

    public boolean directActive() { return direct.active(); }

    public long directCell() { return direct.cell(); }

    public boolean directLanding() { return direct.active() && direct.landing(); }

    public void refuseDirectLanding(String reason) {
        if (!direct.active() || !direct.landing()) return;
        runtime.log("FLY_HERE state=refused reason=" + reason);
        finishDirect(HunterOrderState.REFUSED, reason);
    }

    public int noteDirectFarArrival() { return direct.noteFarArrival(); }

    public void beginDirectLanding() {
        direct.beginLanding();
        noteOrder(direct.id(), HunterOrderState.ACCEPTED, "landing at the point");
    }

    public String directBranch() { return direct.branch(); }

    public String directId() { return direct.id(); }

    public Double directExitHeading() {
        if (!direct.active()) return null;
        HunterExit exit = exits.byId(direct.id()).filter(known -> !HunterExitRegistry.user(known)).orElse(null);
        return exit == null ? null : Math.atan2(HunterCell.z(exit.entry()) - HunterCell.z(exit.attach()), HunterCell.x(exit.entry()) - HunterCell.x(exit.attach()));
    }

    public void finishDirect(HunterOrderState state, String reason) {
        String id = direct.id();
        direct.clear();
        releaseUser(id);
        noteOrder(id, state, reason);
    }

    public void cancelDirect(String reason) {
        if (direct.active()) finishDirect(HunterOrderState.CANCELLED, reason);
    }

    private void driveDirect() {
        if (!direct.active()) return;
        if (!direct.id().startsWith(session.dimension() + ":")) finishDirect(HunterOrderState.CANCELLED, "dimension");
    }

    public boolean directInView() { return direct.active() && cellInView(direct.cell()); }

    public boolean cellInView(long cell) {
        return position.point() != null && position.grid() != null
            && HunterFrontPath.cellsApart(HunterPilotCourse.cellOf(position.point()), cell) <= HunterTrailFronts.radius(position.grid(), player.viewDistance());
    }

    public void approachSelection(long cell) {
        lineRun.detour().yieldToOrder();
        cancelOrder();
        crossingOrders.cancelCrossing();
        beginDirect(session.dimension() + SELECTION_APPROACH + HunterExitRegistry.text(cell), cell, null);
    }

    public boolean selectionApproachActive() { return direct.active() && direct.id().contains(SELECTION_APPROACH); }

    public void cancelSelectionApproach() { if (selectionApproachActive()) finishDirect(HunterOrderState.CANCELLED, "land"); }

    private HunterExit restoredUserExit(String id) {
        java.util.OptionalLong cell = HunterExitRegistry.userCell(id);
        HunterDimension dimension = HunterExitRegistry.userDimension(id);
        if (cell.isEmpty() || dimension == null) return null;
        exits.registerUser(dimension, cell.getAsLong());
        runtime.log("GO_POINT_RESTORED id=" + id);
        return exits.byId(id).orElse(null);
    }

    private void goOrder(String id) {
        HunterExit exit = exits.byId(id).orElseGet(() -> restoredUserExit(id));
        String refusal = exit == null ? "unknown-point" : exit.dimension() != session.dimension() ? "other-dimension" : !exit.open() ? "closed"
            : !exits.inArea(exit) ? "outside-area" : null;
        if (refusal != null) refuseClick(id, refusal);
        else {
            long here = HunterPilotCourse.cellOf(position.point());
            if (HunterFrontPath.cellsApart(here, exit.attach()) > position.landingMarginCells()) acquisition.aimMission(here, exit.attach(), "order-exit");
            replaceOrder(id);
            crossingOrders.cancelCrossing();
            if (branch.following() && position.grid() != null && position.grid().trailMap().engaged() != null) forced = id;
            else beginDirect(id, exit.attach(), null);
        }
    }

    private void replaceOrder(String next) {
        lineRun.detour().yieldToOrder();
        if (direct.active() && direct.id().equals(next)) direct.clear();
        else if (direct.active()) finishDirect(HunterOrderState.CANCELLED, "replaced");
        if (forced == null || forced.equals(next)) return;
        releaseUser(forced);
        noteOrder(forced, HunterOrderState.CANCELLED, "replaced");
    }

    private void cancelOrder() {
        if (direct.active()) finishDirect(HunterOrderState.CANCELLED, "");
        if (forced == null) return;
        String id = forced;
        forced = null;
        orderLeftFront = null;
        if (id.equals(exitsRun.returning())) exitsRun.endReturn("order-cancelled");
        releaseUser(id);
        noteOrder(id, HunterOrderState.CANCELLED, "");
    }

    public void cancelMapOrder() {
        cancelOrder();
        crossingOrders.cancelCrossing();
        known.clear();
        if (exitsRun.returning() != null) exitsRun.endReturn("selection");
    }

    private void driveOrder() {
        if (selection.active() || direct.active()) crossingOrders.endLookReplaced();
        crossingOrders.driveCrossing();
        driveDirect();
        if (forced == null) {
            if (!crossingOrders.active() && !orderHeld && !selection.active() && !direct.active() && !lineRun.lineToFly() && !lineRun.detour().held()) HunterMapOrders.release(runtime.world().server());
            return;
        }
        if (exits.byId(forced).filter(HunterExit::open).isEmpty()) {
            finishOrder(forced, HunterOrderState.REFUSED, "closed");
            return;
        }
        String busy = requests.orderBusy();
        noteOrder(forced, busy == null ? HunterOrderState.ACCEPTED : HunterOrderState.WAITING, busy == null ? "" : busy);
        if (busy == null && exitsRun.returning() != null && !exitsRun.returning().equals(forced)) exitsRun.endReturn("order-preempted");
    }

    private void releaseUser(String id) {
        if (exits.byId(id).filter(exits::inArea).filter(HunterExitRegistry::user).isPresent()) exits.close(id, "user-done");
    }

    public boolean forcedActive() { return forced != null && requests.orderBusy() == null; }

    public void finishOrder(String id, HunterOrderState state, String reason) {
        if (state != HunterOrderState.DONE) orderLeftFront = null;
        forced = null;
        releaseUser(id);
        noteOrder(id, state, reason);
    }

    private void refuseClick(String id, String reason) {
        runtime.log("MAP_ORDER kind=go-point exit=" + id + " state=refused reason=" + reason + (forced != null ? ";previous-order-kept" : ""));
        String text = "go to point: refused: " + reason + (forced != null ? "; previous order kept" : "");
        if (forced != null) HunterMapOrders.running(runtime.world().server(), text);
        else HunterMapOrders.refuse(runtime.world().server(), text);
    }

    public void noteOrder(String id, HunterOrderState state, String reason) {
        String key = id + ":" + state.label() + ":" + reason;
        if (key.equals(orderNote)) return;
        orderNote = key;
        runtime.log("MAP_ORDER kind=go-point exit=" + id + " state=" + state.label() + " reason=" + (reason.isEmpty() ? "none" : reason));
        HunterMapOrders.noted(runtime.world().server(), state, reason);
        String text = "go to point: " + (reason.isEmpty() ? state.label() : state.label() + ": " + reason);
        if (state == HunterOrderState.REFUSED) HunterMapOrders.refuse(runtime.world().server(), text);
        else if (state.pending()) HunterMapOrders.running(runtime.world().server(), text);
        else HunterMapOrders.ended(runtime.world().server(), text);
    }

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


    public HunterPilotOrders(HunterPilotPosition position, HunterPilotExits exitsRun,
                             HunterRouteRuntime runtime, HunterRouteSession session, HunterNavigation navigation,
                             HunterAcquisition acquisition, HunterSelectionRun selection, HunterBranchRequests requests,
                             HunterLineRun lineRun, HunterBranchRun branch, HunterPlayerView player,
                             HunterSearchSlots search, HunterSettings settings, HunterSkipMemory skipMemory, HunterCrossingRun crossingRun,
                             HunterPassageZones passageZones) {
        this.position = position;
        this.exitsRun = exitsRun;
        this.runtime = runtime;
        this.session = session;
        this.navigation = navigation;
        this.acquisition = acquisition;
        this.selection = selection;
        this.requests = requests;
        this.lineRun = lineRun;
        this.visits = new HunterLineVisitOrders(lineRun, player, runtime);
        this.branch = branch;
        this.player = player;
        this.search = search;
        this.settings = settings;
        this.skipMemory = skipMemory;
        this.crossingRun = crossingRun;
        this.passageZones = passageZones;
        exits = exitsRun.registry();
        known = exitsRun.known();
        crossingOrders = new HunterPilotCrossingOrders(position::grid, this::cancelOrder, skipMemory, crossingRun,
            session, lineRun, navigation, runtime, player, passageZones, requests, settings);
    }

}
