package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class HunterChooseGroup extends Action {
    private final HunterRoute route;
    private CompletableFuture<HunterGroupCandidates> reading;
    private HunterGroupRules rules;

    public HunterChooseGroup(HunterRoute route) {
        super("read-and-choose-nearest-group");
        this.route = route;
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        rules = HunterGroupRules.of(route.settings());
        reading = route.runtime().regions().groupCandidates(new HunterGroupQuery(route.session().dimension(), route.navigation().x(), route.navigation().z(),
            route.navigation().vd(), route.navigation().tuning(),
            route.settings().integer("group-xaero-chunks"), route.settings().integer("xaero-busy-millis")));
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterSearchTarget branch = route.search().request().reason() == HunterSearchRequest.Reason.CROSSING_ARRIVAL ? HunterNearestBranch.find(route, ctx.sensors().feetY()) : null;
            if (branch != null) {
                route.search().choose(branch, branch.distance(route.player().x(), route.player().z()), "nearest-known-branch");
                return Success.INSTANCE;
            }
            if (!reading.isDone()) return new Running("reading saved segments and the XaeroPlus window off the game thread");
            HunterGroupCandidates read = reading.join();
            if (read.xaeroUnavailable() != null) route.runtime().log("GROUP_XAERO_UNAVAILABLE reason=" + read.xaeroUnavailable());
            if (read.xaeroRead() != null) route.runtime().log(read.xaeroRead().line());
            HunterGroupCandidates all = HunterGroupCandidates.fromGrid(route.runtime().regions().grid()).merge(read);
            List<HunterSearchTarget> groups = HunterGroupLookup.find(route.session(), route.choice(), route.search(), route.navigation(), all, rules, route.session().groupExclusion()).stream()
                .filter(group -> route.flightRecovery().flightTargetAllowed(group.point(ctx.sensors().feetY())))
                .filter(group -> !route.search().dataUnavailable() || route.navigation().dataSearchLineOnTrail(group.chunkX(), group.chunkZ())).toList();
            HunterSearchTarget nearest = HunterGroupChoice.nearest(groups, route.player().x(), route.player().z());
            if (nearest == null) {
                route.runtime().log("GROUP_NONE candidates=" + all.segments().size());
                return fail(FailureCode.NO_OPTION, "no group of unfollowed trails is known");
            }
            route.search().choose(nearest, nearest.distance(route.player().x(), route.player().z()), rules.describe());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
