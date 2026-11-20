package com.hunterbuddy.behavior.hunter.flight.lava;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterManualWalk;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.resource.MovementIntent;
import net.minecraft.util.math.BlockPos;

public final class HunterClimbOntoBlock extends Action {
    private static final int CLIMB_TICKS = 100;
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
            HunterManualWalk.toward(route.outputs(), ctx.owner(), sensors, cell.getX() + 0.5 - sensors.x(), cell.getZ() + 0.5 - sensors.z(), ++ticks);
            route.outputs().movement(ctx.owner(), new MovementIntent(true, false, false, false, true, false, false));
            return new Running("swimming and jumping onto the placed block " + cell.toShortString());
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
