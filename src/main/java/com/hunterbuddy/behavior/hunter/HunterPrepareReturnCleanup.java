package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.List;
import net.minecraft.block.Blocks;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public final class HunterPrepareReturnCleanup extends Action {
    private final HunterCheckContext check;

    public HunterPrepareReturnCleanup(HunterCheckContext check) { super("prepare-return-frame-cleanup"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRoute route = check.route;
            List<BlockPos> frame = check.returnCrossing.placed().stream().map(HunterCheckPoint::block).toList();
            if (frame.stream().anyMatch(pos -> !route.world.loaded(pos))) return new Running("waiting for the original frame blocks to load");
            check.placed.forEach(route.outputs.mining()::forgetTemporaryBlock);
            check.placed.clear();
            frame.stream().filter(pos -> route.world.state(pos).isOf(Blocks.OBSIDIAN)).forEach(check.placed::add);
            if (check.placed.isEmpty()) {
                check.flags.add("FRAME_RECOVERED");
                return Success.INSTANCE;
            }
            BlockPos origin = check.returnCrossing.source().block().down();
            check.destinationPortal = HunterPortalShape.nearby(route.world, origin.up());
            Direction along = check.destinationPortal == null ? along(frame) : check.destinationPortal.along();
            Direction front = along.rotateYClockwise();
            BlockPos stand = origin.offset(front, 2);
            if (!standable(stand)) {
                front = front.getOpposite();
                stand = origin.offset(front, 2);
            }
            if (!standable(stand)) return fail(FailureCode.UNREACHABLE, "no standing space beside the original portal frame");
            check.site = new HunterPortalSite(origin, along, front, List.copyOf(check.placed), stand, false);
            check.obsidianBeforeBuild = route.world.count(Items.OBSIDIAN) + check.placed.size();
            check.obsidianCounted = true;
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private boolean standable(BlockPos pos) {
        return HunterPortalSite.solid(check.route.world, pos.down()) && HunterPortalSite.air(check.route.world, pos)
            && HunterPortalSite.air(check.route.world, pos.up());
    }

    private Direction along(List<BlockPos> frame) {
        int width = frame.stream().mapToInt(BlockPos::getX).max().orElseThrow() - frame.stream().mapToInt(BlockPos::getX).min().orElseThrow();
        int length = frame.stream().mapToInt(BlockPos::getZ).max().orElseThrow() - frame.stream().mapToInt(BlockPos::getZ).min().orElseThrow();
        return width > length ? Direction.EAST : Direction.SOUTH;
    }
}
