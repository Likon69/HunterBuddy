package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchLedger;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;
import java.util.Map;

public final class HunterChooseIsland extends Action {
    private final HunterRoute route;

    public HunterChooseIsland(HunterRoute route) {
        super("choose-nearest-trail-island");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterDimension dimension = route.session().dimension();
            HunterSearchTarget nearest = null;
            for (Map.Entry<String, Long> island : route.search().islands(dimension).entrySet()) {
                if (!route.choice().ledger().endedAs(dimension, island.getKey(), HunterBranchLedger.UNREACHABLE)) {
                    route.search().forgetIsland(dimension, island.getKey());
                    continue;
                }
                if (route.search().rejected(island.getKey())) continue;
                HunterSearchTarget candidate = new HunterSearchTarget(HunterSearchTarget.Kind.ISLAND, dimension,
                    HunterCell.x(island.getValue()), HunterCell.z(island.getValue()), island.getKey(), List.of(island.getKey()));
                if (!route.flightRecovery().flightTargetAllowed(candidate.point(ctx.sensors().feetY()))) continue;
                if (nearest == null || nearer(candidate, nearest)) nearest = candidate;
            }
            if (nearest != null) route.search().choose(nearest, nearest.distance(route.player().x(), route.player().z()), "");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private boolean nearer(HunterSearchTarget candidate, HunterSearchTarget known) {
        return candidate.distance(route.player().x(), route.player().z()) < known.distance(route.player().x(), route.player().z());
    }
}
