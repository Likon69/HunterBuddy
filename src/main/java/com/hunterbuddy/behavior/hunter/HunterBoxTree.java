package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.TargetPoint;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.mc.InventoryLayout;
import com.hunterbuddy.behavior.nodes.BreakBlock;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Delay;
import com.hunterbuddy.behavior.nodes.Fail;
import com.hunterbuddy.behavior.nodes.FlightScope;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.If;
import com.hunterbuddy.behavior.nodes.Parallel;
import com.hunterbuddy.behavior.nodes.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.PickupItem;
import com.hunterbuddy.behavior.nodes.PlaceBlock;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.RepeatUntil;
import com.hunterbuddy.behavior.nodes.RestartPolicy;
import com.hunterbuddy.behavior.nodes.Retry;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.SetValue;
import com.hunterbuddy.behavior.nodes.Succeed;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.WaitUntil;
import com.hunterbuddy.behavior.nodes.While;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.ContainerTree;
import com.hunterbuddy.behavior.trees.EquipmentTree;
import com.hunterbuddy.behavior.trees.FlightEquipmentTree;
import com.hunterbuddy.behavior.trees.FlightTakeoffTree;
import com.hunterbuddy.behavior.trees.GroundTravel;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.block.Blocks;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;

public final class HunterBoxTree {
    static final int PICKAXE_SLOT = 5;
    static final double RECENTER_WITHIN = 0.5;
    private static final int OBSIDIAN_SLOT = 6;
    private static final int CELL_ATTEMPTS = 10;
    private static final int CLEAR_ATTEMPTS = 3;
    private static final int CLEAR_TICKS = 100;
    private static final int ABOVE_CHEST_TICKS = 400;
    private static final int ROUNDS = 32;
    private static final int RECENTER_TICKS = 170;
    private static final int CENTER_WAIT_TICKS = 300;
    private static final int INITIAL_CENTER_TICKS = 300;
    private static final int STEP_ASIDE_TICKS = 80;
    private static final int STAND_WALK_TICKS = 40;
    private static final double STAND_DISTANCE = 0.3;
    private static final double WALL_REACH = 4.0;

    private HunterBoxTree() {}

    static Node platformInFlight(HunterRoute route) {
        return new Timeout(route.settings.integer("regear-seconds") * 20,
            new RepeatUntil("regear-air-anchor-ready", route.regear::boxKnown, HunterRegear.PLATFORM_ATTEMPTS,
                HunterRouteTree.fallback("PLATFORM_AIR", new Sequence("find-safe-air-anchor",
                    new Condition("platform-attempts-left", sensors -> route.regear.platformAttemptsLeft()),
                    new Selector("safe-drop-here-or-fly-on", new Condition("safe-trail-column", sensors -> route.regear.platformFailures == 0 && safeRegearDrop(route, sensors)),
                        flyToNextRegearCell(route)),
                    anchorInAir(route, route.regear.drop, sensors -> overTrail(route, sensors), sensors -> safeRegearDrop(route, sensors),
                        () -> false, new Succeed(), key -> new Sequence("record-regear-anchor",
                            new HunterNoteDropAnchor(route, key), new HunterAwaitDropSupport(key), new HunterNoteBoxBlock(route, key)))),
                    new Sequence("recover-before-regear-retry", recoverDrop(route), new HunterNotePlatformFailure(route),
                        new Condition("platform-attempts-left", sensors -> route.regear.platformAttemptsLeft())))));
    }

    static Node recoverDrop(HunterRoute route) {
        return HunterAirDropTree.recover(route, route.regear.drop,
            () -> route.regear.box.center != null ? route.regear.box.center : route.regear.drop.anchor, () -> null);
    }

    private static boolean overTrail(HunterRoute route, Sensors sensors) {
        BlockPos drop = HunterAwaitAnchor.dropCell(sensors);
        return new HunterTrailChunks().era(route.runtime.regions().grid(), route.dimension(), drop.getX() >> 4, drop.getZ() >> 4).trail();
    }

    private static boolean safeRegearDrop(HunterRoute route, Sensors sensors) {
        return sensors.gliding() && overTrail(route, sensors) && HunterAirDrop.safeToCut(route, sensors);
    }

