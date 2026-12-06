package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.progress.EvidenceKind;
import com.hunterbuddy.behavior.core.progress.ProgressEvidence;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.lifecycle.SetValue;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.world.BreakBlock;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.nodes.flow.Parallel;
import com.hunterbuddy.behavior.nodes.flow.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.recovery.RestartPolicy;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.util.math.BlockPos;

final class HunterAscentSteps {
    private static final Key<BlockPos> MINE_TARGET = new Key<>("rocket-ascent-mine-block", BlockPos.class, Scope.OWNER, false);
    private static final int OPEN_TICKS = 600;

    enum Standing { BELOW_TARGET, ANYWHERE }

    private HunterAscentSteps() {}

    static Node mine(HunterRoute route, HunterAscentRun run, Function<TickContext, BlockPos> target) {
        return mine(route, run, target, Standing.BELOW_TARGET, BreakBlock.Look.UP);
    }

    static Node mine(HunterRoute route, HunterAscentRun run, Function<TickContext, BlockPos> target, Standing standing) {
        return mine(route, run, target, standing, BreakBlock.Look.SILENT_EXCEPT_VANILLA);
    }

    private static Node mine(HunterRoute route, HunterAscentRun run, Function<TickContext, BlockPos> target, Standing standing, BreakBlock.Look look) {
        return new Sequence("mine-block-above", new SetValue<>(MINE_TARGET, target),
            new InventoryMilestone("note-mining-start", ctx -> ctx.bb().get(ctx.owner(), MINE_TARGET)
                .ifPresent(pos -> run.noteMiningStart(pos, route.outputs().nativeTick()))),
            new WithLease(Set.of(Resource.MINING), LeasePolicy.WAIT, new Parallel("mine-and-follow-the-lowest-block", ParallelPolicy.MAIN, RestartPolicy.ONCE,
                new BreakBlock(MINE_TARGET, standing == Standing.BELOW_TARGET, look, route.world(), route.outputs()), new HunterRetargetMine(MINE_TARGET, target))),
            new InventoryMilestone("note-block-mined", ctx -> {
                run.noteBlock(route.outputs().nativeTick());
                ctx.progress(new ProgressEvidence(EvidenceKind.MILESTONE, 1, "ascent-block-mined"));
            }));
    }

    static Node mineAbove(HunterRoute route, HunterAscentRun run) {
        return new Selector("mine-above-or-explain", new RecordFailure(HunterRunState.failureKey(), mine(route, run, ctx -> run.target())),
            new HunterNoteMiningRefusal(route, run));
    }

    static Node thrust(HunterRoute route, HunterAscentRun run) {
        return new WithLease(Set.of(Resource.INTERACT), LeasePolicy.WAIT, new HunterRocketPulse(route, run));
    }

    static Node movement(HunterRoute route) {
        Node openGlide = new Selector("open-or-go-on", new HunterReopenScope(route.crossingRun().ascentShaft(), new Timeout(OPEN_TICKS, new Sequence("open-elytra-in-the-shaft",
            new Condition("no-lava-takeoff", sensors -> !sensors.inLava()), new HunterOpenGlide(route.outputs(), route.runtime()::log)))), new Succeed());
        Node byMedium = new ReactiveSelector("movement-by-medium",
            new Guard(new Condition("in-the-water", sensors -> sensors.inWater() || sensors.submerged()), new HunterSwimUp(route.outputs())),
            new Guard(new Condition("glide-closed", sensors -> HunterAscentClimb.reopenDue(sensors.gliding(), sensors.inWater(), sensors.submerged())), openGlide)
                .stayWhile(new Condition("until-glide-open-or-in-the-water", sensors -> HunterAscentClimb.reopenDue(sensors.gliding(), sensors.inWater(), sensors.submerged()))),
            new Guard(new Condition("gliding", sensors -> true), new HunterIdle()));
        return new WithLease(Set.of(Resource.MOVEMENT), LeasePolicy.WAIT, new RepeatUntil("movement-for-the-whole-climb", () -> false, Integer.MAX_VALUE, byMedium));
    }

    static Node look(HunterRoute route) {
        return new WithLease(Set.of(Resource.LOOK), LeasePolicy.WAIT, HunterAscentLook.keepYaw(route.outputs(), HunterAscentLook.STRAIGHT_UP_DEGREES));
    }
}
