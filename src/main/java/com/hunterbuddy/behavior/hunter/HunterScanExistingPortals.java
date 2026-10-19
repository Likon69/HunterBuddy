package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterScanExistingPortals extends Action {
    private final HunterCheckContext check;
    private int scanned;
    private HunterPortalShape existing;

    public HunterScanExistingPortals(HunterCheckContext check) {
        super("scan-existing-portals"); this.check = check;
        limit(check.route.settings.integer("portal-stage-seconds") * 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) { scanned = 0; existing = null; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var route = check.route;
            BlockPos point = check.source.block();
            int bottom = check.originDimension == HunterDimension.NETHER ? 1 : route.world.bottomY() + 1;
            int height = check.originDimension == HunterDimension.NETHER ? 126 : route.world.topY() - bottom;
            int minX = (point.getX() >> 4) * 16 - 16;
            int minZ = (point.getZ() >> 4) * 16 - 16;
            int budget = route.settings.integer("portal-scan-budget");
            while (scanned < 48 * 48 * height && budget-- > 0) {
                int index = scanned++;
                BlockPos pos = new BlockPos(minX + index % 48, bottom + index / (48 * 48), minZ + index / 48 % 48);
                if (!HunterPortalShape.portal(route.world, pos)) continue;
                HunterPortalShape shape = HunterPortalShape.read(route.world, pos);
                if (shape != null && HunterPortalSite.dry(route.world, shape.base())
                    && (existing == null || shape.base().getSquaredDistance(point) < existing.base().getSquaredDistance(point))) existing = shape;
            }
            if (scanned < 48 * 48 * height) return new Running("inspecting existing portals in neighbouring chunks");
            check.portalsScanned = true;
            if (existing != null) { check.sourcePortal = existing; check.flags.add("REUSED_SOURCE"); }
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
