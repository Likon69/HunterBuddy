package com.hunterbuddy.behavior.hunter.regear.session;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterBeginSpareConversion;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterChooseSupplyShulker;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterConfirmShulkerPlacement;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterConsumedChestTree;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterEndSpareConversion;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterFailShulkerPlacement;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterNoteObsidianMissed;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterNoteShulkerTaken;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterRecoverShulkerTree;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterRegearChest;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterTakeSuppliesTree;
import com.hunterbuddy.behavior.hunter.regear.recovery.HunterRecoverItemsTree;
import com.hunterbuddy.behavior.hunter.regear.site.HunterBoxTree;
import com.hunterbuddy.behavior.hunter.regear.site.HunterCenterOnBox;
import com.hunterbuddy.behavior.hunter.regear.site.HunterChooseRegearSite;
import com.hunterbuddy.behavior.hunter.regear.site.HunterPortalExitTree;
import com.hunterbuddy.behavior.hunter.regear.site.HunterNextRegearRound;
import com.hunterbuddy.behavior.hunter.regear.site.HunterNoteRegearPlacementFailure;
import com.hunterbuddy.behavior.hunter.regear.site.HunterNoteRegearStepFailure;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearAirTree;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearReturnTree;
import com.hunterbuddy.behavior.hunter.route.composition.HunterMarkResourcesExhausted;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.timing.Delay;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.recovery.Retry;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.inventory.TransferItems;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.inventory.ContainerTree;
import com.hunterbuddy.behavior.trees.inventory.EquipmentTree;
import java.util.Set;
import net.minecraft.util.math.BlockPos;
import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.guard;

public final class HunterRegearTree {
    private static final int DECISIONS = 96;
    private static final int SERVICE_CHEST_ATTEMPTS = 15;
    static final int SHULKER_ATTEMPTS = 15;
    private static final int SHULKER_ATTEMPT_TICKS = 40;
    private static final int SHULKER_UNIT_TICKS = 3000;
    private static final int OPEN_ATTEMPTS = 10;
    private static final int OPEN_ATTEMPT_TICKS = 40;

    private HunterRegearTree() {}