    private static Node flyToNextRegearCell(HunterRoute route) {
        HunterWatchAirFlight flight = new HunterWatchAirFlight(route);
        HunterAirApproach approach = new HunterAirApproach(route, () -> route.regear.airTarget);
        return new Timeout(route.settings.integer("portal-stage-seconds") * 20, new Sequence("fly-further-on-trail-before-drop",
            new HunterChooseRegearAirTarget(route),
            new HunterAimAirApproach(approach),
            new ReactiveSelector("regear-safe-column-flight",
                new Guard(new Condition("safe-next-column", sensors -> safeRegearDrop(route, sensors)
                    && Math.hypot(sensors.x() - route.regear.airTarget.getX() - 0.5, sensors.z() - route.regear.airTarget.getZ() - 0.5) <= HunterAirCrossing.AIR_DISTANCE),
                    HunterRouteTree.fallback("SAFE_DROP", new Succeed(), new Fail(FailureCode.REFUSED, "safe drop column rejected"))),
                new Guard(new Condition("regear-target-without-cut", sensors -> !safeRegearDrop(route, sensors)
                    && HunterAirCrossing.missedCut(approach, sensors, flight)),
                    HunterRouteTree.fallback("SAFE_DROP_FLIGHT", new Fail(FailureCode.UNREACHABLE, "regear flight passed its target or stopped before cutting"),
                        new Fail(FailureCode.UNREACHABLE, "regear flight passed its target or stopped before cutting"))),
                new Guard(new Condition("fly-on-trail", sensors -> !HunterAirCrossing.missedCut(approach, sensors, flight)),
                    HunterRouteTree.fallback("SAFE_DROP_FLIGHT", new Parallel("fly-and-watch-safe-drop", ParallelPolicy.ALL, RestartPolicy.ONCE,
                        HunterTravelTree.airborne(route, approach), flight),
                        new Fail(FailureCode.UNREACHABLE, "no safe air drop on the next trail cell"))))));
    }

