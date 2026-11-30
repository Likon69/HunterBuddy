package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import net.minecraft.util.math.BlockPos;

public final class HunterCrossingSiteRule {
    private HunterCrossingSiteRule() {}

    public static boolean nearTarget(HunterCheckContext check, double x, double z) {
        BlockPos target = check.aim().target();
        return target != null && Math.hypot(target.getX() + 0.5 - x, target.getZ() + 0.5 - z) <= bound(check) && withinOrder(check, x, z);
    }

    public enum CutRule {
        NEAR("near"), ORDER_96("order-96"), NONE("none");

        private final String label;

        CutRule(String label) { this.label = label; }

        public String label() { return label; }
    }

    public static CutRule flightRule(HunterCheckContext check, double x, double z) {
        return flightRule(nearTarget(check, x, z), check.airAttemptFailed(), ordered(check), withinOrder(check, x, z));
    }

    static CutRule flightRule(boolean near, boolean airAttemptFailed, boolean ordered, boolean withinOrder) {
        return near ? CutRule.NEAR : airAttemptFailed && ordered && withinOrder ? CutRule.ORDER_96 : CutRule.NONE;
    }

    public static boolean withinOrder(HunterCheckContext check, double x, double z) {
        return !ordered(check) || Math.hypot(check.journey().source().x() - x, check.journey().source().z() - z) <= HunterCrossingTargets.SHIFT_REACH_BLOCKS;
    }

    public static double bound(HunterCheckContext check) {
        return bound(ordered(check), check.route().settings().decimal("air-arrival-blocks"), check.route().settings().decimal("native-arrival-distance"));
    }

    static double bound(boolean ordered, double airArrival, double nativeArrival) { return ordered ? airArrival : nativeArrival; }

    static boolean beyond(boolean passed, double distance, double bound) { return passed && distance > bound; }

    private static boolean ordered(HunterCheckContext check) {
        HunterNode node = check.skipNode();
        return node != null && (node.user() || check.route().pilot().crossingOrdered(node));
    }

    public static boolean onTrail(HunterCheckContext check, int x, int z) {
        HunterGrid grid = check.route().runtime().regions().grid(check.originDimension());
        return check.inPlace() || check.route().navigation().trailChunks().era(grid, check.originDimension(), x >> 4, z >> 4).trail();
    }
}
