package com.hunterbuddy.behavior.trees.flight;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.nodes.lifecycle.Budget;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.lifecycle.ResetBudget;
import com.hunterbuddy.behavior.nodes.inventory.SelectSlot;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.SetValue;
import com.hunterbuddy.behavior.nodes.flight.TakeoffElytra;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.timing.WaitUntil;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.util.Rockets;
import java.util.Set;

public final class TakeoffTree {
    private static final Key<Integer> ROCKET = new Key<>("takeoff-rocket-slot", Integer.class, Scope.OWNER, false);
    private TakeoffTree() { }

    public static Node build(WorldReader world, Outputs outputs) {
        return build(world, outputs, new TakeoffElytra(ROCKET, world, outputs));
    }

    public static Node build(WorldReader world, Outputs outputs, float pitch) {
        return build(world, outputs, new TakeoffElytra(ROCKET, null, TakeoffElytra.Pitch.fixed(pitch), world, outputs));
    }

    public static Node build(WorldReader world, Outputs outputs, Key<Float> yaw, Node launchCondition) {
        return build(world, outputs, new Decorator("launch-direction-attempt",
            new Sequence("choose-direction-and-takeoff", launchCondition, new TakeoffElytra(ROCKET, yaw, world, outputs))) {
            @Override
            protected NodeResult onTick(TickContext ctx) { return child().execute(ctx); }

            @Override
            protected void onStop(TickContext ctx, ExitReason reason) { ctx.bb().remove(ctx.owner(), yaw); }
        });
    }

    private static Node build(WorldReader world, Outputs outputs, Node takeoff) {
        return new Sequence("takeoff-with-failure-budget", new Budget("takeoff", 2,
            new Timeout(600, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK, Resource.ROCKETS), LeasePolicy.WAIT,
            new Sequence("takeoff", new WaitUntil(new Condition("elytra equipped", sensors -> world.elytraEquipped()), 100),
                new SetValue<>(ROCKET, ctx -> world.findSlot(Rockets::isPlain)),
                new SelectSlot(Rockets::isPlain, true, world, outputs), takeoff,
                new Condition("gliding", sensors -> sensors.gliding()))))).keyedBy(ctx -> world.feet().toString()),
            new ResetBudget("takeoff"));
    }
}
