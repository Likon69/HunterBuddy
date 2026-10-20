package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.mc.InventoryLayout;
import com.hunterbuddy.behavior.nodes.BreakBlock;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Fail;
import com.hunterbuddy.behavior.nodes.FlightScope;
import com.hunterbuddy.behavior.nodes.PickupItem;
import com.hunterbuddy.behavior.nodes.PlaceBlock;
import com.hunterbuddy.behavior.nodes.RepeatUntil;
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
import com.hunterbuddy.behavior.trees.EquipmentTree;
import com.hunterbuddy.behavior.trees.FlightEquipmentTree;
import com.hunterbuddy.behavior.trees.FlightTakeoffTree;
import com.hunterbuddy.behavior.trees.GroundTravel;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;

public final class HunterBoxTree {
    static final int PICKAXE_SLOT = 5;
    private static final int OBSIDIAN_SLOT = 6;

    private HunterBoxTree() {}

    static Node platformOrLand(HunterRoute route) {
        return new Selector("platform-while-attempts-left",
            new Sequence("platform-attempt", new Condition("platform-attempts-left", sensors -> route.regear.platformAttemptsLeft()), platformInAir(route)),
            new Deferred("land-in-place", () -> HunterRegearTree.landInPlace(route)));
    }

    private static Node platformInAir(HunterRoute route) {
        Key<BlockPos> anchor = new Key<>("hunter-box-anchor", BlockPos.class, Scope.OWNER, false);
        Node platform = new Timeout(1200, new Sequence("platform-in-air",
            new Retry(2, 100, new Condition("no-lava-below", sensors -> !HunterRegearBox.lavaNear(route.world, route.world.feet(), -4, -1))),
            new Timeout(600, new WithLease(Set.of(Resource.MOVEMENT), LeasePolicy.WAIT, new HunterAwaitAnchor(route))),
            obsidianReady(route),
            new Retry(3, 0, new Sequence("place-anchor", new SetValue<>(anchor, ctx -> HunterAwaitAnchor.dropCell(ctx.sensors())),
                new Timeout(100, new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT,
                    PlaceBlock.boxAgainstAir(anchor, stack -> stack.isOf(Items.OBSIDIAN), route.world, route.outputs))),
                new HunterNoteBoxBlock(route, anchor)))));
        return HunterRouteTree.fallback("PLATFORM_AIR", platform, new Sequence("note-platform-failure-and-land",
            new HunterNotePlatformFailure(route), new Deferred("land-in-place", () -> HunterRegearTree.landInPlace(route))));
    }

    static Node onGround(HunterRoute route) {
        return new Selector("box-site-or-takeoff", new HunterChooseBox(route), gatedTakeoff(route));
    }

    static Node gatedTakeoff(HunterRoute route) {
        return new Selector("takeoff-while-platform-attempts-left",
            new Sequence("takeoff-for-platform", new Condition("platform-attempts-left", sensors -> route.regear.platformAttemptsLeft()), takeoff(route)),
            new Fail(FailureCode.UNREACHABLE, "no 2x2 box placement holds here and the platform in the air failed"));
    }

    static Node build(HunterRoute route) {
        return new Deferred("build-box", () -> {
            HunterRegearBox box = route.regear.box;
            Key<BlockPos> key = new Key<>("hunter-box-block", BlockPos.class, Scope.OWNER, false);
            return new Timeout(route.settings.integer("regear-seconds") * 20, new Sequence("build-box",
                new WaitUntil(new Condition("on-box-floor", box::onFloor), 300),
                new Selector("center-in-cell", new Condition("centered", box::centered),
                    new Deferred("walk-to-cell-center", () -> GroundTravel.withoutBreaking(route.world.feet(), route.baritone, route.outputs)),
                    new Succeed()),
                cells(route, "floor", box.floor(), key),
                cells(route, "walls", box.walls(), key),
                cells(route, "roof", box.roof(), key),
                new Selector("verify-box", new RepeatUntil("box-complete", () -> box.missing(route.world) == 0, 3,
                    cells(route, "verify", box.cells(), key)), new Succeed()),
                new HunterFinishBox(route)));
        });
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
        return new Selector("box-cell-" + pos.toShortString(), new Condition("cell-filled", sensors -> HunterRegearBox.filled(route.world, pos)),
            new Sequence("place-box-cell", obsidianReady(route), new SetValue<>(key, ctx -> pos),
                new Retry(3, 0, new Sequence("place-and-note", new Timeout(100, new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT),
                    LeasePolicy.WAIT, PlaceBlock.box(key, stack -> stack.isOf(Items.OBSIDIAN), false, route.world, route.outputs))),
                    new HunterNoteBoxBlock(route, key)))),
            new Succeed());
    }

    private static Node breakCell(HunterRoute route, BlockPos pos, Key<BlockPos> key) {
        return new Selector("break-box-cell-" + pos.toShortString(),
            new Condition("not-our-obsidian", sensors -> !route.regear.box.ours(route.world, pos)),
            new Sequence("break-our-obsidian", new SetValue<>(key, ctx -> pos),
                new Retry(3, 0, new Timeout(400, new WithLease(Set.of(Resource.MINING, Resource.SLOT, Resource.LOOK), LeasePolicy.WAIT,
                    new Sequence("mine-box-cell", new HunterHoldBoxTool(route, pos), new BreakBlock(key, false, route.world, route.outputs),
                        new HunterReleaseBoxTool(route, pos)))))),
            new Succeed());
    }

    private static Node obsidianReady(HunterRoute route) {
        return new Selector("obsidian-in-hotbar", new Condition("obsidian-held", sensors -> route.world.findSlot(stack -> stack.isOf(Items.OBSIDIAN)) >= 0),
            EquipmentTree.prepareHeld(new InventoryLayout(route.world), stack -> stack.isOf(Items.OBSIDIAN), OBSIDIAN_SLOT, route.outputs, route.journal))
            .propagateFailures();
    }

    private static Node bestEffort(String name, Node child) {
        return new Selector("best-effort(" + name + ")", child, new Succeed());
    }
}
