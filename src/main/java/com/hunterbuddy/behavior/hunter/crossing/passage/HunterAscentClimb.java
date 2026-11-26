package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.Parallel;
import com.hunterbuddy.behavior.nodes.flow.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.recovery.RestartPolicy;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.resource.Outputs;

final class HunterAscentClimb {
    private static final int LOOP_LIMIT = Integer.MAX_VALUE;

    private HunterAscentClimb() {}

    static Node build(HunterRoute route, HunterAscentRun run) {
        WorldReader world = route.world();
        Outputs outputs = route.outputs();
        Node loop = new ReactiveSelector("climb-step",
            new Guard(new Condition("hazard", sensors -> hazard(run, world, outputs, sensors)),
                new Deferred("fail-with-the-hazard", () -> new Fail(FailureCode.NO_OPTION, run.reason()))),
            new Guard(new Condition("solid-above", sensors -> calm(run, world, outputs, sensors) && run.solidAbove()),
                HunterAscentSteps.mineAbove(route, run)),
            new Guard(new Condition("no-hazard", sensors -> calm(run, world, outputs, sensors)), HunterAscentSteps.look(route)));
        Node until = new RepeatUntil("climb-until-handoff-height", () -> run.handedOff(world), LOOP_LIMIT, loop);
        Node climb = new Parallel("climb-mine-and-thrust", ParallelPolicy.MAIN, RestartPolicy.ONCE, until, HunterAscentSteps.thrust(route, run), new HunterAscentHeight(run, outputs, world));
        return new ReactiveSelector("reopen-once-or-climb",
            new Guard(new Condition("glide-closed-can-reopen", sensors -> !sensors.gliding() && sensors.onGround() && run.canReopen()), reopen(route, run, world, outputs))
                .stayWhile(new Condition("until-gliding", sensors -> !sensors.gliding())),
            new Guard(new Condition("always", sensors -> true), climb));
    }

    private static Node reopen(HunterRoute route, HunterAscentRun run, WorldReader world, Outputs outputs) {
        return new Sequence("reopen-once",
            new InventoryMilestone("note-reopen-start", ctx -> {
                run.noteReopenStart(outputs.nativeTick());
                run.note("open", world.feet().getY(), "reason=reopen");
            }),
            new Selector("open-or-go-on", HunterAscentSteps.open(route), new Succeed()),
            new InventoryMilestone("note-reopened", ctx -> run.noteReopening()));
    }

    private static boolean hazard(HunterAscentRun run, WorldReader world, Outputs outputs, Sensors sensors) {
        return run.hazard(world, outputs, sensors) != null;
    }

    private static boolean calm(HunterAscentRun run, WorldReader world, Outputs outputs, Sensors sensors) {
        return !hazard(run, world, outputs, sensors);
    }
}
