package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.nodes.Timeout;
import net.minecraft.util.math.BlockPos;

public final class HunterRetreatTree {
    private HunterRetreatTree() {}

    public static Node build(HunterRoute route) {
        BlockPos target = target(route);
        BlockPos feet = route.world.feet();
        double distance = Math.hypot(target.getX() - feet.getX(), target.getZ() - feet.getZ());
        int budget = (int) Math.min(Integer.MAX_VALUE, Math.max(1, Math.ceil(20 * (distance / route.settings.decimal("transit-min-speed")
            + route.settings.integer("transit-margin-seconds")))));
        return new Timeout(budget, HunterTravelTree.build(route, () -> target, false));
    }

    static BlockPos target(HunterRoute route) {
        BlockPos feet = route.world.feet();
        double dx = feet.getX() - route.found.x();
        double dz = feet.getZ() - route.found.z();
        double length = Math.hypot(dx, dz);
        if (length == 0) {
            dx = -Math.cos(route.heading);
            dz = -Math.sin(route.heading);
            length = 1;
        }
        double distance = route.settings.integer("found-retreat");
        int y = route.found.dimension() == HunterDimension.NETHER ? Math.min(feet.getY(), 120) : feet.getY();
        return new BlockPos((int) Math.round(route.found.x() + dx / length * distance), y,
            (int) Math.round(route.found.z() + dz / length * distance));
    }
}
