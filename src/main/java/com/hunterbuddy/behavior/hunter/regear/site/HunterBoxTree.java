package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TargetPoint;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterTravelTree;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterHoldBoxTool;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterReleaseBoxTool;
import com.hunterbuddy.behavior.hunter.regear.recovery.HunterForgetMissedBox;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.nodes.world.BreakBlock;
import com.hunterbuddy.behavior.hunter.route.relocation.HunterUserOrder;
import com.hunterbuddy.behavior.hunter.route.relocation.HunterRelocationTree;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.timing.Delay;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.flight.FlightScope;
import com.hunterbuddy.behavior.nodes.world.PickupItem;
import com.hunterbuddy.behavior.nodes.world.PlaceBlock;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.recovery.Retry;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.SetValue;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.timing.WaitUntil;
import com.hunterbuddy.behavior.nodes.flow.While;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.inventory.ContainerTree;
import com.hunterbuddy.behavior.trees.inventory.EquipmentTree;
import com.hunterbuddy.behavior.trees.flight.FlightEquipmentTree;
import com.hunterbuddy.behavior.trees.flight.FlightTakeoffTree;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.block.Blocks;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;

public final class HunterBoxTree {
    static final int PICKAXE_SLOT = 5;
    public static final double RECENTER_WITHIN = 0.5;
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

    public static Node onGround(HunterRoute route) {
        HunterRegearPortalExit exit = route.regear().portalExit();
        return siteOrTakeoff(new HunterChooseBox(route), () -> exit.boxRefused(),
            sensors -> dryGround(sensors) && exit.siteWalkLeft(),
            HunterPortalExitTree.build(route), new HunterChooseBox(route), gatedTakeoff(route));
    }

    public static Guard dryGroundSiteGuard(HunterRegearPortalExit exit, Node body) {
        return new Guard(new Condition("on-dry-ground", HunterBoxTree::dryGround), body)
            .stayWhile(new Condition("dry-ground-or-walking-away-from-the-portal", sensors -> dryGround(sensors) || exit.walking()));
    }

    private static boolean dryGround(Sensors sensors) { return sensors.onGround() && !sensors.inWater() && !sensors.submerged(); }

    static Node siteOrTakeoff(Node choose, BooleanSupplier refusedForPortal, Predicate<Sensors> mayWalk, Node walk, Node chooseAgain, Node takeoff) {
        return new Selector("box-site-or-takeoff", choose,
            new Sequence("walk-away-from-the-portal-then-choose-again",
                new Condition("every-site-refused-for-a-portal-on-dry-ground", sensors -> refusedForPortal.getAsBoolean() && mayWalk.test(sensors)), walk, chooseAgain),
            new Sequence("takeoff-unless-a-portal-refused-every-site", new Condition("no-portal-refusal", sensors -> !refusedForPortal.getAsBoolean()), takeoff));
    }

    public static Node gatedTakeoff(HunterRoute route) {
        return gatedTakeoff(() -> platformPossible(route.regear().platformAttemptsLeft(), HunterTravelTree.nativeMode(route)), takeoff(route),
            () -> HunterUserOrder.pending(route), HunterRelocationTree.build(route, "no-box-placement"));
    }

    static boolean platformPossible(boolean attemptsLeft, boolean nativeMode) { return attemptsLeft && !nativeMode; }

    static Node gatedTakeoff(BooleanSupplier platformPossible, Node takeoff, BooleanSupplier userOrderPending, Node relocate) {
        return new Selector("takeoff-while-platform-attempts-left",
            new Sequence("takeoff-for-platform", new Condition("platform-possible", sensors -> platformPossible.getAsBoolean()), takeoff),
            new Sequence("relocate-while-a-user-order-waits", new Condition("user-order-pending", sensors -> userOrderPending.getAsBoolean()), relocate),
            new Fail(FailureCode.UNREACHABLE, "no 2x2 box placement holds here and no platform in the air is possible"));
    }