    public static Node build(HunterRoute route) {
        HunterRegear regear = route.regear();
        regear.begin();
        Node decision = new ReactiveSelector("regear",
            HunterPortalExitTree.contactGate(regear.portalExit(), regear::touchingPortal, step(route, "PORTAL_EXIT", HunterPortalExitTree.build(route))),
            HunterPortalExitTree.knownBoxGate(() -> HunterPortalExitTree.knownBoxNearPortal(route), () -> regear.boxKnown() && !regear.done(), step(route, "BOX_NEAR_PORTAL",
                new Sequence("refuse-and-dismantle-known-box", HunterPortalExitTree.refuseKnownBox(route), HunterBoxTree.forgetFromSafeSpot(route)))),
            returnToSite(route),
            guard("recover-before-exit", regear::recoverDue, step(route, "RECOVER_ITEMS", new Deferred("recover-items", () -> HunterRecoverItemsTree.build(route)))),
            guard("exit-due", regear::exitDue, step(route, "EXIT", HunterBoxTree.exit(route))),
            guard("continuation-impossible", regear::continuationImpossible, step(route, "END_CONTINUATION",
                new Sequence("end-continuation-and-finish", new HunterDropContinuation(route), new HunterMarkRegearDone(route)))),
            guard("regear-impossible", regear::impossible, step(route, "EXHAUSTED", new HunterMarkResourcesExhausted(route, regear::impossibleReason))),
            guard("low-box-conversion-due", regear::lowBoxConversionDue, step(route, "SPARE",
                convertSpareInLowBox(route))),
            guard("low-box-becomes-normal", regear::lowBoxCanBecomeNormal, step(route, "RAISE_BOX", new HunterRaiseBox(route))),
            guard("low-box-conversion-finished", () -> regear.boxBuilt() && regear.box().low(), new HunterMarkRegearDone(route)),
            guard("spare-conversion-due", regear::spareConversionDue, step(route, "SPARE", convertOneSpareChest(route))),
            guard("service-chest-broken", regear::serviceChestBroken, step(route, "COLLECT", new Sequence("collect-service-obsidian",
                collectObsidian(route, regear.service()), finishUnlessConversionDue(route)))),
            guard("next-regear-round", regear.supply()::nextRoundDue, step(route, "NEXT_ROUND", new HunterNextRegearRound(route))),
            guard("shulker-stored", regear.supply()::storedOrNone, step(route, "BREAK", new Sequence("close-and-break-service-chest",
                ContainerTree.close(route.outputs()), HunterConsumedChestTree.breakChest(route, regear.service())))),
            guard("shulker-recovered", regear.supply()::recovered, step(route, "STORE", new Sequence("open-chest-and-store-shulker",
                openServiceChest(route), openDelay(route), storeShulker(route)))),
            guard("supplies-taken", regear.supply()::suppliesTaken, step(route, "RECOVER", closeAndRecoverShulker(route))),
            guard("shulker-open", regear.supply()::open, step(route, "TAKE", waitAndTakeSupplies(route))),
            guard("shulker-placed", regear.supply()::placed, step(route, "OPEN_SHULKER", new Deferred("open-shulker", () -> openShulker(route)))),
            guard("shulker-in-inventory", regear.supply()::inInventory, step(route, "PLACE_SHULKER", closeAndPlaceShulker(route))),
            guard("service-chest-open", regear::serviceChestOpen, step(route, "TAKE_SHULKER", chooseAndTakeSupplyShulker(route, regear))),
            guard("service-chest-placed", regear::serviceChestPlaced, step(route, "OPEN_SERVICE", openService(route))),
            guard("box-built", regear::boxBuilt, step(route, "PLACE_SERVICE", placeServiceChest(route))),
            guard("box-missed", regear::boxMissed, step(route, "BOX_MISSED", HunterBoxTree.forget(route))),
            guard("box-uncentered", regear::boxUncentered, step(route, "CENTER_BOX", HunterBoxTree.center(route))),
            guard("box-known", regear::boxKnown, step(route, "BUILD_BOX", HunterBoxTree.build(route))),
            new Guard(new Condition("gliding", HunterRegearAirTree::flying), step(route, "PLATFORM", HunterRegearAirTree.platformInFlight(route)))
                .stayWhile(new Condition("air-platform-flight-or-drop", sensors -> HunterRegearAirTree.airPlatformHeld(route, sensors))),
            HunterBoxTree.dryGroundSiteGuard(regear.portalExit(), step(route, HunterRegear.BOX_SITE_STEP, HunterBoxTree.onGround(route))),
            guard("otherwise", () -> true, step(route, "TAKEOFF", HunterBoxTree.gatedTakeoff(route))));
        return new Timeout(HunterTreeKit.regearTicks(route),
            new RepeatUntil("regear-finished", regear::finished, DECISIONS, decision));
    }

    static Node placeShulker(HunterRoute route) {
        return new Timeout(SHULKER_UNIT_TICKS, new Sequence("place-supply-shulker",
            EquipmentTree.prepareHeldKeepingHotbar(new InventoryLayout(route.world()), stack -> route.regear().supply().shulker().signature().matches(stack), 8,
                route.outputs(), route.journal()),
            HunterBoxTree.recenter(route, HunterCenterOnBox.DONE_DISTANCE),
            placeOrSkipSupplyShulker(route)));
    }

    static Node openShulker(HunterRoute route) {
        return new Timeout(OPEN_ATTEMPTS * OPEN_ATTEMPT_TICKS + 300, new Sequence("confirm-and-open-shulker", new HunterConfirmShulkerPlacement(route),
            openDelay(route), new Retry(OPEN_ATTEMPTS, 0, new Timeout(OPEN_ATTEMPT_TICKS,
                ContainerTree.open(route.regear().supply().shulker(), route.world(), route.outputs(), route.journal())))));
    }

