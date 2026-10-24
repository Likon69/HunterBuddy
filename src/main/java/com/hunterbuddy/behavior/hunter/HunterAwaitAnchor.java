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
import net.minecraft.util.math.MathHelper;

public final class HunterAwaitAnchor extends Action {
    private static final double MAX_DRIFT_PER_BLOCK = 0.45;
    private static final int BUILD_LIMIT_MARGIN = 10;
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
            if (sensors.onGround() || sensors.inWater() || sensors.submerged()) return fail(FailureCode.CONDITION_FALSE, "touched down before the anchor was placed");
            if (!HunterGroundBelow.safeDuringFall(route.world, sensors, route.settings.integer("lava-anchor-margin"))) return fail(FailureCode.REFUSED, "lava under the falling anchor");
            if (moment(HunterDropPhysics.Motion.of(sensors), HunterDimension.hasCeiling(route.world), route.world.topY(),
                !HunterRegearBox.filled(route.world, route.world.feet().down()), !HunterRegearBox.filled(route.world, route.world.feet().down(2)))) return Success.INSTANCE;
            return new Running("falling to the anchor moment");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    static BlockPos dropCell(Sensors sensors) { return dropCell(HunterDropPhysics.Motion.of(sensors)); }

    static BlockPos dropCell(HunterDropPhysics.Motion motion) {
        double ticks = ticksPerBlock(motion);
        int dx = MathHelper.clamp((int) Math.round(motion.vx() * ticks), -1, 1);
        int dz = MathHelper.clamp((int) Math.round(motion.vz() * ticks), -1, 1);
        return motion.feet().add(dx, -1, dz);
    }

    static boolean moment(HunterDropPhysics.Motion motion, boolean ceiling, int topY, boolean clearBelow, boolean clearTwoBelow) {
        return (ceiling || motion.feet().getY() <= topY + 1 - BUILD_LIMIT_MARGIN)
            && clearBelow && clearTwoBelow && motion.vy() < 0.02
            && Math.hypot(motion.vx(), motion.vz()) * ticksPerBlock(motion) <= MAX_DRIFT_PER_BLOCK;
    }

    private static double ticksPerBlock(HunterDropPhysics.Motion motion) { return 1.0 / -Math.min(-0.1, motion.vy()); }
}
