package com.hunterbuddy.behavior.nodes.flight;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.flight.FlightTerrain;
import com.hunterbuddy.behavior.mc.world.MineGeometry;
import com.hunterbuddy.behavior.resource.MovementIntent;
import java.util.List;
import net.minecraft.util.math.BlockPos;
import com.hunterbuddy.behavior.nodes.world.BreakBlock;
import com.hunterbuddy.behavior.nodes.timing.Timeout;

public final class ClearLaunchHeadroom extends Action {
    private static final Key<BlockPos> BLOCK = new Key<>("launch-headroom-block", BlockPos.class, Scope.OWNER, false);
    private final FlightPlan plan;
    private final boolean through;
    private final Node mining;
    private BlockPos base;
    private int height;

    public ClearLaunchHeadroom(FlightPlan plan) {
        this(plan, false);
    }

    public ClearLaunchHeadroom(FlightPlan plan, boolean through) {
        super(through ? "clear-next-through-pillar-block" : "clear-authorized-launch-column-with-jump-reach");
        this.plan = plan;
        this.through = through;
        mining = new Timeout(300, new BreakBlock(BLOCK, true, plan.world, plan.outputs));
        limit(2400);
    }

    @Override
    public List<Node> children() {
        return List.of(mining);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        base = plan.world.feet();
        height = 2;
        mining.resetMemory();
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (plan.nativeMovement()) return new Running("waiting for native movement before clearing launch air");
        if (plan.world.feet().getX() != base.getX() || plan.world.feet().getZ() != base.getZ()
            || !MineGeometry.clear(plan.world, base) || !MineGeometry.clear(plan.world, base.up())
            || !FlightTerrain.launchSupport(plan.world, base.down())) return fail(FailureCode.UNREACHABLE, "launch support changed");
        int top = through ? 2 : 6;
        if (through && (!plan.world.inBounds(base.up(2)) || !plan.world.loaded(base.up(2))
            || !plan.world.state(base).getFluidState().isEmpty() || !plan.world.state(base.up()).getFluidState().isEmpty())) {
            return fail(FailureCode.REFUSED, "through-pillar headroom is unavailable or flooded");
        }
        while (height <= top && plan.world.state(base.up(height)).isAir()) {
            mining.halt(ctx, ExitReason.COMPLETED);
            mining.resetMemory();
            height++;
        }
        if (height > top) return ctx.sensors().onGround() ? Success.INSTANCE
            : new Running("waiting to land on launch support after clearing");
        BlockPos point = base.up(height);
        var rule = plan.outputs.mining().breakRule();
        if (through ? !FindLaunchPreparation.canClearThrough(plan, base, point) : rule == null || !rule.test(base) || !rule.test(point)
            || MineGeometry.lavaAdjacent(plan.world, point) || MineGeometry.fallingAbove(plan.world, point)
            || plan.outputs.mining().protectedBlock(point) || plan.world.client().world.getBlockEntity(point) != null) {
            return fail(FailureCode.REFUSED, "launch air cannot be safely cleared inside the zone");
        }
        ctx.bb().set(ctx.owner(), BLOCK, point);
        boolean jump = point.getY() + 0.5 - (base.getY() + plan.world.client().player.getStandingEyeHeight()) > 4.5;
        plan.outputs.movement(ctx.owner(), new MovementIntent(false, false, false, false, jump, false, false));
        double reach = Math.sqrt(point.getSquaredDistance(plan.world.client().player.getEyePos()));
        if (reach > 4.5) return new Running("jumping into reach of the highest launch obstruction");
        NodeResult result = mining.execute(ctx);
        if (result instanceof Failure failure && failure.code() == FailureCode.UNREACHABLE && jump) {
            mining.resetMemory();
            return new Running("retrying launch obstruction from jump reach");
        }
        if (result instanceof Success) {
            mining.resetMemory();
            height++;
            return new Running("launch obstruction cleared");
        }
        return result;
    }
}
