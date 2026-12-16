package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.route.acquisition.HunterAcquireTrail;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteEnd;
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
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.route.orders.HunterPilotCrossingOrders;
import com.hunterbuddy.behavior.hunter.route.orders.HunterPilotOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExit;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterForkExits;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontTerrain;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterKnownFollow;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailFronts;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongPredicate;

public final class HunterPilotExits {
    private final HunterRunState runState;
    private final HunterPilotPosition position;
    private final HunterPilotGoals goalsRun;
    private final HunterExitRegistry exits;
    private final HunterForkExits forks;
    private final HunterRouteSession session;
    private final HunterNavigation navigation;
    private final HunterLineRun lineRun;
    private final HunterPlayerView player;
    private final HunterBranchRun branch;
    private final HunterSelectionRun selection;
    private final HunterCrossingRun crossingRun;
    private final HunterPilot pilot;
    private final HunterPilotOrders orders;
    private final HunterPilotCrossingOrders crossingOrders;

    private final HunterKnownFollow known;

    private final HunterExitPeeks peeks;

    private final HunterReturnDecision decision;
    private final HunterAreaMission mission;

    private final HunterFrontDeparture frontDeparture = new HunterFrontDeparture();

    private final HunterNewExits newExits = new HunterNewExits();

    private final HunterTrailHeadings headings;

    private final HunterCurrentReturn current;


    boolean activityReturning() { return current.active(); }

    List<Long> returnPath() { return !current.active() || goalsRun.frontPlan().outcome() != HunterFrontPath.Outcome.RETURN ? List.of() : List.copyOf(goalsRun.frontPlan().path()); }

    int exitsCreated() { return exits.created(); }

    int exitsForgotten() { return exits.forgottenOldest(); }

    void noteSeenExits(double heading) {
        long here = HunterCell.key(navigation.x(), navigation.z());
        if (!navigation.fronts().walkDue(here)) return;
        HunterFrontPath.Found found = HunterFrontPath.search(visibleTerrain().seeing(), here, null, heading);
        LongPredicate outside = cell -> session.outsideArea(session.dimension(), cell);
        List<HunterFrontPath.Other> followed = withPathEnd(found);
        followed.removeIf(other -> outside.test(other.cell()));
        List<HunterFrontPath.Other> excluded = followed.stream().filter(other -> navigation.trailChunks()
            .excluded(position.grid(), session.dimension(), HunterCell.x(other.cell()), HunterCell.z(other.cell()))).toList();
        followed.removeAll(excluded);
        followed.removeIf(other -> !other.crosses(outside));
        forks.registerExcluded(session.dimension(), seen(found, excluded, outside));
        if (!followed.isEmpty()) forks.register(session.dimension(), seen(found, followed, outside));
    }

    private static HunterFrontPath.Found seen(HunterFrontPath.Found found, List<HunterFrontPath.Other> others, LongPredicate outside) {
        return new HunterFrontPath.Found(found.outcome(), List.of(), found.tie(), others.stream().map(other -> other.attachedInside(outside)).toList(),
            found.census());
    }

    private static List<HunterFrontPath.Other> withPathEnd(HunterFrontPath.Found found) {
        List<HunterFrontPath.Other> others = new ArrayList<>(found.others());
        if (!found.path().isEmpty()) {
            long attach = found.path().getFirst();
            others.add(new HunterFrontPath.Other(found.path().getLast(), attach, found.path().size(), found.path(), List.of(attach), "fork"));
        }
        return others;
    }

    int exitsOpen() { return exits.open(); }

    void observeSelectionExits() {
        position.refreshGrid();
        if (position.grid() == null) return;
        HunterFrontPath.Found observed = visibleFront(visibleTerrain(), branch.heading());
        List<HunterFrontPath.Other> others = withPathEnd(observed);
        others.removeIf(other -> selection.contains(other.cell()));
        forks.register(session.dimension(), new HunterFrontPath.Found(observed.outcome(), List.of(), observed.tie(), others, observed.census()));
    }


    List<HunterExit> exitState() { return exits.snapshot(); }

    boolean areaReturnPending() { return decision.areaReturnPending(); }

    boolean areaExitReachable(HunterRoute route) {
        return decision.areaExitReachable(route, HunterCell.key(navigation.x(), navigation.z()));
    }

    HunterFrontier nextAreaExit(HunterRoute route) {
        return decision.nextAreaExit(route, HunterCell.key(navigation.x(), navigation.z()));
    }

    private HunterFrontTerrain visibleTerrain() {
        long here = HunterCell.key(navigation.x(), navigation.z());
        navigation.fronts().refresh(position.grid(), here, HunterTrailFronts.radius(position.grid(), player.viewDistance()));
        return new HunterFrontTerrain(navigation, player, session, pilot, position.grid());
    }

