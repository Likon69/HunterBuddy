package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAnchorSupport;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import net.minecraft.core.BlockPos;

public final class HunterChooseFrameLanding extends Action {
    private final FlightPlan plan;
    private final HunterCheckContext check;

    public HunterChooseFrameLanding(FlightPlan plan, HunterCheckContext check) { super("choose-existing-frame-support-landing"); this.plan = plan; this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos support = check.platform().cell();
            if (support == null || !HunterAnchorSupport.solidStand(plan.world(), support.above())) return fail(FailureCode.UNREACHABLE, "existing frame support is not a loaded clear dry landing");
            plan.course().choosePortalLanding(support.above());
            check.route().runtime().log("FRAME_SUPPORT_LANDING check=" + check.id() + " cell=" + support.toShortString());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
