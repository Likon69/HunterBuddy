package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalGeometry;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterManualWalk;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.mc.runtime.Conditions;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.MovementIntent;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;

public final class HunterStepOnto extends Action {
    private final HunterCheckContext check;
    private final Supplier<BlockPos> target;
    public static final double FINAL_REACH = 0.25;
    private final double reach;
    private final boolean running;
    private final boolean stoppedByServerRollback;
    private int ticks;
    private long setbacksAtStart;
    private boolean rollbackNoted;
    private boolean stepUpNoted;

    public HunterStepOnto(HunterCheckContext check, Supplier<BlockPos> target) { this(check, target, false, FINAL_REACH); }

    public HunterStepOnto(HunterCheckContext check, Supplier<BlockPos> target, boolean running, double reach) { this(check, target, running, reach, false); }

    public HunterStepOnto(HunterCheckContext check, Supplier<BlockPos> target, boolean running, double reach, boolean stoppedByServerRollback) {
        super("walk-onto-aerial-cell");
        this.stoppedByServerRollback = stoppedByServerRollback;
        this.check = check;
        this.target = target;
        this.running = running;
        this.reach = reach;
    }

    @Override
    protected void onActionStart(TickContext ctx) { ticks = 0; rollbackNoted = false; stepUpNoted = false; setbacksAtStart = ctx.sensors().setbacks(); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            Sensors sensors = ctx.sensors();
            if (HunterDimension.from(sensors.dimensionKey()) != check.originDimension()) return Success.INSTANCE;
            BlockPos cell = target.get();
            var world = check.route().world();
            if (cell == null || !world.loaded(cell) || !world.inBounds(cell.above())) return fail(FailureCode.UNREACHABLE, "aerial walk target is unavailable");
            if (stoppedByServerRollback && check.platformWalk().rolledBack(check.platform().cell(), sensors.setbacks())) {
                if (!rollbackNoted) check.route().runtime().log("STEP_ONTO_STOPPED reason=server-rollback setbacks=" + check.platformWalk().setbacksSince(sensors.setbacks()) + " air=" + check.platformWalk().airPlatform());
                rollbackNoted = true;
                return fail(FailureCode.REFUSED, "the server rolled the walk back");
            }
            if (!HunterPortalGeometry.supported(world, cell)) return fail(FailureCode.REFUSED, "aerial walk target has no solid support");
            double dx = cell.getX() + 0.5 - sensors.x();
            double dz = cell.getZ() + 0.5 - sensors.z();
            if (sensors.onGround() && sensors.feetY() == cell.getY() && Math.hypot(dx, dz) <= reach) return Success.INSTANCE;
            if (sensors.y() < cell.getY() - 1.1 || sensors.y() > cell.getY() + 2) return fail(FailureCode.UNREACHABLE, "aerial walk exceeds one block of height");
            boolean stepUp = cell.getY() > sensors.feetY();
            if (stepUp && !stepUpNoted && sensors.setbacks() > setbacksAtStart) {
                stepUpNoted = true;
                check.route().runtime().log("STEP_UP_REFUSED_BLOCKS feet=" + world.feet().toShortString() + " target=" + cell.toShortString() + " column=" + column(world, world.feet(), 0, 0)
                    + " ahead=" + column(world, world.feet(), Integer.signum((int) Math.round(dx)), Integer.signum((int) Math.round(dz))) + " targetColumn=" + column(world, cell.below(), 0, 0)
                    + " pending=" + check.route().pendingCells().anyPending(check.route().runState().clockTick()) + " setbacks=" + (sensors.setbacks() - setbacksAtStart));
            }
            if (running) HunterManualWalk.run(check.route().outputs(), ctx.owner(), sensors, dx, dz, edgeAhead(world, sensors, dx, dz));
            else {
                ticks++;
                HunterManualWalk.toward(check.route().outputs(), ctx.owner(), sensors, dx, dz);
            }
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            if (cell.getY() > sensors.feetY() && Math.abs(Conditions.wrap(yaw - sensors.yaw())) < 30) {
                check.route().outputs().movement(ctx.owner(), new MovementIntent(true, false, false, false, sensors.onGround(), true, false));
            }
            return new Running("walking on the aerial portal structure");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private static String column(WorldReader world, BlockPos feet, int dx, int dz) {
        StringBuilder text = new StringBuilder();
        for (int dy = -1; dy <= 3; dy++) {
            BlockPos pos = feet.offset(dx, dy, dz);
            text.append(dy).append(':').append(world.loaded(pos) ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(world.state(pos).getBlock()).getPath() : "unloaded").append(dy < 3 ? "," : "");
        }
        return "[" + text + "]";
    }

    private static boolean edgeAhead(WorldReader world, Sensors sensors, double dx, double dz) {
        double distance = Math.hypot(dx, dz);
        if (distance < 1.0E-6) return false;
        BlockPos ahead = BlockPos.containing(sensors.x() + dx / distance * HunterManualWalk.SNEAK_DISTANCE, sensors.y(),
            sensors.z() + dz / distance * HunterManualWalk.SNEAK_DISTANCE);
        return !HunterPortalGeometry.supported(world, ahead);
    }
}
