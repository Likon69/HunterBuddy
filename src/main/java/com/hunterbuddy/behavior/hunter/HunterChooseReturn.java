package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterChooseReturn extends Action {
    private final HunterRoute route;

    public HunterChooseReturn(HunterRoute route) { super("choose-return-crossing"); this.route = route; }

    private boolean deepNether(HunterCrossing crossing) {
        HunterCheckPoint point = crossing.from() == route.dimension() ? crossing.source() : crossing.destination();
        return HunterCrossingZone.mode(route.dimension(), point.block().getX(), point.block().getZ()) == HunterCrossingZone.Mode.DEEP_NETHER;
    }

    private NodeResult refuse(HunterCrossing crossing) {
        route.crossingRefused = true;
        route.crossingRefusal = "deep-nether";
        route.runtime.log("CROSSING_RETURN_REFUSED crossing=" + crossing.id() + " reason=deep-nether");
        return Success.INSTANCE;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterCrossing crossing = route.openCrossing();
            if (crossing == null) return fail(FailureCode.NO_OPTION, "no open crossing arrives in the current dimension");
            if (deepNether(crossing)) return refuse(crossing);
            String tools = HunterPortalMaterials.toolsRefusal(route);
            String refusal = tools == null ? HunterPortalMaterials.refusal(route) : tools;
            if (refusal != null) {
                route.crossingRefused = true;
                route.crossingRefusal = refusal;
                if (tools == null && !route.regear.obsidianExhausted) route.regear.request(ctx, refusal);
                route.runtime.log("CROSSING_RETURN_REFUSED crossing=" + crossing.id() + " reason=" + refusal);
                return Success.INSTANCE;
            }
            route.skip = new HunterCheckContext(route, crossing);
            route.runtime.log("CROSSING_RETURN_START crossing=" + crossing.id());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
