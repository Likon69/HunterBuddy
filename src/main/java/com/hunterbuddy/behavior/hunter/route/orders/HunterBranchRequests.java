package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchLedger;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public final class HunterBranchRequests {
    private final HunterRoute route;

    public HunterBranchRequests(HunterRoute route) { this.route = route; }

    public HunterBranchRequest.Request request() { return HunterBranchRequest.current(route.runtime().world().server()); }
    public boolean requestDue() {
        HunterBranchRequest.Request request = request();
        if (request == null || request.state() != HunterBranchRequest.State.PLACED) return false;
        HunterBranchRequest.Reason busy = busyReason(request.intent());
        boolean occupied = busy != null && busy != HunterBranchRequest.Reason.OTHER_DIMENSION;
        HunterBranchRequest.Reason waiting = occupied ? busy : route.branch().following() ? null : HunterBranchRequest.Reason.NOT_FOLLOWING;
        request.waiting(waiting);
        return waiting == null;
    }
    public boolean requestReached() {
        HunterBranchRequest.Request request = request();
        return request != null && request.state() == HunterBranchRequest.State.ENGAGED && route.branch().following();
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
        HunterGrid grid = route.runtime().regions().grid();
        return grid == null ? HunterBranchRequest.Reason.STALE : route.choice().requestRefusal(grid, request.intent().branchId());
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
    public String orderBusy() {
        HunterBranchRequest.Reason busy = busyReason(route.session().dimension());
        return busy == null ? null : busy.name();
    }
    private HunterBranchRequest.Reason busyReason(HunterBranchRequest.Intent intent) { return busyReason(intent.dimension()); }
    private HunterBranchRequest.Reason busyReason(HunterDimension target) {
        if (target != route.session().dimension()) return HunterBranchRequest.Reason.OTHER_DIMENSION;
        if (route.crossingRun().portalBusy()) return HunterBranchRequest.Reason.PORTAL_BUSY;
        if (route.search().active()) return HunterBranchRequest.Reason.SEARCH_ACTIVE;
        return route.regear().needed() ? HunterBranchRequest.Reason.REGEAR_DUE : null;
    }
    private HunterBranchRequest.Reason branchRefusal(HunterBranchRequest.Intent intent) {
        HunterGrid grid = route.runtime().regions().grid();
        if (grid == null || !intent.branchId().equals(grid.trailMap().owner(intent.accessCell()))) return HunterBranchRequest.Reason.STALE;
        if (intent.branchId().equals(grid.trailMap().engaged())) return HunterBranchRequest.Reason.ALREADY_FOLLOWED;
        return route.choice().requestRefusal(grid, intent.branchId());
    }
    public boolean requestParked() { return !route.choice().ledger().parkedFor(route.session().dimension(), HunterBranchLedger.REQUESTED).isEmpty(); }
    public boolean resumeFollowing() {
        route.choice().ledger().release(route.session().dimension(), HunterBranchLedger.REQUESTED);
        route.runtime().log("REQUEST_RESUMED case=" + route.branchControl().applyBranch() + " following=" + route.branch().following());
        return route.branch().following();
    }
    public void refuseRequest(HunterBranchRequest.Request request, HunterBranchRequest.Reason reason) {
        boolean engaged = request.state() == HunterBranchRequest.State.ENGAGED;
        request.refuse(reason);
        if (engaged) resumeFollowing();
        route.runtime().log("REQUEST_REFUSED branch=" + request.intent().branchId() + " reason=" + reason);
    }
    private void parkForRequest(HunterBranchRequest.Request request) {
        request.engage();
        route.runtime().log("REQUEST_ENGAGED branch=" + request.intent().branchId());
        route.session().rememberBranch(route.session().dimension(), route.branch().branchState(route.crossingRun().skipSelected()));
        route.branchControl().postpone(HunterBranchLedger.REQUESTED, " request=" + request.intent().branchId());
        route.branchControl().clearBranch();
    }
    public void finishRequest() {
        HunterBranchRequest.Request request = request();
        request.finish();
        route.runtime().log("REQUEST_DONE branch=" + request.intent().branchId() + " engaged=" + route.runtime().regions().grid().trailMap().engaged());
    }
}
