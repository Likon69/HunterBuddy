package com.hunterbuddy.behavior.hunter.flight.lava;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterManualWalk;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.resource.MovementIntent;
import net.minecraft.util.math.BlockPos;

public final class HunterClimbOntoBlock extends Action {
    private static final int CLIMB_TICKS = 100;
    private static final int CLIMB_LOG_TICKS = 20;
    private final HunterRoute route;
    private final Key<BlockPos> block;
    private int ticks;

    public HunterClimbOntoBlock(HunterRoute route, Key<BlockPos> block) {
        super("climb-onto-placed-block");
        this.route = route;
        this.block = block;
        limit(CLIMB_TICKS);
    }

    @Override
    protected void onActionStart(TickContext ctx) { ticks = 0; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos cell = ctx.bb().get(ctx.owner(), block).orElse(null);
            if (cell == null) return fail(FailureCode.NO_OPTION, "climb block is missing");
            if (!route.world().loaded(cell) || route.world().state(cell).isReplaceable()) return fail(FailureCode.NOT_CONFIRMED, "no block to climb at " + cell.toShortString());
            Sensors sensors = ctx.sensors();
            if (sensors.onGround() && !sensors.inLava() && HunterLavaTerrain.feet(sensors).equals(cell.up())) return Success.INSTANCE;
            if (ticks % CLIMB_LOG_TICKS == 0) route.runtime().log("LAVA_CLIMB feet=" + sensors.feetX() + "," + sensors.feetY() + "," + sensors.feetZ()
                + " block=" + cell.toShortString() + " onGround=" + sensors.onGround() + " inLava=" + sensors.inLava() + " ticks=" + ticks);
            ticks++;
            HunterManualWalk.toward(route.outputs(), ctx.owner(), sensors, cell.getX() + 0.5 - sensors.x(), cell.getZ() + 0.5 - sensors.z());
            route.outputs().movement(ctx.owner(), new MovementIntent(true, false, false, false, true, false, false));
            return new Running("swimming and jumping onto the placed block " + cell.toShortString());
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
