package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchChoice;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchControl;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingRun;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchLedger;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public final class HunterBranchRequests {
    private final HunterCrossingRun crossingRun;
    private final HunterRegear regear;
    private final HunterBranchControl branchControl;
    private final HunterBranchChoice choice;
    private final HunterBranchRun branch;
    private final HunterRouteSession session;
    private final HunterSearchSlots search;
    private final HunterRouteRuntime runtime;
    private final HunterObsidianHold obsidianHold;



    public HunterBranchRequest.Request request() { return HunterBranchRequest.current(runtime.world().server()); }
    public boolean requestDue() {
        HunterBranchRequest.Request request = request();
        if (request == null || request.state() != HunterBranchRequest.State.PLACED) return false;
        HunterBranchRequest.Reason busy = busyReason(request.intent());
        boolean occupied = busy != null && busy != HunterBranchRequest.Reason.OTHER_DIMENSION;
        HunterBranchRequest.Reason waiting = occupied ? busy : branch.following() ? null : HunterBranchRequest.Reason.NOT_FOLLOWING;
        request.waiting(waiting);
        return waiting == null;
    }
    public boolean requestReached() {
        HunterBranchRequest.Request request = request();
        return request != null && request.state() == HunterBranchRequest.State.ENGAGED && branch.following();
    }
    private HunterBranchRequest.Request engagedRequest() {
        HunterBranchRequest.Request request = request();
        return request != null && request.state() == HunterBranchRequest.State.ENGAGED ? request : null;
    }
    public boolean requestUnservable() {
        HunterBranchRequest.Request request = engagedRequest();
        return request != null && servingRefusal(request) != null;
    }
    private HunterBranchRequest.Reason servingRefusal(HunterBranchRequest.Request request) {
        HunterGrid grid = runtime.regions().grid();
        return grid == null ? HunterBranchRequest.Reason.STALE : choice.requestRefusal(grid, request.intent().branchId());
    }
    public void refuseUnservableRequest() {
        HunterBranchRequest.Request request = engagedRequest();
        refuseRequest(request, servingRefusal(request));
    }
    public void answerRequest() {
        HunterBranchRequest.Request request = request();
        HunterBranchRequest.Reason refusal = requestRefusal(request.intent());
        if (refusal == null) parkForRequest(request);
        else refuseRequest(request, refusal);
    }
    private HunterBranchRequest.Reason requestRefusal(HunterBranchRequest.Intent intent) {
        HunterBranchRequest.Reason busy = busyReason(intent);
        return busy != null ? busy : branchRefusal(intent);
    }
    public void preemptSearch(String why) {
        if (!search.active()) return;
        search.end(why);
        runtime.log("SEARCH_PREEMPTED by=" + why);
    }
    public String orderBusy() {
        HunterBranchRequest.Reason busy = busyReason(session.dimension());
        return busy == null ? null : busy.name();
    }
    private HunterBranchRequest.Reason busyReason(HunterBranchRequest.Intent intent) { return busyReason(intent.dimension()); }
    private HunterBranchRequest.Reason busyReason(HunterDimension target) { return HunterBusyReason.forOrder(busyState(target)); }

    private HunterBusyReason.State busyState(HunterDimension target) {
        return new HunterBusyReason.State(target != session.dimension(), crossingRun.portalBusy(), search.active(), regear.needed());
    }

    public String orderBusyForUserCrossing() {
        preemptSearch("user-crossing");
        HunterBranchRequest.Reason busy = HunterBusyReason.forUserCrossing(busyState(session.dimension()));
        return busy == null ? null : busy.name();
    }
    private HunterBranchRequest.Reason branchRefusal(HunterBranchRequest.Intent intent) {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null || !intent.branchId().equals(grid.trailMap().owner(intent.accessCell()))) return HunterBranchRequest.Reason.STALE;
        if (intent.branchId().equals(grid.trailMap().engaged())) return HunterBranchRequest.Reason.ALREADY_FOLLOWED;
        return choice.requestRefusal(grid, intent.branchId());
    }
    public boolean requestParked() { return !choice.ledger().parkedFor(session.dimension(), HunterBranchLedger.REQUESTED).isEmpty(); }
    public boolean resumeFollowing() {
        choice.ledger().release(session.dimension(), HunterBranchLedger.REQUESTED);
        runtime.log("REQUEST_RESUMED case=" + branchControl.applyBranch() + " following=" + branch.following());
        return branch.following();
    }
    public void refuseRequest(HunterBranchRequest.Request request, HunterBranchRequest.Reason reason) {
        boolean engaged = request.state() == HunterBranchRequest.State.ENGAGED;
        request.refuse(reason);
        if (engaged) resumeFollowing();
        runtime.log("REQUEST_REFUSED branch=" + request.intent().branchId() + " reason=" + reason);
    }
    private void parkForRequest(HunterBranchRequest.Request request) {
        request.engage();
        runtime.log("REQUEST_ENGAGED branch=" + request.intent().branchId());
        session.rememberBranch(branch.branchState(crossingRun.skipSelected()));
        branchControl.postpone(HunterBranchLedger.REQUESTED, " request=" + request.intent().branchId());
        branchControl.clearBranch();
    }
    public void finishRequest() {
        HunterBranchRequest.Request request = request();
        request.finish();
        runtime.log("REQUEST_DONE branch=" + request.intent().branchId() + " engaged=" + runtime.regions().grid().trailMap().engaged());
    }

    public HunterBranchRequests(HunterCrossingRun crossingRun, HunterRegear regear, HunterBranchControl branchControl,
                                HunterBranchChoice choice, HunterBranchRun branch, HunterRouteSession session, HunterSearchSlots search,
                                HunterRouteRuntime runtime) {
        this.crossingRun = crossingRun;
        this.regear = regear;
        this.branchControl = branchControl;
        this.choice = choice;
        this.branch = branch;
        this.session = session;
        this.search = search;
        this.runtime = runtime;
        this.obsidianHold = new HunterObsidianHold(regear);
    }

    public HunterObsidianHold obsidianHold() { return obsidianHold; }

}
