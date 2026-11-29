package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRecord;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalFrames;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalGeometry;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import net.minecraft.util.math.BlockPos;

public final class HunterClassifyArrival extends Action {
    private final HunterCheckContext check;

    public HunterClassifyArrival(HunterCheckContext check) { super("classify-arrival"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var route = check.route();
            BlockPos feet = route.world().feet();
            if (!route.world().loadedRadiusOne()
                || !route.runtime().regions().regionReady(check.targetDimension(), feet.getX(), feet.getZ())) {
                return new Running("waiting for arrival portal and regional memory");
            }
            HunterPortalShape portal = HunterPortalShape.nearby(route.world(), feet);
            if (portal == null) return fail(FailureCode.NOT_CONFIRMED, "arrival portal frame could not be measured");
            check.classifyDestination(portal);
            HunterGrid grid = route.runtime().regions().grid();
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                HunterCell cell = grid.cell((portal.base().getX() >> 4) + dx, (portal.base().getZ() >> 4) + dz);
                if (cell != null && cell.seenAt() >= check.journey().departedAt()) check.outcome().noteEra(HunterCell.key(cell.x(), cell.z()), cell.era());
            }
            for (HunterSignal signal : grid.signals(check.journey().destination().x(), check.journey().destination().z(), 128, System.currentTimeMillis(),
                route.settings().signalPolicy())) {
                if (signal.seenAt() >= check.journey().departedAt()) check.outcome().noteSignals(signal.kind(), signal.count(), Long::sum);
            }
            if (check.outcome().result() == HunterCheckRecord.Result.CREATED_NEW_PORTAL) HunterPortalFrames.rememberOwn(route, check.targetDimension(), portal, HunterPortalFrames.ARRIVAL, check.id());
            else HunterPortalFrames.rememberBorrowed(route, check.targetDimension(), portal, HunterPortalFrames.ARRIVAL, check.id());
            HunterPortalShape departure = check.portalState().sourcePortal();
            var originGrid = route.runtime().regions().grid(check.originDimension());
            if (departure != null && originGrid != null && !originGrid.portals().values().stream().anyMatch(known -> known.treatedAsOwn()
                && departure.contains(HunterPortalGeometry.portalPoint(known)))) {
                HunterPortalFrames.rememberBorrowed(route, check.originDimension(), departure, HunterPortalFrames.DEPARTURE, check.id());
            }
            route.runtime().log("PORTAL_CLASSIFIED check=" + check.id() + " result=" + check.outcome().result() + " flags=" + check.outcome().flags() + " "
                + check.outcome().detail() + " floating=" + HunterPortalGeometry.floating(route.world(), portal));
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
