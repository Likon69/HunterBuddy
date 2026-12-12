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
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.route.orders.HunterPilotCrossingOrders;
import com.hunterbuddy.behavior.hunter.route.orders.HunterPilotOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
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

public final class HunterPilotExits {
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

    private final HunterFrontDeparture frontDeparture = new HunterFrontDeparture();

    private final HunterNewExits newExits = new HunterNewExits();

    private final HunterTrailHeadings headings;

    private final HunterCurrentReturn current;


    boolean activityReturning() { return current.active(); }

    List<Long> returnPath() { return !current.active() || goalsRun.frontPlan().outcome() != HunterFrontPath.Outcome.RETURN ? List.of() : List.copyOf(goalsRun.frontPlan().path()); }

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
        this.position = position;
        this.goalsRun = goalsRun;
        this.exits = exits;
        this.session = session;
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
