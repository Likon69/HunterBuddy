package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.mc.InventoryLayout;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.KeepFlying;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.RepeatUntil;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.TransferItems;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.ContainerTree;
import com.hunterbuddy.behavior.trees.EquipmentTree;
import java.util.Set;
import java.util.function.BooleanSupplier;

public final class HunterRegearTree {
    private HunterRegearTree() {}

    public static Node build(HunterRoute route) {
        HunterRegear regear = route.regear;
        regear.begin();
        Node decision = new ReactiveSelector("regear",
            new Guard(new Condition("away-from-regear-site", sensors -> regear.awayFromSite()), step(route, "RETURN_SITE",
                new Deferred("return-to-regear-site", () -> HunterTravelTree.build(route, regear::site))))
                .stayWhile(new Condition("until-regear-site-reached", sensors -> true)),
            guard("exit-due", regear::exitDue, step(route, "EXIT", HunterBoxTree.exit(route))),
            guard("regear-impossible", regear::impossible, step(route, "EXHAUSTED", new HunterMarkResourcesExhausted(route, regear::impossibleReason))),
            guard("spare-conversion-due", regear::spareConversionDue, step(route, "SPARE", convertOneSpareChest(route))),
            guard("service-chest-broken", regear::serviceChestBroken, step(route, "COLLECT", new Sequence("collect-service-obsidian",
                collectObsidian(route, regear.service), finishUnlessConversionDue(route)))),
            guard("shulker-stored", regear::shulkerStored, step(route, "BREAK", new Sequence("close-and-break-service-chest",
                ContainerTree.close(route.outputs), HunterConsumedChestTree.breakChest(route, regear.service)))),
            guard("shulker-recovered", regear::shulkerRecovered, step(route, "STORE", new Sequence("open-chest-and-store-shulker",
                openServiceChest(route), storeShulker(route)))),
            guard("supplies-taken", regear::suppliesTaken, step(route, "RECOVER", new Sequence("close-and-recover-shulker",
                ContainerTree.close(route.outputs), new Deferred("recover-shulker", () -> recoverShulker(route))))),
            guard("shulker-open", regear::shulkerOpen, step(route, "TAKE", new Deferred("take-supplies", () -> HunterTakeSuppliesTree.build(route)))),
            guard("shulker-placed", regear::shulkerPlaced, step(route, "OPEN_SHULKER", new Deferred("open-shulker", () -> openShulker(route)))),
            guard("shulker-in-inventory", regear::shulkerInInventory, step(route, "PLACE_SHULKER", new Sequence("close-and-place-shulker",
                ContainerTree.close(route.outputs), new Deferred("place-shulker", () -> placeShulker(route))))),
            guard("service-chest-open", regear::serviceChestOpen, step(route, "TAKE_SHULKER", new Sequence("choose-and-take-supply-shulker",
                new HunterChooseSupplyShulker(route), new Selector("take-chosen-supply-shulker",
                    new Condition("no-supply-shulker", sensors -> regear.noSupplyShulker()), takeShulkerOut(route))))),
            guard("service-chest-placed", regear::serviceChestPlaced, step(route, "OPEN_SERVICE", openServiceChest(route))),
            guard("box-built", regear::boxBuilt, step(route, "PLACE_SERVICE", new Sequence("choose-site-and-place-service-chest",
                new HunterChooseRegearSite(route), HunterConsumedChestTree.place(route, regear.service)))),
            guard("box-missed", regear::boxMissed, step(route, "BOX_MISSED", new HunterForgetMissedBox(route))),
            guard("box-known", regear::boxKnown, step(route, "BUILD_BOX", HunterBoxTree.build(route))),
            new Guard(new Condition("gliding", sensors -> sensors.gliding()), step(route, "PLATFORM", HunterBoxTree.platformOrLand(route))),
            new Guard(new Condition("on-dry-ground", sensors -> sensors.onGround() && !sensors.inWater() && !sensors.submerged()),
                step(route, "BOX_SITE", HunterBoxTree.onGround(route))),
            guard("otherwise", () -> true, step(route, "TAKEOFF", HunterBoxTree.gatedTakeoff(route))));
        return new Timeout(route.settings.integer("regear-seconds") * 20,
            new RepeatUntil("regear-finished", regear::finished, 32, decision));
    }

