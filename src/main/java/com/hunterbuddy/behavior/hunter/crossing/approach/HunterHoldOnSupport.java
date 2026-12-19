package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCentring;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.nodes.flow.Parallel;
import com.hunterbuddy.behavior.nodes.flow.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.nodes.recovery.RestartPolicy;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.MovementIntent;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;

public final class HunterHoldOnSupport extends Action {
    private final HunterRoute route;
    private final Supplier<BlockPos> support;
    private final HunterPlatformWalk walk;
    private String lastState = "";
    private boolean setbackNoted;

    public HunterHoldOnSupport(HunterRoute route, Supplier<BlockPos> support, HunterPlatformWalk walk) {
        super("hold-on-the-support");
        this.route = route;
        this.support = support;
        this.walk = walk;
    }

    static boolean mayContinue(boolean onSupport, boolean centred, boolean airPlatform, boolean walkRolledBack) { return onSupport && (centred || airPlatform || walkRolledBack); }

    public static boolean onSupport(BlockPos feet, BlockPos support) {
        return support != null && feet.getX() == support.getX() && feet.getZ() == support.getZ() && feet.getY() >= support.getY() + 1;
    }

    public static boolean onSupport(HunterCheckContext check) {
        return onSupport(check.route().world().feet(), check.platform().cell());
    }

    public static boolean centred(HunterCheckContext check, Sensors sensors) {
        BlockPos cell = check.platform().cell();
        return onSupport(check) && !offset(sensors.x(), sensors.z(), cell).off();
    }

    private static HunterCentring.Offset offset(double x, double z, BlockPos support) {
        return new HunterCentring.Offset(support.getX() + 0.5 - x, support.getZ() + 0.5 - z);
    }

    public static Node during(HunterCheckContext check, Node main) {
        return during(check.route(), () -> check.platform().cell(), main, check.platformWalk());
    }

    public static Node during(HunterRoute route, Supplier<BlockPos> support, Node main) {
        return during(route, support, main, new HunterPlatformWalk(() -> false));
    }

    private static Node during(HunterRoute route, Supplier<BlockPos> support, Node main, HunterPlatformWalk walk) {
        return new Parallel("hold-on-the-support-while", ParallelPolicy.MAIN, RestartPolicy.ONCE, main,
            new WithLease(Set.of(Resource.MOVEMENT), LeasePolicy.WAIT, new HunterHoldOnSupport(route, support, walk)));
    }

    static MovementIntent intent(double x, double z, BlockPos support, double yaw, boolean mayWalk) {
        if (support == null || !mayWalk) return sneak(false, false, false, false);
        MovementIntent walk = HunterCentring.toward(offset(x, z, support), yaw, false);
        return sneak(walk.forward(), walk.back(), walk.left(), walk.right());
    }

    private static MovementIntent sneak(boolean forward, boolean back, boolean left, boolean right) {
        return new MovementIntent(forward, back, left, right, false, true, false);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        lastState = "";
        setbackNoted = false;
        noteBlock("begin", ctx.sensors(), support.get());
    }

    @Override
    protected void onActionStop(TickContext ctx, ExitReason reason) { noteBlock("end", ctx.sensors(), support.get()); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        Sensors sensors = ctx.sensors();
        BlockPos cell = support.get();
        boolean mayWalk = walk.allowed(cell, sensors.setbacks());
        if (!mayWalk && !setbackNoted) {
            setbackNoted = true;
            noteBlock("setbacks", sensors, cell);
        }
        MovementIntent intent = intent(sensors.x(), sensors.z(), cell, sensors.yaw(), mayWalk);
        route.outputs().movement(ctx.owner(), intent);
        note(sensors, cell, intent);
        return new Running("holding the bot sneaking on the support");
    }

    private void noteBlock(String phase, Sensors sensors, BlockPos cell) {
        if (cell == null) return;
        var state = route.world().state(cell);
        route.runtime().log("PLATFORM_BLOCK phase=" + phase + " air=" + walk.airPlatform() + " block=" + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath()
            + " solid=" + state.isRedstoneConductor(route.world().client().level, cell) + " setbacks=" + walk.setbacksSince(sensors.setbacks())
            + " dx=" + String.format(java.util.Locale.ROOT, "%.2f", cell.getX() + 0.5 - sensors.x())
            + " dz=" + String.format(java.util.Locale.ROOT, "%.2f", cell.getZ() + 0.5 - sensors.z()));
    }

    private void note(Sensors sensors, BlockPos cell, MovementIntent intent) {
        BlockPos feet = route.world().feet();
        String state = "on=" + onSupport(feet, cell) + " walking=" + (intent.forward() || intent.back() || intent.left() || intent.right());
        if (state.equals(lastState)) return;
        lastState = state;
        route.runtime().log("PLATFORM_HOLD feet=" + feet.toShortString() + " support=" + (cell == null ? "none" : cell.toShortString()) + " sneak=true " + state
            + " dx=" + (cell == null ? "-" : String.format(java.util.Locale.ROOT, "%.2f", cell.getX() + 0.5 - sensors.x()))
            + " dz=" + (cell == null ? "-" : String.format(java.util.Locale.ROOT, "%.2f", cell.getZ() + 0.5 - sensors.z())));
    }
}
