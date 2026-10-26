package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterInspectStopPoint extends Action {
    private final HunterRoute route;

    public HunterInspectStopPoint(HunterRoute route) {
        super("inspect-stop-point");
        this.route = route;
        limit(route.settings.integer("transition-seconds") * 20);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterNode point = route.stopPoint;
            if (point == null) return fail(FailureCode.NO_OPTION, "no stop point selected");
            long stop = HunterCell.key(point.chunkX, point.chunkZ);
            route.checkFlightPath(route.navigation.point(stop, ctx.sensors().feetY()));
            route.aim(stop, ctx);
            if (route.legRefused) return fail(FailureCode.REFUSED, route.result);
            HunterGrid grid = route.runtime.regions().grid();
            if (grid == null) return fail(FailureCode.NO_OPTION, "stop point memory unavailable");
            int radius = route.vd();
            for (int x = point.chunkX - radius; x <= point.chunkX + radius; x++) for (int z = point.chunkZ - radius; z <= point.chunkZ + radius; z++) {
                if (!route.runtime.regions().regionReady(point.dimension, x * 16.0 + 8, z * 16.0 + 8)) return new Running("loading stop point regions");
                HunterCell cell = grid.cell(x, z);
                if (cell == null || cell.era() == ChunkEra.UNSEEN) return new Running("observing all chunks around the stop point");
            }
            route.markStopInspected(ctx, true);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
