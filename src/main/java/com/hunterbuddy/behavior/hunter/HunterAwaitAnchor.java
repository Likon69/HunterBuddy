package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.resource.MovementIntent;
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
            if (moment(sensors)) return Success.INSTANCE;
            if (sensors.gliding()) route.outputs.movement(ctx.owner(), new MovementIntent(false, false, false, false, false, true, false));
            return new Running("falling to the anchor moment");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    static BlockPos dropCell(Sensors sensors) {
        double ticks = ticksPerBlock(sensors);
        int dx = MathHelper.clamp((int) Math.round(sensors.velocityX() * ticks), -1, 1);
        int dz = MathHelper.clamp((int) Math.round(sensors.velocityZ() * ticks), -1, 1);
        return new BlockPos(sensors.feetX() + dx, sensors.feetY() - 1, sensors.feetZ() + dz);
    }

    private boolean moment(Sensors sensors) {
        boolean ceiling = route.world.client().world.getDimension().hasCeiling();
        BlockPos feet = route.world.feet();
        return (ceiling || sensors.feetY() <= route.world.topY() + 1 - BUILD_LIMIT_MARGIN)
            && !HunterRegearBox.filled(route.world, feet.down()) && !HunterRegearBox.filled(route.world, feet.down(2))
            && sensors.velocityY() < 0.02
            && Math.hypot(sensors.velocityX(), sensors.velocityZ()) * ticksPerBlock(sensors) <= MAX_DRIFT_PER_BLOCK;
    }

    private static double ticksPerBlock(Sensors sensors) {
        return 1.0 / -Math.min(-0.1, sensors.velocityY());
    }
}
