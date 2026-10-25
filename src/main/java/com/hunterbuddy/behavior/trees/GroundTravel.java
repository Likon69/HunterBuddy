package com.hunterbuddy.behavior.trees;

import baritone.api.pathing.goals.Goal;
import baritone.api.pathing.goals.GoalBlock;
import baritone.api.pathing.goals.GoalNear;
import baritone.api.pathing.goals.GoalXZ;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.mc.BaritoneBridge;
import com.hunterbuddy.behavior.nodes.BaritoneGoTo;
import com.hunterbuddy.behavior.nodes.Fail;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.SetValue;
import com.hunterbuddy.behavior.nodes.TaskScope;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

public final class GroundTravel {
    private GroundTravel() {}
    public static Node build(BlockPos pos, int radius, BaritoneBridge bridge, Outputs outputs) {
        if (pos == null) return new Fail(FailureCode.UNREACHABLE, "site has no loaded dry access inside the zone");
        return goal(new Target(radius == 0 ? new GoalBlock(pos) : new GoalNear(pos, radius), pos), Edit.BREAK, bridge, outputs);
    }

    public static Node horizontal(BlockPos pos, BaritoneBridge bridge, Outputs outputs) {
        return goal(new Target(new GoalXZ(pos.getX(), pos.getZ()), pos), Edit.BREAK, bridge, outputs);
    }

    public static Node withoutBreaking(BlockPos pos, BaritoneBridge bridge, Outputs outputs) {
        return goal(new Target(new GoalBlock(pos), pos), Edit.NONE, bridge, outputs);
    }

    public static Node placingWithoutBreaking(BlockPos pos, BaritoneBridge bridge, Outputs outputs) {
        return goal(new Target(new GoalBlock(pos), pos), Edit.PLACE, bridge, outputs);
    }

    private static Node goal(Target target, Edit edit, BaritoneBridge bridge, Outputs outputs) {
        Key<Goal> key = new Key<>("logistics-ground-goal", Goal.class, Scope.OWNER, false);
        return new TaskScope(new Timeout(2_400, new Sequence("ground-logistics", new SetValue<>(key, ctx -> target.goal()),
            new WithLease(Set.of(Resource.BARITONE, Resource.MINING), LeasePolicy.WAIT, new BaritoneGoTo(key, () -> {
                var rule = outputs.mining().breakRule();
                return edit.breaks && rule != null && rule.test(MinecraftClient.getInstance().player.getBlockPos()) && rule.test(target.destination());
            }, edit.places, bridge, outputs).limit(2_400)))));
    }

    private record Target(Goal goal, BlockPos destination) {}

    private enum Edit {
        BREAK(true, false), NONE(false, false), PLACE(false, true);

        private final boolean breaks;
        private final boolean places;

        Edit(boolean breaks, boolean places) {
            this.breaks = breaks;
            this.places = places;
        }
    }
}
