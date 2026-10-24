package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterAwaitPortalStand extends Action {
    private final HunterCheckContext check;

    public HunterAwaitPortalStand(HunterCheckContext check) { super("await-existing-solid-portal-stand"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!ctx.sensors().onGround()) return new Running("falling onto the existing portal support");
            var feet = HunterDropPhysics.Motion.of(ctx.sensors()).feet();
            check.drop.log(check.route, "PORTAL_STALL", "check=" + check.id + " attempt=" + check.aim.attemptNumber(), feet.down());
            if (!HunterPortalGeometry.acceptedAnchor(feet.down(), check.reused.stand(), check.reused.normal())
                || !HunterAnchorSupport.solidStand(check.route.world, feet)) return fail(FailureCode.UNREACHABLE, "touched down away from the portal stand");
            check.platform.standOn(feet.down());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
