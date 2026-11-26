package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.lifecycle.SetValue;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.world.BreakBlock;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.flight.TakeoffTree;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.util.math.BlockPos;

final class HunterAscentSteps {
    private static final Key<BlockPos> MINE_TARGET = new Key<>("rocket-ascent-mine-block", BlockPos.class, Scope.OWNER, false);
    private static final int OPEN_TICKS = 600;

    enum Standing { BELOW_TARGET, ANYWHERE }

    private HunterAscentSteps() {}

    static Node mine(HunterRoute route, HunterAscentRun run, Function<TickContext, BlockPos> target) { return mine(route, run, target, Standing.BELOW_TARGET); }

    static Node mine(HunterRoute route, HunterAscentRun run, Function<TickContext, BlockPos> target, Standing standing) {
        return new Sequence("mine-block-above", new SetValue<>(MINE_TARGET, target),
            new InventoryMilestone("note-mining-start", ctx -> ctx.bb().get(ctx.owner(), MINE_TARGET)
                .ifPresent(pos -> run.noteMiningStart(pos, route.outputs().nativeTick()))),
            new WithLease(Set.of(Resource.MINING), LeasePolicy.WAIT, new BreakBlock(MINE_TARGET, standing == Standing.BELOW_TARGET, BreakBlock.Look.SILENT, route.world(), route.outputs())),
            new InventoryMilestone("note-block-mined", ctx -> run.noteBlock(route.outputs().nativeTick())));
    }

    static Node mineAbove(HunterRoute route, HunterAscentRun run) {
        return new Selector("mine-above-or-fail", mine(route, run, ctx -> run.reading().solid()),
            new Sequence("note-mining-failed", new InventoryMilestone("mining-above-failed", ctx -> run.noteMiningFailed()),
                new Fail(FailureCode.NO_OPTION, "mining-above-failed")));
    }

    static Node thrust(HunterRoute route, HunterAscentRun run) {
        return new WithLease(Set.of(Resource.INTERACT), LeasePolicy.WAIT, new HunterRocketPulse(route, run));
    }

    static Node openOrNote(HunterRoute route) {
        return new Selector("open-or-note-the-reason",
            new RecordFailure(HunterRunState.failureKey(), open(route)),
            new Sequence("note-open-failure",
                new InventoryMilestone("log-open-failure", ctx -> route.runtime().log("ROCKET_ASCENT stage=open water=" + (ctx.sensors().inWater() || ctx.sensors().submerged())
                    + " result=" + route.runState().failure(ctx))),
                new Fail(FailureCode.NO_OPTION, "open-failed: see ROCKET_ASCENT stage=open")));
    }

    static Node open(HunterRoute route) {
        return new Timeout(OPEN_TICKS, new Sequence("open-elytra-in-the-shaft",
            new Condition("no-lava-takeoff", sensors -> !sensors.inLava()),
            TakeoffTree.build(route.world(), route.outputs(), HunterAscentLook.STRAIGHT_UP_DEGREES)));
    }

    static Node look(HunterRoute route) {
        return new WithLease(Set.of(Resource.LOOK), LeasePolicy.WAIT, HunterAscentLook.keepYaw(route.outputs(), HunterAscentLook.STRAIGHT_UP_DEGREES));
    }
}
