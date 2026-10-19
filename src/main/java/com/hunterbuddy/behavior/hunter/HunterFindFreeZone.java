package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.Iterator;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public final class HunterFindFreeZone extends Action {
    private final HunterCheckContext check;
    private BlockPos origin;
    private Direction facing;
    private Iterator<BlockPos> candidates;
    private HunterPortalSite nearest;
    private double nearestDistance;

    public HunterFindFreeZone(HunterCheckContext check) {
        super("find-free-zone");
        this.check = check;
        limit(check.route.settings.integer("portal-stage-seconds") * 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        candidates = null;
        nearest = null;
        nearestDistance = Double.POSITIVE_INFINITY;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var world = check.route.world;
            if (candidates == null) {
                origin = world.feet().toImmutable();
                facing = world.client().player.getHorizontalFacing();
                candidates = BlockPos.iterateOutwards(origin, 8, 8, 8).iterator();
            }
            for (int work = 0; work < 256 && candidates.hasNext(); work++) {
                BlockPos feet = candidates.next();
                double distance = feet.getSquaredDistance(origin);
                if (distance > 64 || distance >= nearestDistance || !HunterPortalSite.solid(world, feet.down())
                    || !HunterPortalSite.air(world, feet) || !HunterPortalSite.air(world, feet.up())) continue;
                HunterPortalSite site = freeZone(feet);
                if (site == null) continue;
                nearest = site;
                nearestDistance = distance;
                if (distance == 0) break;
            }
            if (nearestDistance != 0 && candidates.hasNext()) return new Running("inspecting nearby free portal zones");
            if (nearest == null) return fail(FailureCode.UNREACHABLE, "no free portal zone near the check area");
            check.site = nearest;
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private HunterPortalSite freeZone(BlockPos feet) {
        Direction direction = facing;
        for (int turn = 0; turn < 4; turn++, direction = direction.rotateYClockwise()) {
            HunterPortalSite site = HunterPortalSite.free(check.route.world, feet, direction);
            if (site != null) return site;
        }
        return null;
    }
}
