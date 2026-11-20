package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterManualWalk;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import net.minecraft.util.math.BlockPos;

public final class HunterStepAside extends Action {
    private static final int LIMIT = 60;
    private final HunterRoute route;
    private final BlockPos cell;
    private int ticks;

    public HunterStepAside(HunterRoute route, BlockPos cell) {
        super("step-aside");
        this.route = route;
        this.cell = cell.toImmutable();
        limit(LIMIT + 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        ticks = 0;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegearBox box = route.regear().box();
            if (!box.known() || !HunterRegearBox.occupies(route.world(), cell) || ++ticks > LIMIT) return Success.INSTANCE;
            BlockPos target = box.farthestFloor(cell);
            Sensors sensors = ctx.sensors();
            HunterManualWalk.toward(route.outputs(), ctx.owner(), sensors, target.getX() + 0.5 - sensors.x(), target.getZ() + 0.5 - sensors.z(), ticks);
            return new Running("stepping away from the box cell " + cell.toShortString());
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
