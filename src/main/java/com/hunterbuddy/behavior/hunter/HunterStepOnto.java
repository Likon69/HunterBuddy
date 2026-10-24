package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.Conditions;
import com.hunterbuddy.behavior.resource.MovementIntent;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterStepOnto extends Action {
    private final HunterCheckContext check;
    private final Supplier<BlockPos> target;
    private int ticks;

    public HunterStepOnto(HunterCheckContext check, Supplier<BlockPos> target) { super("walk-onto-aerial-cell"); this.check = check; this.target = target; }

    @Override
    protected void onActionStart(TickContext ctx) { ticks = 0; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            Sensors sensors = ctx.sensors();
            if (HunterDimension.from(sensors.dimensionKey()) != check.originDimension) return Success.INSTANCE;
            BlockPos cell = target.get();
            var world = check.route.world;
            if (cell == null || !world.loaded(cell) || !world.inBounds(cell.up())) return fail(FailureCode.UNREACHABLE, "aerial walk target is unavailable");
            if (!world.state(cell.down()).isFullCube(world.client().world, cell.down())) return fail(FailureCode.REFUSED, "aerial walk target has no solid support");
            double dx = cell.getX() + 0.5 - sensors.x();
            double dz = cell.getZ() + 0.5 - sensors.z();
            if (sensors.onGround() && sensors.feetY() == cell.getY() && Math.hypot(dx, dz) <= 0.25) return Success.INSTANCE;
            if (sensors.y() < cell.getY() - 1.1 || sensors.y() > cell.getY() + 2) return fail(FailureCode.UNREACHABLE, "aerial walk exceeds one block of height");
            HunterManualWalk.toward(check.route.outputs, ctx.owner(), sensors, dx, dz, ++ticks);
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            if (cell.getY() > sensors.feetY() && Math.abs(Conditions.wrap(yaw - sensors.yaw())) < 30) {
                check.route.outputs.movement(ctx.owner(), new MovementIntent(true, false, false, false, sensors.onGround(), true, false));
            }
            return new Running("walking on the aerial portal structure");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
