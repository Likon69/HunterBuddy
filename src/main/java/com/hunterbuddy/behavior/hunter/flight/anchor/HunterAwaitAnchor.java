package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import net.minecraft.util.math.BlockPos;

public final class HunterAwaitAnchor extends Action {
    private static final int BUILD_LIMIT_MARGIN = 10;
    private final HunterRoute route;
    private final boolean crossing;

    public HunterAwaitAnchor(HunterRoute route, boolean crossing) {
        super("await-anchor-moment");
        this.route = route;
        this.crossing = crossing;
        limit(600);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            Sensors sensors = ctx.sensors();
            if (sensors.inLava() || sensors.inWater() || sensors.submerged()) return fail(FailureCode.CONDITION_FALSE, "touched down before the anchor was placed");
            if (HunterGroundBelow.dryFloorUnderfoot(route.world())) return Success.INSTANCE;
            if (sensors.onGround() && HunterGroundBelow.drySupportUnderfoot(route.world())) return Success.INSTANCE;
            if (sensors.onGround()) return fail(FailureCode.CONDITION_FALSE, "touched down before the anchor was placed");
            if (!crossing) {
                var floor = HunterGroundBelow.scan(route.world(), HunterDropPhysics.Motion.of(sensors).feet());
                if (floor != null && floor.lava()) return fail(FailureCode.REFUSED, "lava under the drop");
                if (!HunterGroundBelow.safeDuringFall(route.world(), sensors, route.settings().integer("lava-anchor-margin"))) return fail(FailureCode.REFUSED,
                    "lava under the falling anchor");
            }
            if (anchorMoment(HunterDropPhysics.Motion.of(sensors))) return Success.INSTANCE;
            return new Running("falling to the build height limit");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private boolean anchorMoment(HunterDropPhysics.Motion motion) {
        BlockPos feet = motion.feet();
        return HunterDropPhysics.anchorMoment(motion) && belowBuildLimit(feet)
            && route.world().state(feet.down()).isReplaceable() && route.world().state(feet.down(2)).isReplaceable();
    }

    private boolean belowBuildLimit(BlockPos feet) {
        return HunterDimension.hasCeiling(route.world()) || feet.getY() <= route.world().topY() + 1 - BUILD_LIMIT_MARGIN;
    }
}
