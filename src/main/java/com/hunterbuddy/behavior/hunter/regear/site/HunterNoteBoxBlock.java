package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

public final class HunterNoteBoxBlock extends Action {
    private final HunterRoute route;
    private final Key<BlockPos> key;

    public HunterNoteBoxBlock(HunterRoute route, Key<BlockPos> key) {
        super("note-box-block");
        this.route = route;
        this.key = key;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos pos = ctx.bb().get(ctx.owner(), key).orElse(null);
            if (pos == null) return fail(FailureCode.NO_OPTION, "box block position is missing");
            if (!route.world().loaded(pos) || !route.world().state(pos).is(Blocks.OBSIDIAN)) {
                return fail(FailureCode.NOT_CONFIRMED, "no obsidian at " + pos.toShortString() + " after the placement");
            }
            HunterRegearBox box = route.regear().box();
            BlockPos block = pos.immutable();
            if (!box.known()) box.locate(block);
            box.notePlaced(block);
            if (box.floor().contains(block)) route.outputs().mining().forgetTemporaryBlock(block);
            else route.outputs().mining().trackTemporaryBlock(block);
            route.regear().save(ctx, "box-block");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
