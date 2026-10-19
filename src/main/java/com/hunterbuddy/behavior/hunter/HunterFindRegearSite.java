package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterFindRegearSite extends Action {
    private final HunterRoute route;

    public HunterFindRegearSite(HunterRoute route) {
        super("find-regear-site");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegear regear = route.regear;
            regear.walkTarget = null;
            BlockPos origin = route.world.feet();
            for (BlockPos point : BlockPos.iterateOutwards(origin, 16, 16, 16)) {
                if (point.getSquaredDistance(origin) > 256 || regear.excludedSites.contains(point) || HunterRegearSite.find(route.world, point) == null) continue;
                regear.walkTarget = point.toImmutable();
                return Success.INSTANCE;
            }
            return fail(FailureCode.UNREACHABLE, "no safe regear site");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
