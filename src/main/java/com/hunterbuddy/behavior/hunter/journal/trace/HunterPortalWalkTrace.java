package com.hunterbuddy.behavior.hunter.journal.trace;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.Failure;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.nodes.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.Parallel;
import com.hunterbuddy.behavior.nodes.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.RecordFailure;
import com.hunterbuddy.behavior.nodes.RestartPolicy;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Succeed;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterPortalWalkTrace extends Action {
    private static final Key<String> FAILURE = new Key<>("portal-walk-failure", String.class, Scope.OWNER, false);
    private final HunterCheckContext check;
    private final String walkName;
    private final Supplier<BlockPos> target;
    private long setbacks;
    private String dimension;
    private boolean reported;

    private HunterPortalWalkTrace(HunterCheckContext check, String walkName, Supplier<BlockPos> target) {
        super("observe-portal-walk");
        this.check = check;
        this.walkName = walkName;
        this.target = target;
        limit(Integer.MAX_VALUE);
    }

    public static Node build(HunterCheckContext check, String name, Supplier<BlockPos> target, Node walk) {
        HunterPortalWalkTrace trace = new HunterPortalWalkTrace(check, name, target);
        Node measured = new Sequence("trace-portal-walk",
            recordWalkStart(trace),
            new Selector("capture-walk-result", new RecordFailure(FAILURE, walk), new Succeed()),
            recordWalkResult(trace));
        return new Parallel("walk-with-result-trace", ParallelPolicy.MAIN, RestartPolicy.ONCE, measured, trace);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) { return new Running("observing portal walk"); }

    @Override
    protected void onActionStop(TickContext ctx, ExitReason reason) {
        if (!reported) record(ctx, reason.name());
    }

    private void record(TickContext ctx, String reason) {
        var sensors = ctx.sensors();
        BlockPos cell = sensors.dimensionKey().equals(dimension) ? target.get() : null;
        String distance = cell == null ? "unknown" : String.format(Locale.ROOT, "%.2f",
            Math.hypot(cell.getX() + 0.5 - sensors.x(), cell.getZ() + 0.5 - sensors.z()));
        boolean sneak = check.route().world().available() && check.route().world().client().player.isSneaking();
        reported = true;
        check.route().runtime().log("PORTAL_WALK_END check=" + check.id() + " walk=" + walkName + " distance=" + distance
            + " onGround=" + sensors.onGround() + " sneak=" + sneak + " setbacks=" + (sensors.setbacks() - setbacks)
            + " reason=" + reason);
    }

    private static Node recordWalkStart(HunterPortalWalkTrace trace) {
        return new InventoryMilestone("record-walk-start", ctx -> {
                trace.setbacks = ctx.sensors().setbacks();
                trace.dimension = ctx.sensors().dimensionKey();
                trace.reported = false;
            });
    }

    private static Node recordWalkResult(HunterPortalWalkTrace trace) {
        return new InventoryMilestone("record-walk-result", ctx -> {
                Failure failure = RecordFailure.recorded(ctx, FAILURE);
                trace.record(ctx, failure == null ? "reached" : failure.code() + ": " + failure.reason());
                if (failure != null) throw new OperationFailure(failure.code(), failure.reason());
            });
    }
}
