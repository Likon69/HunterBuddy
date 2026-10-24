package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.resource.LookIntent;

public final class HunterPitchUpFromLava extends Action {
    private static final float CLIMB_PITCH = -60f;
    private final HunterRoute route;

    public HunterPitchUpFromLava(HunterRoute route) {
        super("pitch-up-until-clear-of-lava");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (route.lava.glideClearOfLava(ctx.sensors())) return Success.INSTANCE;
            route.outputs.look(ctx.owner(), new LookIntent(ctx.sensors().yaw(), CLIMB_PITCH));
            return new Running("holding the pitch up above the lava");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
