package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.timing.WaitUntil;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.util.math.BlockPos;

public final class HunterSurfaceExit {
    private static final int RADIUS = 16;
    private static final int STEP = 4;

    private HunterSurfaceExit() {}

    public static Node build(HunterRoute route) {
        Node exit = new Sequence("reach-overworld-surface",
            new WaitUntil(new Condition("arrival-surface-columns-loaded", sensors -> columnsLoaded(route)),
                HunterTreeKit.ticks(route.settings().integer("acquire-seconds"))),
            new Selector("already-outside-or-walk-to-surface",
                new Condition("already-at-surface", sensors -> atSurface(route)),
                new Sequence("walk-to-surface-without-breaking",
                    new Deferred("walk-to-loaded-surface", () -> GroundTravel.withoutBreaking(surfaceGoals(route), route.baritone(), route.outputs())),
                    new Condition("surface-reached", sensors -> atSurface(route))),
                HunterTreeKit.fallback("SURFACE_DIG", digToSurface(route), noteFailure(route))),
            new InventoryMilestone("surface-exit-complete", ctx -> route.crossingRun().noteSurfaceExitPending(false)));
        return HunterTreeKit.guard("overworld-surface-exit-pending", () -> route.crossingRun().surfaceExitPending(),
            HunterTreeKit.fallback("SURFACE_EXIT", new Timeout(Integer.MAX_VALUE, exit), noteFailure(route)));
    }

    private static Node digToSurface(HunterRoute route) {
        return new Sequence("dig-to-surface",
            new Deferred("dig-to-nearest-loaded-surface", () -> {
                BlockPos here = route.world().feet();
                BlockPos target = surfaceGoals(route).stream().min(Comparator.comparingDouble(here::getSquaredDistance)).orElse(null);
                return target == null
                    ? GroundTravel.vertical(here.withY(Math.min(route.world().topY() - 2, Math.max(here.getY() + 1, route.world().terrainTopY(here)))),
                        route.baritone(), route.outputs())
                    : GroundTravel.build(target, 0, route.baritone(), route.outputs());
            }),
            new Condition("surface-reached", sensors -> atSurface(route)));
    }

    private static Node noteFailure(HunterRoute route) {
        return new InventoryMilestone("note-surface-exit-failure", ctx -> {
            route.crossingRun().noteSurfaceExitPending(false);
            route.runtime().log("SURFACE_EXIT_FAILED reason=" + route.runState().failure(ctx));
        });
    }

    private static boolean atSurface(HunterRoute route) {
        BlockPos feet = route.world().feet();
        return route.world().loaded(feet) && feet.getY() >= route.world().terrainTopY(feet);
    }

    private static List<BlockPos> surfaceGoals(HunterRoute route) {
        BlockPos here = route.world().feet();
        List<BlockPos> goals = new ArrayList<>();
        for (int dx = -RADIUS; dx <= RADIUS; dx += STEP) {
            for (int dz = -RADIUS; dz <= RADIUS; dz += STEP) {
                BlockPos point = route.world().surface(here.getX() + dx, here.getZ() + dz);
                if (point != null) goals.add(point);
            }
        }
        return goals;
    }

    private static boolean columnsLoaded(HunterRoute route) {
        if (!route.world().available()) return false;
        BlockPos here = route.world().feet();
        for (int dx = -RADIUS; dx <= RADIUS; dx += STEP) {
            for (int dz = -RADIUS; dz <= RADIUS; dz += STEP) {
                if (!route.world().loaded(here.add(dx, 0, dz))) return false;
            }
        }
        return true;
    }
}
