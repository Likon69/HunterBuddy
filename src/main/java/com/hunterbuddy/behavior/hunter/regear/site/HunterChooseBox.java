package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import net.minecraft.util.math.BlockPos;

public final class HunterChooseBox extends Action {
    private final HunterRoute route;

    public HunterChooseBox(HunterRoute route) {
        super("choose-box-here");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos ground = route.world().feet().down();
            for (int dx = 0; dx <= 1; dx++) {
                for (int dz = 0; dz <= 1; dz++) {
                    BlockPos candidate = ground.add(-dx, 0, -dz);
                    if (route.regear().rejectedBoxes().contains(candidate) || !HunterRegearBox.fits(route.world(), candidate)) continue;
                    route.regear().box().locate(candidate.toImmutable());
                    route.runtime().log("REGEAR_BOX_SITE center=" + candidate.toShortString());
                    route.regear().save(ctx, "box-site");
                    return Success.INSTANCE;
                }
            }
            return fail(FailureCode.UNREACHABLE, "no 2x2 box placement holds around " + ground.toShortString());
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
