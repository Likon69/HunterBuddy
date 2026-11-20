package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropPhysics;
import net.minecraft.util.math.BlockPos;

public final class HunterAimPortalDrop extends Action {
    private final HunterCheckContext check;

    public HunterAimPortalDrop(HunterCheckContext check) { super("aim-portal-from-predicted-drop"); this.check = check; limit(Integer.MAX_VALUE); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (check.reused().shape() != null) {
                var prediction = HunterDropPhysics.predict(ctx.sensors());
                BlockPos stand = check.reused().stand();
                check.aim().adjustAltitude(new BlockPos(stand.getX(), (int) Math.ceil(stand.getY() - 1 + prediction.fall()), stand.getZ()));
            }
            return new Running("updating portal altitude from the anchor prediction");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
