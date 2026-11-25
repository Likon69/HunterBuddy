package com.hunterbuddy.behavior.hunter.flight.lava;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import net.minecraft.util.math.BlockPos;

public final class HunterFindLavaShore extends Action {
    private static final int SURFACE_CLIMB_COST = 1;
    private final HunterRoute route;
    private final Key<BlockPos> stand;

    public HunterFindLavaShore(HunterRoute route, Key<BlockPos> stand) {
        super("find-shorter-lava-shore");
        this.route = route;
        this.stand = stand;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos feet = HunterLavaTerrain.feet(ctx.sensors());
            int reach = route.settings().integer("lava-shore-reach");
            BlockPos shore = HunterLavaShore.nearestStand(route.world(), feet, reach, route.settings().integer("lava-shore-scan"));
            if (shore == null) return fail(FailureCode.NO_OPTION, "no dry standing cell within reach");
            int lavaAbove = HunterLavaTerrain.lavaAboveHead(route.world(), reach + SURFACE_CLIMB_COST);
            int surfaceCost = lavaAbove + SURFACE_CLIMB_COST;
            if (lavaAbove > 0 && (int) Math.ceil(Math.sqrt(shore.getSquaredDistance(feet))) >= surfaceCost) return fail(FailureCode.NO_OPTION, "the shore is not shorter than the surface exit");
            ctx.bb().set(ctx.owner(), stand, shore);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
