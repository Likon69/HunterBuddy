package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public final class HunterFindFrameSite extends Action {
    private static final int SITES = 13 * 13 * 120;
    private final HunterCheckContext check;
    private final boolean corners;
    private int sites;

    public HunterFindFrameSite(HunterCheckContext check, boolean corners) {
        super(corners ? "find-frame-site(with-corners)" : "find-frame-site(against-wall)");
        this.check = check; this.corners = corners;
        limit(check.route.settings.integer("portal-stage-seconds") * 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) { sites = 0; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var route = check.route;
            BlockPos point = check.nether.block();
            int budget = route.settings.integer("portal-site-budget");
            while (sites < SITES && budget-- > 0) {
                int index = sites++;
                int layer = index / 169;
                int dy = layer == 0 ? 0 : (layer + 1) / 2 * (layer % 2 == 1 ? 1 : -1);
                int y = Math.floorMod(point.getY() - 2 + dy, 120) + 2;
                BlockPos origin = new BlockPos(point.getX() + index % 13 - 6, y, point.getZ() + index / 13 % 13 - 6);
                for (Direction along : new Direction[] {Direction.EAST, Direction.SOUTH}) {
                    Direction normal = along == Direction.EAST ? Direction.NORTH : Direction.EAST;
                    for (Direction front : new Direction[] {normal, normal.getOpposite()}) {
                        HunterPortalSite site = HunterPortalSite.supported(route.world, origin, along, front, corners);
                        if (site == null) continue;
                        check.site = site;
                        if (corners) check.flags.add("SOURCE_FRAME_WITH_CORNERS");
                        return Success.INSTANCE;
                    }
                }
            }
            if (sites < SITES) return new Running("inspecting supported frame sites");
            return fail(corners ? FailureCode.UNREACHABLE : FailureCode.NO_OPTION, corners
                ? "no loaded dry supported 4 by 5 frame site with or without a wall" : "no loaded dry supported 4 by 5 frame site");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