    public static Node center(HunterRoute route) {
        return new Timeout(CENTER_WAIT_TICKS + INITIAL_CENTER_TICKS + 100, new Sequence("center-box",
            new WaitUntil(new Condition("on-box-floor", route.regear().box()::onFloor), CENTER_WAIT_TICKS),
            new Timeout(INITIAL_CENTER_TICKS, new WithLease(Set.of(Resource.BARITONE, Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT, HunterCenterOnBox.initial(route)))));
    }

    public static Node recenter(HunterRoute route, double within) {
        return new Timeout(RECENTER_TICKS, new WithLease(Set.of(Resource.BARITONE, Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT, HunterCenterOnBox.recenter(route, within)));
    }

    public static Node build(HunterRoute route) {
        return new Deferred("build-box", () -> {
            HunterRegearBox box = route.regear().box();
            Key<BlockPos> key = new Key<>("hunter-box-block", BlockPos.class, Scope.OWNER, false);
            return new Timeout(route.settings().integer("regear-seconds") * 20, buildBox(box, route, key));
        });
    }

    public static Node clearInterior(HunterRoute route) {
        Key<BlockPos> key = new Key<>("hunter-box-clear", BlockPos.class, Scope.OWNER, false);
        return new Sequence("clear-box-interior", route.regear().box().interior().stream()
            .map(pos -> new Selector("leave-" + pos.toShortString(), clearCell(route, pos, key), new Succeed())).toArray(Node[]::new));
    }

    public static Node breakAbove(HunterRoute route, BlockPos above) {
        Key<BlockPos> key = new Key<>("hunter-box-above-chest", BlockPos.class, Scope.OWNER, false);
        return new Selector("clear-above-service-chest", new Condition("nothing-above-the-chest", sensors -> !HunterRegearBox.obstruction(route.world(), above)),
            new Sequence("break-above-the-chest", new SetValue<>(key, ctx -> above),
                new Timeout(ABOVE_CHEST_TICKS, new WithLease(Set.of(Resource.MINING, Resource.SLOT, Resource.LOOK), LeasePolicy.WAIT, mineCell(route, above,
                    key))))).propagateFailures();
    }

    public static Node walkTo(HunterRoute route, BlockPos stand) {
        return new Selector("walk-to-" + stand.toShortString(),
            new Condition("already-at-the-stand", sensors -> Math.hypot(sensors.x() - (stand.getX() + 0.5), sensors.z() - (stand.getZ() + 0.5)) <= STAND_DISTANCE
                && sensors.feetY() == stand.getY()),
            new Selector("walk-or-continue", new Timeout(STAND_WALK_TICKS, GroundTravel.withoutBreaking(stand, route.baritone(), route.outputs())), new Succeed()));
    }

    public static Node exit(HunterRoute route) {
        return new Deferred("exit-box", () -> {
            HunterRegearBox box = route.regear().box();
            int ticks = route.settings().integer("regear-seconds") * 20;
            if (!box.known()) return new Timeout(ticks, new HunterEndBox(route));
            Key<BlockPos> key = new Key<>("hunter-box-break", BlockPos.class, Scope.OWNER, false);
            List<Node> breaks = new ArrayList<>();
            breaks.add(EquipmentTree.prepareHeldKeepingHotbar(new InventoryLayout(route.world()), HunterRegear::obsidianPickaxe, PICKAXE_SLOT, route.outputs(), route.journal()));
            for (BlockPos pos : box.exitOrder()) breaks.add(breakCell(route, pos, key));
            return new Timeout(ticks, exitBox(box, breaks, route));
        });
    }

    public static Node forgetFromSafeSpot(HunterRoute route) {
        return new Deferred("dismantle-within-reach-or-forget-in-place", () -> {
            HunterRegearBox box = route.regear().box();
            HunterRegearPortalExit exit = route.regear().portalExit();
            int cuts = exit.cutsFor(box.center());
            double farthest = box.placed().stream().mapToDouble(pos -> eyeDistance(route, pos)).max().orElse(0);
            String reason = inPlaceReason(cuts, farthest);
            if (reason == null) return new HunterCutScope(exit, box.center(), route.regear()::touchingPortal, forget(route));
            return forgetInPlace(route, reason, "cuts=" + cuts + " reach=" + WALL_REACH + " farthest=" + Math.round(farthest * 10) / 10.0);
        });
    }

    static String inPlaceReason(int cuts, double farthest) {
        if (cuts >= HunterRegearPortalExit.CUT_LIMIT) return "portal-contact";
        return farthest > WALL_REACH ? "out-of-reach" : null;
    }

    public static Node forgetInPlace(HunterRoute route, String reason, String detail) {
        return new Sequence("forget-box-in-place", new InventoryMilestone("note-box-forgotten-in-place", ctx -> {
            route.runtime().log("REGEAR_BOX_FORGOTTEN_IN_PLACE reason=" + reason + " " + detail);
            route.regear().box().requestForget(reason);
        }), new HunterForgetMissedBox(route));
    }

    public static Node forget(HunterRoute route) {
        return new Deferred("dismantle-missed-box-before-forgetting", () -> {
            HunterRegearBox box = route.regear().box();
            BlockPos origin = route.world().feet().toImmutable();
            Key<BlockPos> key = new Key<>("hunter-missed-box-break", BlockPos.class, Scope.OWNER, false);
            List<Node> cleanup = new ArrayList<>();
            cleanup.add(bestEffort("close-before-box-cleanup", ContainerTree.close(route.outputs())));
            if (box.placed().stream().anyMatch(pos -> !HunterMiningRule.supportsPlayer(route.world(), pos))) {
                cleanup.add(bestEffort("prepare-box-cleanup-pickaxe", EquipmentTree.prepareHeldKeepingHotbar(new InventoryLayout(route.world()),
                    HunterRegear::obsidianPickaxe, PICKAXE_SLOT, route.outputs(), route.journal())));
            }
            for (BlockPos pos : List.copyOf(box.placed())) cleanup.add(breakPlacedCell(route, pos, key));
            cleanup.add(new Delay(5));
            cleanup.add(bestEffort("collect-missed-box-obsidian", new RepeatUntil("nearby-box-obsidian-collected",
                () -> !HunterRegearBox.dropsNear(route.world(), origin), Math.max(24, box.placed().size()),
                pickUpMissedBoxObsidian(route, origin, box))));
            cleanup.add(new HunterForgetMissedBox(route));
            return new Timeout(Integer.MAX_VALUE, new Sequence("dismantle-and-forget-box", cleanup.toArray(Node[]::new)));
        });
    }

    private static Node takeoff(HunterRoute route) {
        return new Deferred("takeoff-for-platform", () -> {
            FlightPlan plan = HunterTreeKit.flightPlan(route, route.world()::feet);
            plan.pilot().useEquipmentJournal(route.journal());
            return FlightScope.unmeasured(plan, new Timeout(1800, new Sequence("wear-arm-and-take-off",
                FlightEquipmentTree.wear(plan, true, "wear-arm-and-take-off"), FlightEquipmentTree.rockets(plan), FlightTakeoffTree.build(plan))));
        });
    }

    private static Node cells(HunterRoute route, String name, List<BlockPos> positions, Key<BlockPos> key) {
        return new Sequence("place-" + name, positions.stream().map(pos -> cell(route, pos, key)).toArray(Node[]::new));
    }

    private static Node cell(HunterRoute route, BlockPos pos, Key<BlockPos> key) {
        int delay = route.settings().integer("regear-place-delay");
        boolean floor = route.regear().box().floor().contains(pos);
        return new Selector("box-cell-" + pos.toShortString(), new Condition("cell-closed", sensors -> floor
            ? HunterRegearBox.floorFilled(route.world(), pos) : HunterRegearBox.closed(route.world(), pos)),
            new Sequence("place-box-cell", obsidianReady(route),
                new Selector("cell-within-reach", new Condition("cell-near-the-eyes", sensors -> eyeDistance(route, pos) <= WALL_REACH),
                    recenter(route, HunterCenterOnBox.DONE_DISTANCE)),
                floor ? new Condition("floor-needs-obsidian", sensors -> !HunterRegearBox.floorFilled(route.world(), pos)) : clearWall(route, pos, key),
                new SetValue<>(key, ctx -> pos),
                new Retry(CELL_ATTEMPTS, 0, stepAsideDelayAndPlace(route, pos, delay, key))),
            new Succeed());
    }

    private static Node clearCell(HunterRoute route, BlockPos pos, Key<BlockPos> key) {
        return new Selector("clear-" + pos.toShortString(), new Condition("nothing-in-the-way", sensors -> !HunterRegearBox.obstruction(route.world(), pos)),
            clearObstruction(route, pos, key)).propagateFailures();
    }

    private static Node clearWall(HunterRoute route, BlockPos pos, Key<BlockPos> key) {
        return new Selector("clear-wall-" + pos.toShortString(),
            new Condition("wall-replaceable", sensors -> !HunterRegearBox.floorFilled(route.world(), pos)),
            clearObstruction(route, pos, key)).propagateFailures();
    }

    private static Node clearObstruction(HunterRoute route, BlockPos pos, Key<BlockPos> key) {
        return new Sequence("break-in-the-way", new SetValue<>(key, ctx -> pos),
            new Retry(CLEAR_ATTEMPTS, 0, new Timeout(CLEAR_TICKS, new WithLease(Set.of(Resource.MINING, Resource.SLOT, Resource.LOOK), LeasePolicy.WAIT,
                mineCell(route, pos, key)))));
    }

    private static Node mineCell(HunterRoute route, BlockPos pos, Key<BlockPos> key) {
        return new While(new Condition("not-player-support", sensors -> !HunterMiningRule.supportsPlayer(route.world(), pos)),
            new BreakBlock(key, false, route.world(), route.outputs()));
    }

    private static Node stepAside(HunterRoute route, BlockPos pos) {
        return new Selector("step-aside-if-in-the-way", new Condition("player-clear-of-cell", sensors -> !HunterRegearBox.occupies(route.world(), pos)),
            new Timeout(STEP_ASIDE_TICKS, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT, new HunterStepAside(route, pos))));
    }

    private static double eyeDistance(HunterRoute route, BlockPos pos) {
        TargetPoint eyes = route.world().eyes();
        double dx = pos.getX() + 0.5 - eyes.x();
        double dy = pos.getY() + 0.5 - eyes.y();
        double dz = pos.getZ() + 0.5 - eyes.z();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static Node breakCell(HunterRoute route, BlockPos pos, Key<BlockPos> key) {
        return new Selector("break-box-cell-" + pos.toShortString(),
            new Condition("nothing-to-break", sensors -> !HunterRegearBox.breakable(route.world(), pos)),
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
                    new While(new Condition("own-obsidian-without-player-support", sensors -> route.regear().box().placed().contains(pos)
                        && route.world().inBounds(pos) && route.world().loaded(pos)
                        && (route.world().state(pos).isOf(Blocks.OBSIDIAN) || route.world().cleared(pos))
                        && !HunterMiningRule.supportsPlayer(route.world(), pos)),
                        new Sequence("mine-owned-box-cell", new HunterHoldBoxTool(route, pos), mineCell(route, pos, key)))))))),
            new WithLease(Set.of(Resource.MINING), LeasePolicy.WAIT, new HunterReleaseBoxTool(route, pos)));
    }

    public static Node obsidianReady(HunterRoute route) {
        return new Selector("obsidian-in-hotbar", new Condition("obsidian-held", sensors -> route.world().findSlot(stack -> stack.isOf(Items.OBSIDIAN)) >= 0),
            EquipmentTree.prepareHeldKeepingHotbar(new InventoryLayout(route.world()), stack -> stack.isOf(Items.OBSIDIAN), OBSIDIAN_SLOT, route.outputs(), route.journal()))
            .propagateFailures();
    }

    private static Node bestEffort(String name, Node child) {
        return new Selector("best-effort(" + name + ")", child, new Succeed());
    }

    private static Sequence pickUpBoxObsidian(HunterRoute route, HunterRegearBox box) {
        return new Sequence("pick-up-box-obsidian",
                        new HunterBoxPickupBaseline(route),
                        new Timeout(500, new PickupItem(box.center(), stack -> stack.isOf(Items.OBSIDIAN), () -> box.baseline(), "box-obsidian",
                            route.world(), route.baritone(), route.outputs(), route.journal(), box::ownDrop)));
    }

    private static Sequence boxRound(HunterRoute route, HunterRegearBox box, Key<BlockPos> key) {
        return new Sequence("box-round",
                    cells(route, "floor", box.floor(), key),
                    new Sequence("walls-from-the-center", recenter(route, RECENTER_WITHIN), cells(route, "walls", box.walls(), key)),
                    cells(route, "roof", box.roof(), key),
                    new HunterNoteBoxRound(route));
    }

    private static Sequence collectBoxObsidian(HunterRegearBox box, HunterRoute route) {
        return new Sequence("collect-box-obsidian", new Condition("on-box-floor", box::onFloor),
                    new RepeatUntil("box-obsidian-collected", () -> !box.dropsNear(route.world()), 24, pickUpBoxObsidian(route, box)));
    }

    private static Sequence stepAsideDelayAndPlace(HunterRoute route, BlockPos pos, int delay, Key<BlockPos> key) {
        return new Sequence("step-aside-delay-and-place", stepAside(route, pos), new Delay(delay),
                    new Timeout(100, new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT,
                        PlaceBlock.box(key, stack -> stack.isOf(Items.OBSIDIAN), false, route.world(), route.outputs()))),
                    new HunterNoteBoxBlock(route, key));
    }

    private static Sequence buildBox(HunterRegearBox box, HunterRoute route, Key<BlockPos> key) {
        return new Sequence("build-box",
                new RepeatUntil("box-closed", () -> box.missing(route.world()) == 0, ROUNDS, boxRound(route, box, key)),
                new HunterFinishBox(route));
    }

    private static Sequence exitBox(HunterRegearBox box, List<Node> breaks, HunterRoute route) {
        return new Sequence("exit-box",
                bestEffort("break-above-floor", new While(new Condition("on-box-floor", box::onFloor),
                    new Sequence("break-above-floor", breaks.toArray(Node[]::new)))),
                bestEffort("collect-box-obsidian", collectBoxObsidian(box, route)),
                new HunterEndBox(route));
    }

    private static Sequence pickUpMissedBoxObsidian(HunterRoute route, BlockPos origin, HunterRegearBox box) {
        return new Sequence("pick-up-missed-box-obsidian", new HunterBoxPickupBaseline(route),
                    new Timeout(500, new PickupItem(origin, stack -> stack.isOf(Items.OBSIDIAN), () -> box.baseline(),
                        "missed-box-obsidian", route.world(), route.baritone(), route.outputs(), route.journal(),
                        pos -> pos.getSquaredDistance(origin) <= 64)));
    }
}