    private HunterFrontPath.Found visibleFront(HunterFrontTerrain terrain, double heading) {
        noteSeenExits(heading);
        return HunterFrontPath.search(terrain, HunterCell.key(navigation.x(), navigation.z()), null, heading);
    }

    NodeResult checkArea(HunterRoute route, TickContext ctx, boolean frontiersReady) {
        position.refreshGrid();
        if (!branch.noCurrentBranch()) return mission.waiting("waiting for area branch");
        if (!session.stateRestored() || position.grid() == null) return mission.confirm(route, decision.areaExits(), false);
        long here = HunterCell.key(navigation.x(), navigation.z());
        if (session.outsideArea(session.dimension(), here)) return decision.resumeAreaReturn(route, ctx, here, mission, frontiersReady);
        var terrain = visibleTerrain();
        if (terrain.waiting()) return mission.confirm(route, decision.areaExits(), false);
        var front = visibleFront(terrain, branch.acquisitionHeading());
        if (!front.others().isEmpty()) forks.register(session.dimension(), front);
        if (front.outcome() == HunterFrontPath.Outcome.FRONT || front.outcome() == HunterFrontPath.Outcome.REACH) {
            HunterAcquireTrail.acquireFront(route, front, ctx);
            return Success.INSTANCE;
        }
        return decision.resumeAreaReturn(route, ctx, here, mission, frontiersReady);
    }

    public boolean areaEnded() { return runState.areaEnded(); }

    public int remainingAreaExits() { return decision.areaExits().size(); }

    public void cancelArea() {
        if (session.area() == null) session.cancelArea();
        else runState.finishArea(HunterRouteEnd.Kind.AREA_CANCELLED, remainingAreaExits(), 0);
    }

    boolean noOpenExits(HunterDimension dimension) { return exits.open(dimension).isEmpty(); }

    void restoreExits(List<HunterExit> saved) {
        frontDeparture.forgetLeft();
        known.clear();
        if (lineRun.lineActive()) lineRun.abandonLine("RESTORE");
        else if (!lineRun.lineToFly()) crossingRun.noteCrossHeadingNode(null);
        orders.cancelDirect("restore");
        newExits.clear();
        peeks.reset();
        exits.restore(saved.stream().filter(exit -> !HunterExitRegistry.user(exit)).toList());
    }

    double missionHeading() {
        Double mission = branch.missionHeading();
        return mission == null ? Double.NaN : mission;
    }

    double forwardHeading() {
        return position.grid() != null && branch.following() && !selection.active() && !lineRun.lineActive() && !crossingOrders.active()
            && !current.active() && peeks.current() == null && !orders.forcedActive() && !orders.directActive()
            ? headings.branchHeading() : Double.NaN;
    }

    boolean watchReturn(long here) { return decision.watchReturn(here); }

    HunterFrontPath.Found settle(HunterFrontPath.Found result, long here, HunterFrontTerrain terrain) {
        if (session.area() != null && branch.following()) mission.following();
        return decision.settle(result, here, terrain);
    }

    boolean closedSeen() { return decision.closedSeen(); }

    boolean orderWaiting() { return orders.forcedActive() && !current.active(); }

    void abortPeek(String reason) {
        peeks.abort(reason);
    }

    public void endReturn(String reason) {
        current.end(reason);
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

    String returnReason() {
        return current.reason();
    }

    public String returning() {
        return current.id();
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
        mission = new HunterAreaMission(acquisition);
        this.position = position;
        this.goalsRun = goalsRun;
        this.exits = exits;
        this.session = session;
        this.runState = runState;
        this.navigation = navigation;
        this.lineRun = lineRun;
        this.player = player;
        this.branch = branch;
        this.selection = selection;
        this.crossingRun = crossingRun;
        this.pilot = pilot;
        exits.planning(() -> pilot.guidedFlight() || lineRun.lineActive(), () -> HunterMapOrders.ended(runtime.world().server(),
            "exit limit reached: new exits not kept"));
        this.forks = forks;
        known = new HunterKnownFollow(message -> runtime.log(message));
        orders = new HunterPilotOrders(position, this, runtime, session, navigation, acquisition, selection, requests, lineRun,
            branch, player, search, settings, skipMemory, crossingRun, passageZones);
        crossingOrders = orders.crossings();
        headings = new HunterTrailHeadings(position, branch, player);
        HunterReturnWhy why = new HunterReturnWhy();
        current = new HunterCurrentReturn(runtime, orders, exits, position, headings, why);
        peeks = new HunterExitPeeks(exits, forks, position, runtime, runState, session, current, newExits, frontDeparture);
        decision = new HunterReturnDecision(position, goalsRun, exits, forks, runtime, session, navigation, player, branch, settings, runState, known, why, current, peeks, newExits, frontDeparture, headings, orders, crossingOrders, passageZones);
    }

}