    static Node recoverShulker(HunterRoute route) {
        return HunterRecoverShulkerTree.build(route);
    }

    public static Node openServiceChest(HunterRoute route) {
        return new Deferred("open-service-chest", () -> new Retry(OPEN_ATTEMPTS, 0, new Timeout(OPEN_ATTEMPT_TICKS,
            ContainerTree.open(route.regear().service().pos(), route.world(), route.outputs(), route.journal()))));
    }

    private static Node placeServiceChest(HunterRoute route) {
        return new Deferred("place-service-in-box", () -> new Timeout(route.settings().integer("regear-seconds") * 20,
            chooseSiteClearAndPlaceServiceChest(route)));
    }

    private static Node openService(HunterRoute route) {
        return new Deferred("open-service-in-box", () -> {
            BlockPos chest = route.regear().service().pos();
            return new Timeout(route.settings().integer("regear-seconds") * 20, new Sequence("break-above-walk-and-open-service-chest",
                openDelay(route), HunterBoxTree.breakAbove(route, chest.up()), HunterBoxTree.walkTo(route, chest.west()), openServiceChest(route)));
        });
    }

    private static Node takeShulkerOut(HunterRoute route) {
        return new Sequence("take-and-check-supply-shulker", new Timeout(240, new WithLease(Set.of(Resource.INVENTORY), LeasePolicy.WAIT,
            new TransferItems(route.outputs().inventory(), route.regear().supply()::takeTransaction, null, route.journal(),
                "take supply shulker", null, route.regear().supply()::noteTaken))),
            new HunterNoteShulkerTaken(route), ContainerTree.close(route.outputs()));
    }

    public static Node storeShulker(HunterRoute route) {
        return new Timeout(240, new WithLease(Set.of(Resource.INVENTORY), LeasePolicy.WAIT,
            new TransferItems(route.outputs().inventory(), route.regear().supply()::storeTransaction, null, route.journal(),
                "store supply shulker", null, route.regear().supply()::noteStored)));
    }

    private static Node convertOneSpareChest(HunterRoute route) {
        HunterRegearChest spare = route.regear().spare();
        return new Sequence("convert-one-spare-chest", new HunterBeginSpareConversion(route),
            new Selector("reuse-spare-chest", new Condition("spare-already-placed", sensors -> spare.placed()),
                new Sequence("recenter-and-place-spare-chest", HunterBoxTree.recenter(route, HunterBoxTree.RECENTER_WITHIN),
                    HunterConsumedChestTree.place(route, spare))).propagateFailures(),
            HunterConsumedChestTree.breakChest(route, spare), collectObsidian(route, spare), new HunterEndSpareConversion(route));
    }

    public static Node collectObsidian(HunterRoute route, HunterRegearChest chest) {
        return HunterTreeKit.fallback("REGEAR_OBSIDIAN", HunterConsumedChestTree.pickUp(route, chest), new HunterNoteObsidianMissed(route, chest));
    }

    private static Node finishUnlessConversionDue(HunterRoute route) {
        return new Selector("finish-unless-conversion-due",
            new Sequence("finish-with-shortage", new Condition("regear-shortage", sensors -> route.regear().supply().hasShortage()),
                new HunterMarkResourcesExhausted(route, () -> route.regear().supply().shortage())),
            new Condition("regear-already-finished", sensors -> route.regear().done()),
            new Condition("spare-conversion-due", sensors -> route.regear().spareConversionDue()), new HunterMarkRegearDone(route)).propagateFailures();
    }

    private static Node placeDelay(HunterRoute route) {
        return new Delay(route.settings().integer("regear-place-delay"));
    }

    public static Node openDelay(HunterRoute route) {
        return new Delay(route.settings().integer("regear-open-delay"));
    }

