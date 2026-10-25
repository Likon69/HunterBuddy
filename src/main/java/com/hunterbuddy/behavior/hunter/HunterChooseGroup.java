package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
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
        rules = HunterGroupRules.of(route.settings);
        reading = route.runtime.regions().groupCandidates(new HunterGroupQuery(route.dimension(), route.x(), route.z(), route.vd(), route.tuning(),
            route.settings.integer("group-xaero-chunks"), route.settings.integer("xaero-busy-millis")));
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!HunterPerceptionLog.ready("GROUP_CANDIDATES_READY", reading.isDone())) return new Running("reading saved segments and the XaeroPlus window off the game thread");
            HunterGroupCandidates read = reading.join();
            if (HunterPerceptionLog.enabled()) HunterPerceptionLog.async(route.dimension(), "GROUP_CANDIDATES", read);
            if (read.xaeroUnavailable() != null) route.runtime.log("GROUP_XAERO_UNAVAILABLE reason=" + read.xaeroUnavailable());
            if (read.xaeroRead() != null) route.runtime.log(read.xaeroRead().line());
            HunterGroupCandidates all = HunterGroupCandidates.fromGrid(route.runtime.regions().grid()).merge(read);
            List<HunterSearchTarget> groups = HunterGroupLookup.find(route, all, rules);
            HunterSearchTarget nearest = HunterGroupChoice.nearest(groups, route.player.x(), route.player.z());
            if (nearest == null) {
                route.runtime.log("GROUP_NONE candidates=" + all.segments().size());
                return fail(FailureCode.NO_OPTION, "no group of unfollowed trails is known");
            }
            route.search.choose(nearest, nearest.distance(route.player.x(), route.player.z()), rules.describe());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) {
            HunterPerceptionLog.failed(route.dimension(), "GROUP_CANDIDATES_FAILED", ex);
            return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName()));
        }
    }
}
