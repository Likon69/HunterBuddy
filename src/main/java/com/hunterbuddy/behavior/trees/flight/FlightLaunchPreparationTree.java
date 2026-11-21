package com.hunterbuddy.behavior.trees.flight;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.nodes.flight.ClearLaunchHeadroom;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.flight.FindLaunchPreparation;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.world.PillarUp;
import com.hunterbuddy.behavior.nodes.flight.RecordFailedTakeoff;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.recovery.Retry;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.timing.WaitUntil;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.ConsumablePolicy;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.util.math.BlockPos;

import com.hunterbuddy.behavior.trees.inventory.EquipmentTree;

public final class FlightLaunchPreparationTree {
    private static final Key<BlockPos> POINT = new Key<>("prepared-launch-point", BlockPos.class, Scope.OWNER, false);
    private static final Key<Integer> HEIGHT = new Key<>("prepared-launch-height", Integer.class, Scope.OWNER, false);

    private FlightLaunchPreparationTree() {}

    public static Node build(FlightPlan plan) {
        if (!plan.pilot().launchPillarAllowed()) {
            return prepare(plan, FindLaunchPreparation.Mode.CLEAR);
        }
        return new Selector("pillar-or-authorized-air-clearance", prepare(plan, FindLaunchPreparation.Mode.PILLAR),
            prepare(plan, FindLaunchPreparation.Mode.THROUGH), prepare(plan, FindLaunchPreparation.Mode.CLEAR));
    }

    private static Node prepare(FlightPlan plan, FindLaunchPreparation.Mode mode) {
        return new Sequence(switch (mode) {
            case PILLAR -> "build-launch-pillar";
            case THROUGH -> "build-launch-pillar-through";
            case CLEAR -> "clear-launch-headroom";
        }, new Timeout(2400, new FindLaunchPreparation(plan, POINT, HEIGHT, mode)),
            new TravelToFlightLaunch(plan, POINT),
            new WaitUntil(new Condition("native launch travel finished", sensors -> !plan.nativeMovement()), 100),
            new Deferred("prepare-supported-air-column", () -> switch (mode) {
                case PILLAR -> new Sequence("prepare-disposable-block-and-rise",
                    EquipmentTree.prepareHeldKeepingHotbar(new InventoryLayout(plan.world()), plan.outputs().placement()::pillarItem,
                        5, plan.outputs(), plan.pilot().equipmentJournal()),
                    new Timeout(1800, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK, Resource.SLOT, Resource.INTERACT),
                        LeasePolicy.WAIT, new PillarUp(ctx -> ctx.bb().get(ctx.owner(), HEIGHT).orElseThrow(), plan.world(), plan.outputs()))));
                case THROUGH -> through(plan);
                case CLEAR -> new Timeout(2400, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK, Resource.MINING, Resource.SLOT),
                    LeasePolicy.WAIT, new ClearLaunchHeadroom(plan)));
            }),
            new RecordFailedTakeoff(plan, TakeoffTree.build(plan.world(), plan.outputs(),
                FlightTakeoffTree.YAW, FlightTakeoffTree.launchCondition(plan))));
    }

    private static Node through(FlightPlan plan) {
        AtomicInteger target = new AtomicInteger();
        return new Sequence("prepare-disposable-block-and-climb-through",
            EquipmentTree.prepareHeldKeepingHotbar(new InventoryLayout(plan.world()), plan.outputs().placement()::pillarItem,
                5, plan.outputs(), plan.pilot().equipmentJournal()),
            new InventoryMilestone("read-through-pillar-height", ctx -> target.set(ctx.bb().get(ctx.owner(), HEIGHT)
                .orElseThrow(() -> new OperationFailure(FailureCode.NO_OPTION, "through-pillar height is missing")))),
            new Timeout(24 * (3 * 301 + 1800 + 1), new WithLease(
                Set.of(Resource.MOVEMENT, Resource.LOOK, Resource.SLOT, Resource.INTERACT, Resource.MINING), LeasePolicy.WAIT,
                new RepeatUntil("through-pillar-height-reached", () -> plan.world().available()
                    && plan.world().client().player.isOnGround() && plan.world().client().player.getY() >= target.get(), 24,
                    new Deferred("clear-and-rise-one-block", () -> {
                        int nextHeight = Math.min(target.get(), plan.world().feet().getY() + 1);
                        return new Sequence("clear-headroom-and-pillar-once",
                            new InventoryMilestone("through-pillar-block-available", ctx -> {
                                if (ConsumablePolicy.pillarBlocks(plan.world(), plan.baritone()) == 0) {
                                    throw new OperationFailure(FailureCode.MISSING_ITEM, "pillar reserve=25; no usable throwaway block");
                                }
                            }),
                            new Retry(3, 0, new Timeout(301, new ClearLaunchHeadroom(plan, true)))
                                .on(FailureCode.TIMEOUT, FailureCode.NOT_CONFIRMED, FailureCode.NO_PROGRESS),
                            new Timeout(1800, new PillarUp(nextHeight, plan.world(), plan.outputs())));
                    })))));
    }
}