    private static Node returnToSite(HunterRoute route) {
        return new Guard(new Condition("away-from-regear-site", sensors -> route.regear().awayFromSite()),
            step(route, "RETURN_SITE", HunterRegearReturnTree.build(route))).stayWhile(new Condition("until-regear-site-reached", sensors -> true));
    }

    public static Node placementAttempt(HunterRoute route, String item, Node placement) {
        return HunterTreeKit.fallback("REGEAR_PLACE_" + item, placement,
            new Sequence("note-failed-" + item + "-placement",
                new Timeout(HunterTreeKit.regearTicks(route), new HunterNoteRegearPlacementFailure(route, item)),
                new Fail(FailureCode.REFUSED, item + " placement attempt failed")));
    }

    private static Node step(HunterRoute route, String label, Node branch) {
        return HunterTreeKit.fallback("REGEAR_" + label, branch, new Selector("hand-over-in-lava-or-note-step-failure",
            new Condition("in-lava-hands-over", Sensors::inLava), noteStepFailure(route, label)));
    }

    private static Node noteStepFailure(HunterRoute route, String label) {
        return new Sequence("recover-before-regear-step-failure", HunterRegearAirTree.recoverDrop(route),
            new HunterNoteRegearStepFailure(route, label));
    }

    private static Deferred placeShulkerOnce(HunterRoute route) {
        return new Deferred("place-shulker-once", () -> placementAttempt(route, "shulker", new Timeout(SHULKER_ATTEMPT_TICKS,
                        EquipmentTree.place(route.regear().supply().shulker(), route.world(), route.outputs()))));
    }

    private static Deferred convertSpareInLowBox(HunterRoute route) {
        return new Deferred("convert-spare-in-low-box", () -> new Timeout(HunterTreeKit.regearTicks(route),
                    new Sequence("clear-and-convert-spare-in-low-box", HunterBoxTree.clearInterior(route), convertOneSpareChest(route))));
    }

    private static Sequence closeAndRecoverShulker(HunterRoute route) {
        return new Sequence("close-and-recover-shulker",
                ContainerTree.close(route.outputs()), new Deferred("recover-shulker", () -> recoverShulker(route)));
    }

    private static Sequence waitAndTakeSupplies(HunterRoute route) {
        return new Sequence("wait-and-take-supplies", openDelay(route),
                new Deferred("take-supplies", () -> HunterTakeSuppliesTree.build(route)));
    }

    private static Sequence closeAndPlaceShulker(HunterRoute route) {
        return new Sequence("close-and-place-shulker",
                ContainerTree.close(route.outputs()), new Deferred("place-shulker", () -> placeShulker(route)));
    }

    private static Sequence chooseAndTakeSupplyShulker(HunterRoute route, HunterRegear regear) {
        return new Sequence("choose-and-take-supply-shulker",
                openDelay(route), new HunterChooseSupplyShulker(route), new Selector("take-chosen-supply-shulker",
                    new Condition("no-supply-shulker", sensors -> regear.supply().none()), takeShulkerOut(route)));
    }

    private static Selector placeOrSkipSupplyShulker(HunterRoute route) {
        return new Selector("place-or-skip-supply-shulker",
                new Retry(SHULKER_ATTEMPTS, 0, new Sequence("delay-and-place-shulker", placeDelay(route),
                    placeShulkerOnce(route))),
                new HunterFailShulkerPlacement(route));
    }

    private static Sequence chooseSiteClearAndPlaceServiceChest(HunterRoute route) {
        return new Sequence("choose-site-clear-and-place-service-chest", new HunterChooseRegearSite(route), HunterBoxTree.clearInterior(route),
                HunterBoxTree.recenter(route, HunterBoxTree.RECENTER_WITHIN),
                new Retry(SERVICE_CHEST_ATTEMPTS, 0, new Sequence("delay-and-place-service-chest", placeDelay(route),
                    HunterConsumedChestTree.place(route, route.regear().service()))));
    }
}
