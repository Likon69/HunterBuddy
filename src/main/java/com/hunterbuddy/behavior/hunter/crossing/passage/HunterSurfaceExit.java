package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterTraceResult;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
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
            new RepeatUntil("until-out-of-the-ground", () -> atSurface(route) || !underground(route), Integer.MAX_VALUE, new Selector("already-outside-or-rocket-or-walk-to-surface",
                new Condition("already-at-surface", sensors -> atSurface(route)),
                new Sequence("rocket-ascent-to-surface", HunterRocketAscent.of(route),
                    new Condition("surface-reached", sensors -> atSurface(route)), done(route, "rocket")),
                new Sequence("walk-to-surface-without-breaking",
                    new HunterTraceResult("SURFACE_WALK", () -> "goals=" + surfaceGoals(route).size(),
                        new Deferred("walk-to-loaded-surface", () -> GroundTravel.withoutBreaking(surfaceGoals(route), route.baritone(), route.outputs())), route.runtime()::log),
                    new Condition("surface-reached", sensors -> atSurface(route)), done(route, "walk")),
                new Sequence("dig-to-surface-only-in-the-open", new Condition("not-underground", sensors -> !underground(route)),
                    HunterTreeKit.fallback("SURFACE_DIG", new Sequence("dig-then-note", digToSurface(route), done(route, "dig")), noteFailure(route))),
                retryUnderground(route))),
            new InventoryMilestone("surface-exit-complete", ctx -> route.crossingRun().noteSurfaceExitPending(false)));
        return HunterTreeKit.guard("overworld-surface-exit-pending", route.session().withoutArea(route.crossingRun()::surfaceExitPending),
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

    private static Node done(HunterRoute route, String stage) {
        return new InventoryMilestone("note-surface-exit-" + stage, ctx -> route.runtime().log("SURFACE_EXIT stage=" + stage + " result=done"));
    }

    private static Node retryUnderground(HunterRoute route) {
        return new Sequence("stay-put-and-retry-underground", new Condition("underground", sensors -> underground(route)), new HunterNoteSurfaceStop(route),
            new Selector("wait-one-second", new WaitUntil(new Condition("never", sensors -> false), HunterTreeKit.ticks(1)), new Succeed()));
    }

    private static boolean underground(HunterRoute route) { return HunterAscentColumn.solidAbove(route.world(), route.outputs()); }

    private static Node noteFailure(HunterRoute route) {
        return new Selector("close-the-exit-only-in-the-open",
            new Sequence("note-failure-in-the-open", new Condition("not-underground", sensors -> !underground(route)),
                new InventoryMilestone("note-surface-exit-failure", ctx -> {
                    route.crossingRun().noteSurfaceExitPending(false);
                    route.runtime().log("SURFACE_EXIT_FAILED reason=" + route.runState().failure(ctx));
                })),
            new HunterNoteSurfaceStop(route));
    }

    public enum Target { ORDER, BRANCHES, NONE }

    public static Target chosen(boolean look, boolean ordered, boolean stay, Target requested) {
        return look ? Target.NONE : ordered || stay ? Target.ORDER : requested;
    }

    public static boolean runs(boolean underground, Target target) { return underground && target != Target.NONE; }

    public static void beginOrderedLine(HunterRoute route) {
        route.lineRun().beginLine();
        decide(route, Target.ORDER, "oldChunks=n/a path=order");
    }

    public static void decide(HunterRoute route, Target target, String detail) {
        if (route.session().dimension() != HunterDimension.OVERWORLD) return;
        boolean underground = HunterAscentColumn.solidAbove(route.world(), route.outputs());
        boolean run = runs(underground, target);
        route.runtime().log("SURFACE_EXIT_DECISION underground=" + underground + " target=" + target.name().toLowerCase(java.util.Locale.ROOT) + " run=" + run + " " + detail);
        if (run) route.crossingRun().noteSurfaceExitPending(true);
    }

    private static boolean atSurface(HunterRoute route) {
        BlockPos feet = route.world().feet();
        return route.world().loaded(feet) && HunterAscentColumn.outOfTheGround(route.world());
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
