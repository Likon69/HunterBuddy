package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalSite;
import net.minecraft.util.math.Direction;

public final class HunterFindAerialSite extends Action {
    private final HunterCheckContext check;

    public HunterFindAerialSite(HunterCheckContext check) { super("find-aerial-site"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            Direction direction = check.route().world().client().player.getHorizontalFacing();
            for (int turn = 0; turn < 4; turn++, direction = direction.rotateYClockwise()) {
                HunterPortalSite site = HunterPortalSite.aerial(check.route().world(), check.platform().cell().up(), direction,
                    cell -> check.route().pendingCells().pending(cell, ctx.tick()));
                if (site != null) { check.portalState().chooseSite(site); return Success.INSTANCE; }
            }
            return fail(FailureCode.UNREACHABLE, "no free aerial portal site");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
