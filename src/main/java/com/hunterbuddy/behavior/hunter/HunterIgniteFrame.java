package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.Direction;

public final class HunterIgniteFrame extends Action {
    private final HunterCheckContext check;

    public HunterIgniteFrame(HunterCheckContext check) {
        super("ignite-frame");
        this.check = check;
        limit(check.route.settings.integer("portal-stage-seconds") * 20);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            NodeResult result = check.route.outputs.placement().ignite(ctx, check.site.origin(), Direction.UP);
            if (!(result instanceof Success)) return result;
            HunterPortalShape shape = HunterPortalShape.read(check.route.world, check.site.origin().up());
            if (shape == null) return new Running("waiting for confirmed nether portal interior");
            check.sourcePortal = shape;
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
