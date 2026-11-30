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

public final class HunterWalkToShore extends Action {
    private static final int WALK_TICKS = 100;
    private final HunterRoute route;
    private final Key<BlockPos> stand;
    private int ticks;

    public HunterWalkToShore(HunterRoute route, Key<BlockPos> stand) {
        super("swim-or-walk-to-lava-shore");
        this.route = route;
        this.stand = stand;
        limit(WALK_TICKS);
    }

    @Override
    protected void onActionStart(TickContext ctx) { ticks = 0; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos cell = ctx.bb().get(ctx.owner(), stand).orElse(null);
            if (cell == null) return fail(FailureCode.NO_OPTION, "shore cell is missing");
            if (!HunterLavaShore.standable(route.world(), cell)) return fail(FailureCode.NOT_CONFIRMED, "shore cell is no longer a dry standing cell");
            Sensors sensors = ctx.sensors();
            if (sensors.onGround() && !sensors.inLava() && HunterLavaTerrain.feet(sensors).equals(cell)) return Success.INSTANCE;
            ticks++;
            HunterManualWalk.toward(route.outputs(), ctx.owner(), sensors, cell.getX() + 0.5 - sensors.x(), cell.getZ() + 0.5 - sensors.z());
            route.outputs().movement(ctx.owner(), new MovementIntent(true, false, false, false, sensors.inLava() || sensors.onGround(), false, false));
            return new Running("moving to the dry cell " + cell.toShortString());
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
