package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.phys.AABB;

final class HunterAscentAbort extends Action {
    private static final double COLUMN_MARGIN = HunterCentring.PLAYER_WIDTH_BLOCKS / 2;
    private final HunterRoute route;
    private final HunterAscentRun run;

    HunterAscentAbort(HunterRoute route, HunterAscentRun run) {
        super("rocket-ascent-abort");
        this.route = route;
        this.run = run;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        Failure recorded = RecordFailure.recorded(ctx, HunterRunState.failureKey());
        boolean grounded = ctx.sensors().onGround();
        String reason = run.reason().isEmpty() ? recorded == null ? "unknown" : recorded.reason() : run.reason();
        run.note("abort", route.world().feet().getY(), "caught=" + grounded + " reason=" + reason + overhead());
        return fail(FailureCode.NO_OPTION, reason);
    }

    private String overhead() {
        BlockPos feet = route.world().feet();
        BlockPos above = feet.above(HunterAscentColumn.HEAD_CELLS_ABOVE_FEET);
        AABB column = new AABB(feet.getX() - COLUMN_MARGIN, feet.getY(), feet.getZ() - COLUMN_MARGIN, feet.getX() + 1 + COLUMN_MARGIN, feet.getY() + HunterAscentCheck.HEADROOM_CELLS, feet.getZ() + 1 + COLUMN_MARGIN);
        List<FallingBlockEntity> sand = route.world().client().level.getEntitiesOfClass(FallingBlockEntity.class, column, entity -> true);
        double nearest = sand.stream().mapToDouble(entity -> entity.getY() - feet.getY()).min().orElse(Double.NaN);
        return " above=" + BuiltInRegistries.BLOCK.getKey(route.world().state(above).getBlock()) + " fallingBlocksInColumn=" + HunterAscentColumn.read(route.world()).falling()
            + " fallingEntities=" + sand.size() + " nearestFallingDy=" + (sand.isEmpty() ? "none" : String.format(Locale.ROOT, "%.1f", nearest));
    }
}
