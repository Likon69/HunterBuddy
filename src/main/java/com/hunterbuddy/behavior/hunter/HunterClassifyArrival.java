package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterClassifyArrival extends Action {
    private final HunterCheckContext check;

    public HunterClassifyArrival(HunterCheckContext check) { super("classify-arrival"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var route = check.route;
            BlockPos feet = route.world.feet();
            if (!route.world.loadedRadiusOne()
                || !route.runtime.regions().regionReady(check.targetDimension, feet.getX(), feet.getZ())) {
                return new Running("waiting for arrival portal and regional memory");
            }
            HunterPortalShape portal = HunterPortalShape.nearby(route.world, feet);
            if (portal == null) return fail(FailureCode.NOT_CONFIRMED, "arrival portal frame could not be measured");
            check.destinationPortal = portal;
            check.destination = HunterCheckPoint.at(portal.base());
            check.result = HunterCheckRecord.classify(check.expected, check.destination, portal.corners());
            if (check.result == HunterCheckRecord.Result.CREATED_NEW_PORTAL) check.flags.add("AMBIGUOUS");
            check.detail = "destination distance=" + check.expected.chebyshev(check.destination) + " corners=" + portal.corners();
            HunterGrid grid = route.runtime.regions().grid();
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                HunterCell cell = grid.cell((portal.base().getX() >> 4) + dx, (portal.base().getZ() >> 4) + dz);
                if (cell != null && cell.seenAt() >= check.departedAt) check.eras.put(HunterCell.key(cell.x(), cell.z()), cell.era());
            }
            for (HunterSignal signal : grid.signals(check.destination.x(), check.destination.z(), 128, System.currentTimeMillis(), route.settings.signalPolicy())) {
                if (signal.seenAt() >= check.departedAt) check.signals.merge(signal.kind(), signal.count(), Long::sum);
            }
            route.runtime.checks().rememberPortal(check.targetDimension, new HunterPortal("check:" + check.id + ":destination", check.destination.x(), check.destination.y(), check.destination.z(),
                check.result == HunterCheckRecord.Result.CREATED_NEW_PORTAL ? HunterPortal.Source.OWN : HunterPortal.Source.OBSERVED, System.currentTimeMillis()));
            route.runtime.log("PORTAL_CLASSIFIED check=" + check.id + " result=" + check.result + " flags=" + check.flags + " " + check.detail);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
