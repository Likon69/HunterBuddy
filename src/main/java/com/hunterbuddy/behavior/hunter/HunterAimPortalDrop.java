package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterAimPortalDrop extends Action {
    private final HunterCheckContext check;

    public HunterAimPortalDrop(HunterCheckContext check) { super("aim-portal-from-predicted-drop"); this.check = check; limit(Integer.MAX_VALUE); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (check.reuseShape != null) {
                var prediction = HunterAirDrop.predict(check.route, ctx.sensors());
                check.target = new BlockPos(check.stand.getX(), (int) Math.ceil(check.stand.getY() - 1 + prediction.fall()), check.stand.getZ());
            }
            return new Running("updating portal altitude from the anchor prediction");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
