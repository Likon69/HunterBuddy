package com.hunterbuddy.behavior.trees.navigation;

import baritone.api.pathing.goals.Goal;
import baritone.api.pathing.goals.GoalBlock;
import baritone.api.pathing.goals.GoalComposite;
import baritone.api.pathing.goals.GoalNear;
import baritone.api.pathing.goals.GoalXZ;
import baritone.api.pathing.goals.GoalYLevel;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.nodes.navigation.BaritoneGoTo;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.SetValue;
import com.hunterbuddy.behavior.nodes.lifecycle.TaskScope;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.List;
import java.util.Set;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.util.math.BlockPos;

public final class GroundTravel {
    private GroundTravel() {}
    public static Node build(BlockPos pos, int radius, BaritoneBridge bridge, Outputs outputs) {
        if (pos == null) return new Fail(FailureCode.UNREACHABLE, "site has no loaded dry access inside the zone");
        return goal(new Target(radius == 0 ? new GoalBlock(pos) : new GoalNear(pos, radius), pos, null), Edit.BREAK, bridge, outputs);
    }

    public static Node horizontal(BlockPos pos, BaritoneBridge bridge, Outputs outputs) {
        return goal(new Target(new GoalXZ(pos.getX(), pos.getZ()), pos, null), Edit.BREAK, bridge, outputs);
    }

    public static Node vertical(BlockPos pos, BaritoneBridge bridge, Outputs outputs) {
        return goal(new Target(new GoalYLevel(pos.getY()), pos, null), Edit.BREAK, bridge, outputs);
    }

    public static Node withoutBreaking(BlockPos pos, BaritoneBridge bridge, Outputs outputs) {
        return goal(new Target(new GoalBlock(pos), pos, null), Edit.NONE, bridge, outputs);
    }

    public static Node withoutBreaking(List<BlockPos> positions, BaritoneBridge bridge, Outputs outputs) {
        if (positions.isEmpty()) return new Fail(FailureCode.UNREACHABLE, "no loaded dry surface exit");
        Goal[] goals = positions.stream().map(GoalBlock::new).toArray(Goal[]::new);
        return goal(new Target(new GoalComposite(goals), positions.getFirst(), null), Edit.NONE, bridge, outputs);
    }

    public static Node breakingAndPlacing(BlockPos pos, List<Item> items, BaritoneBridge bridge, Outputs outputs) {
        return goal(new Target(new GoalBlock(pos), pos, List.copyOf(items)), Edit.BREAK_PLACE, bridge, outputs);
    }

    public static Node placingWithoutBreaking(BlockPos pos, List<Item> items, BaritoneBridge bridge, Outputs outputs) {
        return goal(new Target(new GoalBlock(pos), pos, List.copyOf(items)), Edit.PLACE, bridge, outputs);
    }

    private static Node goal(Target target, Edit edit, BaritoneBridge bridge, Outputs outputs) {
        Key<Goal> key = new Key<>("logistics-ground-goal", Goal.class, Scope.OWNER, false);
        return new TaskScope(new Timeout(2_400, new Sequence("ground-logistics", new SetValue<>(key, ctx -> target.goal()),
            new WithLease(Set.of(Resource.BARITONE, Resource.MINING), LeasePolicy.WAIT, new BaritoneGoTo(key, () -> {
                var rule = outputs.mining().breakRule();
                return edit.breaks && rule != null && rule.test(MinecraftClient.getInstance().player.getBlockPos()) && rule.test(target.destination());
            }, edit.places, bridge, outputs).placing(target.placementItems()).limit(2_400)))));
    }

    private record Target(Goal goal, BlockPos destination, List<Item> placementItems) {}

    private enum Edit {
        BREAK(true, false), NONE(false, false), PLACE(false, true), BREAK_PLACE(true, true);

        private final boolean breaks;
        private final boolean places;

        Edit(boolean breaks, boolean places) {
            this.breaks = breaks;
            this.places = places;
        }
    }
}
