package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public final class HunterFindPortalExit extends Action {
    private final HunterCheckContext check;
    private final HunterDimension target;

    public HunterFindPortalExit(HunterCheckContext check, HunterDimension target) { super("find-portal-exit"); this.check = check; this.target = target; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterPortalShape portal = check.portal(target);
            var world = check.route().world();
            if (check.platform().standing() && target == check.targetDimension()) {
                BlockPos pos = check.reused().stand() != null ? check.reused().stand()
                    : check.portalState().site().stand().offset(check.portalState().site().front().getOpposite());
                if (!world.loaded(pos) || !world.state(pos.down()).isFullCube(world.client().world, pos.down())
                    || !world.state(pos).isAir() || !world.state(pos.up()).isAir()) return fail(FailureCode.UNREACHABLE, "aerial portal exit is blocked");
                check.journey().noteExit(pos);
                return Success.INSTANCE;
            }
            Direction front = portal.along() == Direction.EAST ? Direction.NORTH : Direction.EAST;
            for (Direction direction : new Direction[] {front, front.getOpposite()}) for (int distance = 1; distance <= 3; distance++) {
                BlockPos pos = portal.base().offset(direction, distance);
                if (world.loaded(pos) && world.inBounds(pos.down()) && world.state(pos).isAir() && world.state(pos.up()).isAir()
                    && world.state(pos.down()).isFullCube(world.client().world, pos.down()) && HunterPortalSite.dry(world, pos)) {
                    check.journey().noteExit(pos);
                    return Success.INSTANCE;
                }
            }
            return fail(FailureCode.UNREACHABLE, "no safe exit for portal cooldown");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
