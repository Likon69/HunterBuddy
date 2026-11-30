package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;
import net.minecraft.util.math.BlockPos;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;

final class HunterRocketAscent {
    private static final int HEADROOM_TICKS = HunterAscentCheck.BREAK_LIMIT_TICKS * HunterAscentCheck.HEADROOM_CELLS;
    private static final int LEVEL_OFF_TICKS = 5;
    private static final double HEADING_TO_YAW_DEGREES = -90;

    private HunterRocketAscent() {}

    static Node of(HunterRoute route) {
        HunterAscentRun run = new HunterAscentRun(route.runtime()::log, () -> route.settings().integer("ascent-handoff-height"));
        WorldReader world = route.world();
        var shaft = route.crossingRun().ascentShaft();
        Node resumed = new Sequence("rocket-ascent-resume-in-the-air", new Condition("resumable-in-the-air", sensors -> HunterAscentResume.resumable(route, sensors, run)), headroom(route, run),
            new InventoryMilestone("note-climb-resume", ctx -> {
                run.startClimb(ctx.sensors().y(), route.outputs().nativeTick());
                run.note("resume", world.feet().getY(), "gliding=" + ctx.sensors().gliding() + " vy=" + String.format(java.util.Locale.ROOT, "%.2f", ctx.sensors().velocityY()));
            }),
            new HunterClimbScope(shaft, world::feet, true, HunterAscentClimb.build(route, run)),
            new InventoryMilestone("note-handoff", ctx -> run.noteHandoff(world)),
            levelOff(route));
        Node started = new Sequence("rocket-ascent-steps", HunterSkipCrossingTree.equipSpareElytra(route), stepOut(route, run),
            new HunterAscentCheckStep(route, run), headroom(route, run),
            new InventoryMilestone("note-climb-start", ctx -> {
                run.startClimb(ctx.sensors().y(), route.outputs().nativeTick());
                run.note("climb", world.feet().getY(), "falling=" + run.falling());
            }),
            new HunterClimbScope(shaft, world::feet, false, HunterAscentClimb.build(route, run)),
            new InventoryMilestone("note-handoff", ctx -> run.noteHandoff(world)),
            levelOff(route));
        Node ascent = new Selector("rocket-ascent-resume-or-start", resumed, started);
        return new Selector("rocket-ascent-or-abort", new RecordFailure(HunterRunState.failureKey(), ascent),
            new HunterAscentAbort(route, run));
    }

    private static Node stepOut(HunterRoute route, HunterAscentRun run) {
        WorldReader world = route.world();
        return new Selector("step-out-of-the-frame-or-go-on",
            new Condition("nothing-protected-above", sensors -> HunterAscentColumn.protectedAbove(world, route.outputs()) == null),
            new Sequence("walk-out-of-the-frame",
                new Condition("a-free-neighbour-column-exists", sensors -> HunterAscentColumn.stepOutCell(world, route.outputs()) != null),
                new InventoryMilestone("note-ascent-shaft", ctx -> route.crossingRun().ascentShaft().note(world.feet())),
                HunterStepOut.walk("walk-to-the-free-column", new HunterStepOut.Travel(world, route.outputs(), route.baritone(), route.runtime()::log),
                    (from, to) -> "ROCKET_ASCENT stage=step-out dug=0 from=" + from.toShortString() + " to=" + to.toShortString() + " medium=" + HunterAscentColumn.medium(world, to))),
            new Sequence("dig-out-of-the-frame",
                new Condition("a-neighbour-column-can-be-dug", sensors -> HunterAscentColumn.digOutCell(world, route.outputs()) != null),
                new Deferred("dig-then-walk-to-the-column", () -> digColumn(route, run, world.feet(), HunterAscentColumn.digOutCell(world, route.outputs())))),
            new Deferred("no-neighbour-column-can-be-dug", () -> {
                route.runtime().log("ROCKET_ASCENT stage=step-out dug=0 from=" + world.feet().toShortString() + " to=none reason=no-neighbour-column-can-be-dug");
                return new Fail(FailureCode.NO_OPTION, "no-neighbour-column-can-be-dug");
            }));
    }

    static Node digColumn(HunterRoute route, HunterAscentRun run, BlockPos from, BlockPos to) {
        int[] dug = {0};
        route.crossingRun().ascentShaft().note(from);
        return new Sequence("dig-the-neighbour-column", digIfSolid(route, run, to, dug), digIfSolid(route, run, to.up(), dug),
            new InventoryMilestone("note-step-out-dug", ctx -> route.runtime().log("ROCKET_ASCENT stage=step-out dug=" + dug[0]
                + " from=" + from.toShortString() + " to=" + to.toShortString())),
            new Deferred("walk-into-the-dug-column", () -> GroundTravel.withoutBreaking(to, route.baritone(), route.outputs())));
    }

    private static Node digIfSolid(HunterRoute route, HunterAscentRun run, BlockPos pos, int[] dug) {
        return new Selector("dig-if-solid",
            new Condition("already-open", sensors -> route.world().state(pos).isAir()),
            new Sequence("dig-and-count", new Timeout(HunterAscentCheck.BREAK_LIMIT_TICKS, HunterAscentSteps.mine(route, run, ctx -> pos, HunterAscentSteps.Standing.ANYWHERE)),
            new InventoryMilestone("count-dug", ctx -> dug[0]++)));
    }

    private static Node headroom(HunterRoute route, HunterAscentRun run) {
        WorldReader world = route.world();
        return new Timeout(HEADROOM_TICKS, new RepeatUntil("clear-headroom", () -> HunterAscentColumn.headroomBlock(world, HunterAscentCheck.HEADROOM_CELLS) == null,
            HunterAscentCheck.HEADROOM_CELLS, HunterAscentSteps.mine(route, run, ctx -> HunterAscentColumn.headroomBlock(world, HunterAscentCheck.HEADROOM_CELLS))));
    }

    private static Node levelOff(HunterRoute route) {
        return new WithLease(Set.of(Resource.LOOK), LeasePolicy.WAIT, HunterAscentLook.facing(route.outputs(), 0f,
            () -> Math.toDegrees(route.branch().acquisitionHeading()) + HEADING_TO_YAW_DEGREES, LEVEL_OFF_TICKS));
    }
}
