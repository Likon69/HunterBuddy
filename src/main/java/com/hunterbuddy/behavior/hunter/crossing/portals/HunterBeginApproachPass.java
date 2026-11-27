package com.hunterbuddy.behavior.hunter.crossing.portals;

import net.minecraft.util.math.BlockPos;
import com.hunterbuddy.behavior.hunter.flight.following.HunterTrailCourse;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;

final class HunterBeginApproachPass extends Action {
    private final HunterCheckContext check;
    private final HunterPortalApproach approach;

    HunterBeginApproachPass(HunterCheckContext check, HunterPortalApproach approach) {
        super("begin-portal-approach-pass");
        this.check = check;
        this.approach = approach;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (HunterGonePortal.gone(check)) {
            HunterGonePortal.forget(check);
            return fail(FailureCode.NO_OPTION, "seen portal is gone");
        }
        Sensors sensors = ctx.sensors();
        BlockPos stand = check.reused().stand();
        boolean near = stand != null && Math.sqrt(stand.getSquaredDistance(sensors.x(), sensors.y(), sensors.z())) < HunterTrailCourse.landingRisk(sensors, check.route().settings());
        boolean airborne = sensors.gliding() || !sensors.onGround() && !sensors.inWater() && !sensors.inLava() && !near;
        approach.noteObsidian(check.route().player().obsidian());
        HunterPortalApproachStep step = approach.choose(airborne);
        check.reused().startApproach(check.route().runState().clockTick());
        check.route().runtime().log("PORTAL_APPROACH check=" + check.id() + " step=" + step.label() + " attempt=" + approach.attempt()
            + " reason=" + approach.reason() + (step == HunterPortalApproachStep.SET_DOWN ? " mode=set-down-in-place" : "")
            + (step == HunterPortalApproachStep.WALK || step == HunterPortalApproachStep.WALK_BREAK ? " edit=" + HunterApproachEdit.label(check, approach) : ""));
        ctx.progress("portal approach pass " + approach.attempt());
        return Success.INSTANCE;
    }
}
