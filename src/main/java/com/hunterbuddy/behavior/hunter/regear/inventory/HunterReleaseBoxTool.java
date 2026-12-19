package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

public final class HunterReleaseBoxTool extends Action {
    private final HunterRoute route;
    private final BlockPos pos;

    public HunterReleaseBoxTool(HunterRoute route, BlockPos pos) {
        super("release-box-tool");
        this.route = route;
        this.pos = pos.immutable();
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.regear().releaseTool();
            route.outputs().mining().forgetTemporaryBlock(pos);
            boolean broken = route.world().loaded(pos) && !route.world().state(pos).is(Blocks.OBSIDIAN);
            if (broken) route.regear().box().noteRemoved(pos);
            route.regear().save(ctx, broken ? "box-block-broken" : "box-block-left");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