    static Node placeShulker(HunterRoute route) {
        return new Timeout(700, new Sequence("place-supply-shulker",
            EquipmentTree.prepareHeld(new InventoryLayout(route.world), stack -> route.regear.shulker.signature().matches(stack), 8, route.outputs, route.journal),
            EquipmentTree.place(route.regear.shulker, route.world, route.outputs)));
    }

    static Node openShulker(HunterRoute route) {
        return new Timeout(240, new Sequence("confirm-and-open-shulker", new HunterConfirmShulkerPlacement(route),
            ContainerTree.open(route.regear.shulker, route.world, route.outputs, route.journal)));
    }

    static Node recoverShulker(HunterRoute route) {
        return HunterRecoverShulkerTree.build(route);
    }

    static Node openServiceChest(HunterRoute route) {
        return new Deferred("open-service-chest", () -> new Timeout(240,
            ContainerTree.open(route.regear.service.pos, route.world, route.outputs, route.journal)));
    }

    static Node landInPlace(HunterRoute route) {
        return new Timeout(route.settings.integer("regear-seconds") * 20, new KeepFlying(route.world, route.baritone, route.outputs));
    }

    private static Node takeShulkerOut(HunterRoute route) {
        return new Timeout(240, new WithLease(Set.of(Resource.INVENTORY), LeasePolicy.WAIT,
            new TransferItems(route.outputs.inventory(), route.regear::takeShulkerTransaction, null, route.journal,
                "take supply shulker", null, route.regear::noteShulkerTaken)));
    }

    private static Node storeShulker(HunterRoute route) {
        return new Timeout(240, new WithLease(Set.of(Resource.INVENTORY), LeasePolicy.WAIT,
            new TransferItems(route.outputs.inventory(), route.regear::storeShulkerTransaction, null, route.journal,
                "store supply shulker", null, route.regear::noteStored)));
    }

    private static Node convertOneSpareChest(HunterRoute route) {
        HunterRegearChest spare = route.regear.spare;
        return new Sequence("convert-one-spare-chest", new HunterBeginSpareConversion(route),
            new Selector("reuse-spare-chest", new Condition("spare-already-placed", sensors -> spare.placed), HunterConsumedChestTree.place(route, spare)).propagateFailures(),
            HunterConsumedChestTree.breakChest(route, spare), collectObsidian(route, spare), new HunterEndSpareConversion(route));
    }

    static Node collectObsidian(HunterRoute route, HunterRegearChest chest) {
        return HunterRouteTree.fallback("REGEAR_OBSIDIAN", HunterConsumedChestTree.pickUp(route, chest), new HunterNoteObsidianMissed(route, chest));
    }

    private static Node finishUnlessConversionDue(HunterRoute route) {
        return new Selector("finish-unless-conversion-due",
            new Sequence("finish-with-shortage", new Condition("regear-shortage", sensors -> route.regear.hasShortage()),
                new HunterMarkResourcesExhausted(route, () -> route.regear.shortage)),
            new Condition("regear-already-finished", sensors -> route.regear.done()),
            new Condition("spare-conversion-due", sensors -> route.regear.spareConversionDue()), new HunterMarkRegearDone(route)).propagateFailures();
    }

    private static Node step(HunterRoute route, String label, Node branch) {
        return HunterRouteTree.fallback("REGEAR_" + label, branch, new HunterNoteRegearFailure(route, "note-regear-step-failure", "REGEAR_STEP"));
    }

    private static Node guard(String name, BooleanSupplier fact, Node child) {
        return new Guard(new Condition(name, sensors -> fact.getAsBoolean()), child);
    }
}
