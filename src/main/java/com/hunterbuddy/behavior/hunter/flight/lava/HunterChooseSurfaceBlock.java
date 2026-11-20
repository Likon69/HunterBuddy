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

public final class HunterChooseSurfaceBlock extends Action {
    private final HunterRoute route;
    private final Key<BlockPos> block;

    public HunterChooseSurfaceBlock(HunterRoute route, Key<BlockPos> block) {
        super("choose-surface-block-beside");
        this.route = route;
        this.block = block;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos cell = HunterLavaTerrain.surfaceCell(route.world(), ctx.sensors());
            if (cell == null) return fail(FailureCode.NO_OPTION, "no replaceable cell beside the bot at the surface level");
            ctx.bb().set(ctx.owner(), block, cell);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
