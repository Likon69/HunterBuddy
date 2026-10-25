package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterAwaitAnchor extends Action {
    private static final int BUILD_LIMIT_MARGIN = 10;
    private static final double MAXIMUM_RISING_SPEED = 0.02;
    private final HunterRoute route;

    public HunterAwaitAnchor(HunterRoute route) {
        super("await-anchor-moment");
        this.route = route;
        limit(600);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            Sensors sensors = ctx.sensors();
            if (sensors.inWater() || sensors.submerged()) return fail(FailureCode.CONDITION_FALSE, "touched down before the anchor was placed");
            if (sensors.onGround()) return HunterGroundBelow.dryFloorUnderfoot(route.world) ? Success.INSTANCE : fail(FailureCode.CONDITION_FALSE, "touched down before the anchor was placed");
            if (!HunterGroundBelow.safeDuringFall(route.world, sensors, route.settings.integer("lava-anchor-margin"))) return fail(FailureCode.REFUSED, "lava under the falling anchor");
            if (anchorMoment(HunterDropPhysics.Motion.of(sensors))) return Success.INSTANCE;
            return new Running("falling to the build height limit");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private boolean anchorMoment(HunterDropPhysics.Motion motion) {
        BlockPos feet = motion.feet();
        return motion.vy() < MAXIMUM_RISING_SPEED && belowBuildLimit(feet)
            && !HunterRegearBox.filled(route.world, feet.down()) && !HunterRegearBox.filled(route.world, feet.down(2));
    }

    private boolean belowBuildLimit(BlockPos feet) {
        return HunterDimension.hasCeiling(route.world) || feet.getY() <= route.world.topY() + 1 - BUILD_LIMIT_MARGIN;
    }
}