    static Node anchorInAir(HunterRoute route, HunterDropFlight drop, Predicate<Sensors> overTrail, Predicate<Sensors> ready,
                            BooleanSupplier groundStand, Node existingStand, Function<Key<BlockPos>, Node> note) {
        Key<BlockPos> anchor = new Key<>("hunter-box-anchor", BlockPos.class, Scope.OWNER, false);
        Node place = new Sequence("air-anchor-at-drift-threshold",
            new Timeout(600, new WithLease(Set.of(Resource.MOVEMENT), LeasePolicy.WAIT, new HunterAwaitAnchor(route))),
            obsidianReady(route),
            new Retry(3, 0, new Sequence("place-anchor", new SetValue<>(anchor, ctx -> HunterAwaitAnchor.dropCell(ctx.sensors())),
                new Condition("anchor-over-trail", overTrail),
                new Condition("no-lava-near-anchor", sensors -> !HunterRegearBox.lavaNear(route.world, route.world.feet(), -4, -1)),
                new Timeout(100, new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT,
                    PlaceBlock.boxAgainstAir(anchor, stack -> stack.isOf(Items.OBSIDIAN), route.world, route.outputs))), note.apply(anchor))));
        return new Timeout(1200, new Sequence("platform-in-air",
            new Condition("over-trail", overTrail),
            new Condition("no-lava-near-drop", sensors -> !HunterRegearBox.lavaNear(route.world, route.world.feet(), -4, -1)),
            HunterAirDropTree.exchange(route, drop, false, ready),
            new While(new Condition("no-lava-during-drop", sensors -> HunterAirDrop.safeDuringFall(route, sensors)),
                new Selector("existing-support-or-air-anchor",
                    new If(new Condition("existing-portal-support", sensors -> groundStand.getAsBoolean()),
                        new Timeout(600, new WithLease(Set.of(Resource.MOVEMENT), LeasePolicy.WAIT, existingStand))),
                    new If(new Condition("new-air-anchor", sensors -> !groundStand.getAsBoolean()), place)).propagateFailures())));
    }

    static Node onGround(HunterRoute route) {
        return new Selector("box-site-or-takeoff", new HunterChooseBox(route), gatedTakeoff(route));
    }

    static Node gatedTakeoff(HunterRoute route) {
        return new Selector("takeoff-while-platform-attempts-left",
            new Sequence("takeoff-for-platform", new Condition("platform-attempts-left", sensors -> route.regear.platformAttemptsLeft()), takeoff(route)),
            new Fail(FailureCode.UNREACHABLE, "no 2x2 box placement holds here and the platform in the air failed"));
    }

    static Node center(HunterRoute route) {
        return new Timeout(CENTER_WAIT_TICKS + INITIAL_CENTER_TICKS + 100, new Sequence("center-box",
            new WaitUntil(new Condition("on-box-floor", route.regear.box::onFloor), CENTER_WAIT_TICKS),
            new Timeout(INITIAL_CENTER_TICKS, new WithLease(Set.of(Resource.BARITONE, Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT, HunterCenterOnBox.initial(route)))));
    }

    static Node recenter(HunterRoute route, double within) {
        return new Timeout(RECENTER_TICKS, new WithLease(Set.of(Resource.BARITONE, Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT, HunterCenterOnBox.recenter(route, within)));
    }

    static Node build(HunterRoute route) {
        return new Deferred("build-box", () -> {
            HunterRegearBox box = route.regear.box;
            Key<BlockPos> key = new Key<>("hunter-box-block", BlockPos.class, Scope.OWNER, false);
            return new Timeout(route.settings.integer("regear-seconds") * 20, new Sequence("build-box",
                new RepeatUntil("box-closed", () -> box.missing(route.world) == 0, ROUNDS, new Sequence("box-round",
                    cells(route, "floor", box.floor(), key),
                    new Sequence("walls-from-the-center", recenter(route, RECENTER_WITHIN), cells(route, "walls", box.walls(), key)),
                    cells(route, "roof", box.roof(), key),
                    new HunterNoteBoxRound(route))),
                new HunterFinishBox(route)));
        });
    }

    static Node clearInterior(HunterRoute route) {
        Key<BlockPos> key = new Key<>("hunter-box-clear", BlockPos.class, Scope.OWNER, false);
        return new Sequence("clear-box-interior", route.regear.box.interior().stream()
            .map(pos -> new Selector("leave-" + pos.toShortString(), clearCell(route, pos, key), new Succeed())).toArray(Node[]::new));
    }

    static Node breakAbove(HunterRoute route, BlockPos above) {
        Key<BlockPos> key = new Key<>("hunter-box-above-chest", BlockPos.class, Scope.OWNER, false);
        return new Selector("clear-above-service-chest", new Condition("nothing-above-the-chest", sensors -> !HunterRegearBox.obstruction(route.world, above)),
            new Sequence("break-above-the-chest", new SetValue<>(key, ctx -> above),
                new Timeout(ABOVE_CHEST_TICKS, new WithLease(Set.of(Resource.MINING, Resource.SLOT, Resource.LOOK), LeasePolicy.WAIT, mineCell(route, above, key))))).propagateFailures();
    }

    static Node walkTo(HunterRoute route, BlockPos stand) {
        return new Selector("walk-to-" + stand.toShortString(),
            new Condition("already-at-the-stand", sensors -> Math.hypot(sensors.x() - (stand.getX() + 0.5), sensors.z() - (stand.getZ() + 0.5)) <= STAND_DISTANCE
                && sensors.feetY() == stand.getY()),
            new Selector("walk-or-continue", new Timeout(STAND_WALK_TICKS, GroundTravel.withoutBreaking(stand, route.baritone, route.outputs)), new Succeed()));
    }

    static Node exit(HunterRoute route) {
        return new Deferred("exit-box", () -> {
            HunterRegearBox box = route.regear.box;
            int ticks = route.settings.integer("regear-seconds") * 20;
            if (!box.known()) return new Timeout(ticks, new HunterEndBox(route));
            Key<BlockPos> key = new Key<>("hunter-box-break", BlockPos.class, Scope.OWNER, false);
            List<Node> breaks = new ArrayList<>();
            breaks.add(EquipmentTree.prepareHeld(new InventoryLayout(route.world), HunterRegear::obsidianPickaxe, PICKAXE_SLOT, route.outputs, route.journal));
            for (BlockPos pos : box.exitOrder()) breaks.add(breakCell(route, pos, key));
            return new Timeout(ticks, new Sequence("exit-box",
                bestEffort("break-above-floor", new While(new Condition("on-box-floor", box::onFloor),
                    new Sequence("break-above-floor", breaks.toArray(Node[]::new)))),
                bestEffort("collect-box-obsidian", new Sequence("collect-box-obsidian", new Condition("on-box-floor", box::onFloor),
                    new RepeatUntil("box-obsidian-collected", () -> !box.dropsNear(route.world), 24, new Sequence("pick-up-box-obsidian",
                        new HunterBoxPickupBaseline(route),
                        new Timeout(500, new PickupItem(box.center, stack -> stack.isOf(Items.OBSIDIAN), () -> box.baseline, "box-obsidian",
                            route.world, route.baritone, route.outputs, route.journal, box::ownDrop)))))),
                new HunterEndBox(route)));
        });
    }

    static Node forget(HunterRoute route) {
        return new Deferred("dismantle-missed-box-before-forgetting", () -> {
            HunterRegearBox box = route.regear.box;
            BlockPos origin = route.world.feet().toImmutable();
            Key<BlockPos> key = new Key<>("hunter-missed-box-break", BlockPos.class, Scope.OWNER, false);
            List<Node> cleanup = new ArrayList<>();
            cleanup.add(bestEffort("close-before-box-cleanup", ContainerTree.close(route.outputs)));
            if (box.placed.stream().anyMatch(pos -> !HunterMiningRule.supportsPlayer(route.world, pos))) {
                cleanup.add(bestEffort("prepare-box-cleanup-pickaxe", EquipmentTree.prepareHeld(new InventoryLayout(route.world),
                    HunterRegear::obsidianPickaxe, PICKAXE_SLOT, route.outputs, route.journal)));
            }
            for (BlockPos pos : List.copyOf(box.placed)) cleanup.add(breakPlacedCell(route, pos, key));
            cleanup.add(new Delay(5));
            cleanup.add(bestEffort("collect-missed-box-obsidian", new RepeatUntil("nearby-box-obsidian-collected",
                () -> !HunterRegearBox.dropsNear(route.world, origin), Math.max(24, box.placed.size()),
                new Sequence("pick-up-missed-box-obsidian", new HunterBoxPickupBaseline(route),
                    new Timeout(500, new PickupItem(origin, stack -> stack.isOf(Items.OBSIDIAN), () -> box.baseline,
                        "missed-box-obsidian", route.world, route.baritone, route.outputs, route.journal,
                        pos -> pos.getSquaredDistance(origin) <= 64))))));
            cleanup.add(new HunterForgetMissedBox(route));
            return new Timeout(Integer.MAX_VALUE, new Sequence("dismantle-and-forget-box", cleanup.toArray(Node[]::new)));
        });
    }

    private static Node takeoff(HunterRoute route) {
        return new Deferred("takeoff-for-platform", () -> {
            FlightPlan plan = new FlightPlan(route.world::feet, route.world::feet, false, route.world, route.baritone, route.outputs);
            plan.equipmentJournal = route.journal;
            return FlightScope.unmeasured(plan, new Timeout(1800, new Sequence("wear-arm-and-take-off",
                FlightEquipmentTree.wear(plan, true), FlightEquipmentTree.rockets(plan), FlightTakeoffTree.build(plan))));
        });
    }

    private static Node cells(HunterRoute route, String name, List<BlockPos> positions, Key<BlockPos> key) {
        return new Sequence("place-" + name, positions.stream().map(pos -> cell(route, pos, key)).toArray(Node[]::new));
    }

    private static Node cell(HunterRoute route, BlockPos pos, Key<BlockPos> key) {
        int delay = route.settings.integer("regear-place-delay");
        boolean floor = route.regear.box.floor().contains(pos);
        return new Selector("box-cell-" + pos.toShortString(), new Condition("cell-closed", sensors -> floor
            ? HunterRegearBox.floorFilled(route.world, pos) : HunterRegearBox.closed(route.world, pos)),
            new Sequence("place-box-cell", obsidianReady(route),
                new Selector("cell-within-reach", new Condition("cell-near-the-eyes", sensors -> eyeDistance(route, pos) <= WALL_REACH),
                    recenter(route, HunterCenterOnBox.DONE_DISTANCE)),
                floor ? new Condition("floor-needs-obsidian", sensors -> !HunterRegearBox.floorFilled(route.world, pos)) : clearWall(route, pos, key),
                new SetValue<>(key, ctx -> pos),
                new Retry(CELL_ATTEMPTS, 0, new Sequence("step-aside-delay-and-place", stepAside(route, pos), new Delay(delay),
                    new Timeout(100, new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT,
                        PlaceBlock.box(key, stack -> stack.isOf(Items.OBSIDIAN), false, route.world, route.outputs))),
                    new HunterNoteBoxBlock(route, key)))),
            new Succeed());
    }

    private static Node clearCell(HunterRoute route, BlockPos pos, Key<BlockPos> key) {
        return new Selector("clear-" + pos.toShortString(), new Condition("nothing-in-the-way", sensors -> !HunterRegearBox.obstruction(route.world, pos)),
            clearObstruction(route, pos, key)).propagateFailures();
    }

    private static Node clearWall(HunterRoute route, BlockPos pos, Key<BlockPos> key) {
        return new Selector("clear-wall-" + pos.toShortString(),
            new Condition("wall-replaceable", sensors -> !HunterRegearBox.floorFilled(route.world, pos)),
            clearObstruction(route, pos, key)).propagateFailures();
    }

    private static Node clearObstruction(HunterRoute route, BlockPos pos, Key<BlockPos> key) {
        return new Sequence("break-in-the-way", new SetValue<>(key, ctx -> pos),
            new Retry(CLEAR_ATTEMPTS, 0, new Timeout(CLEAR_TICKS, new WithLease(Set.of(Resource.MINING, Resource.SLOT, Resource.LOOK), LeasePolicy.WAIT,
                mineCell(route, pos, key)))));
    }

    private static Node mineCell(HunterRoute route, BlockPos pos, Key<BlockPos> key) {
        return new While(new Condition("not-player-support", sensors -> !HunterMiningRule.supportsPlayer(route.world, pos)),
            new BreakBlock(key, false, route.world, route.outputs));
    }

    private static Node stepAside(HunterRoute route, BlockPos pos) {
        return new Selector("step-aside-if-in-the-way", new Condition("player-clear-of-cell", sensors -> !HunterRegearBox.occupies(route.world, pos)),
            new Timeout(STEP_ASIDE_TICKS, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT, new HunterStepAside(route, pos))));
    }

    private static double eyeDistance(HunterRoute route, BlockPos pos) {
        TargetPoint eyes = route.world.eyes();
        double dx = pos.getX() + 0.5 - eyes.x();
        double dy = pos.getY() + 0.5 - eyes.y();
        double dz = pos.getZ() + 0.5 - eyes.z();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static Node breakCell(HunterRoute route, BlockPos pos, Key<BlockPos> key) {
        return new Selector("break-box-cell-" + pos.toShortString(),
            new Condition("nothing-to-break", sensors -> !HunterRegearBox.breakable(route.world, pos)),
            new Sequence("break-box-block", new SetValue<>(key, ctx -> pos),
                new Retry(3, 0, new Timeout(400, new WithLease(Set.of(Resource.MINING, Resource.SLOT, Resource.LOOK), LeasePolicy.WAIT,
                    new Sequence("mine-box-cell", new HunterHoldBoxTool(route, pos), mineCell(route, pos, key),
                        new HunterReleaseBoxTool(route, pos)))))),
            new Succeed());
    }

    private static Node breakPlacedCell(HunterRoute route, BlockPos pos, Key<BlockPos> key) {
        return new Sequence("release-missed-box-cell-" + pos.toShortString(),
            bestEffort("break-owned-box-obsidian", new Sequence("break-owned-box-cell", new SetValue<>(key, ctx -> pos),
                new Retry(3, 0, new Timeout(400, new WithLease(Set.of(Resource.MINING, Resource.SLOT, Resource.LOOK), LeasePolicy.WAIT,
                    new While(new Condition("own-obsidian-without-player-support", sensors -> route.regear.box.placed.contains(pos)
                        && route.world.inBounds(pos) && route.world.loaded(pos)
                        && (route.world.state(pos).isOf(Blocks.OBSIDIAN) || route.world.cleared(pos))
                        && !HunterMiningRule.supportsPlayer(route.world, pos)),
                        new Sequence("mine-owned-box-cell", new HunterHoldBoxTool(route, pos), mineCell(route, pos, key)))))))),
            new WithLease(Set.of(Resource.MINING), LeasePolicy.WAIT, new HunterReleaseBoxTool(route, pos)));
    }

    static Node obsidianReady(HunterRoute route) {
        return new Selector("obsidian-in-hotbar", new Condition("obsidian-held", sensors -> route.world.findSlot(stack -> stack.isOf(Items.OBSIDIAN)) >= 0),
            EquipmentTree.prepareHeld(new InventoryLayout(route.world), stack -> stack.isOf(Items.OBSIDIAN), OBSIDIAN_SLOT, route.outputs, route.journal))
            .propagateFailures();
    }

    private static Node bestEffort(String name, Node child) {
        return new Selector("best-effort(" + name + ")", child, new Succeed());
    }
}
