package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;

public final class HunterReleaseBoxTool extends Action {
    private final HunterRoute route;
    private final BlockPos pos;

    public HunterReleaseBoxTool(HunterRoute route, BlockPos pos) {
        super("release-box-tool");
        this.route = route;
        this.pos = pos.toImmutable();
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.regear.releaseTool();
            route.outputs.mining().forgetTemporaryBlock(pos);
            boolean broken = route.world.loaded(pos) && !route.world.state(pos).isOf(Blocks.OBSIDIAN);
            if (broken) route.regear.box.placed.remove(pos);
            route.regear.save(ctx, broken ? "box-block-broken" : "box-block-left");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
