package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;

public final class HunterPortalExitTree {
    private HunterPortalExitTree() {}

    public static boolean knownBoxNearPortal(HunterRoute route) {
        var box = route.regear().box();
        return refuseKnown(route.regear().done(), box.known(), box.known() && HunterChooseBox.nearPortal(route.world(), box.center()));
    }

    static boolean refuseKnown(boolean done, boolean known, boolean boxNearPortal) {
        return !done && known && boxNearPortal;
    }

    public static Guard knownBoxGate(BooleanSupplier enter, BooleanSupplier stay, Node body) {
        return new Guard(new Condition("known-box-near-portal", sensors -> enter.getAsBoolean()), body)
            .stayWhile(new Condition("box-still-known", sensors -> stay.getAsBoolean()));
    }

    public static Guard contactGate(HunterRegearPortalExit exit, BooleanSupplier contact, Node body) {
        return new Guard(new Condition("portal-contact", sensors -> contact.getAsBoolean()), body)
            .stayWhile(new Condition("contact-or-exit-walking", sensors -> contact.getAsBoolean() || exit.walking()));
    }

    public static Node refuseKnownBox(HunterRoute route) {
        return new InventoryMilestone("refuse-known-box-near-a-portal", ctx -> {
            if (route.regear().box().forgetReason() != null) return;
            route.runtime().log("REGEAR_BOX_REFUSED reason=portal-near source=known radius=" + HunterChooseBox.PORTAL_CLEARANCE);
            route.regear().box().requestForget("portal-near");
        });
    }

    public static Node build(HunterRoute route) {
        HunterRegearPortalExit exit = route.regear().portalExit();
        return new Deferred("step-out-of-the-portal-before-regear", () -> {
            BlockPos to = exit.mayTry() ? target(route) : null;
            Node forgetBox = route.regear().box().known() ? HunterBoxTree.forgetInPlace(route, "portal-contact", "exit-failed") : new Succeed();
            if (to == null) return failure(exit, route.runtime()::log, exit.mayTry() ? "no-tenable-cell" : "exits-exhausted", forgetBox);
            exit.noteAttempt();
            if (!route.regear().touchingPortal()) exit.noteSiteWalk();
            exit.beginWalk();
            route.runtime().log("REGEAR_PORTAL_EXIT_WALK attempt=" + exit.attempts() + "/" + HunterRegearPortalExit.MAX_EXITS + " from=" + route.world().feet().toShortString() + " to=" + to.toShortString());
            return new HunterExitWalkScope(exit, new Selector("walk-out-or-give-up",
                new Sequence("walk-out-of-the-portal", new Timeout(HunterRegearPortalExit.EXIT_TICKS, GroundTravel.withoutBreaking(to, route.baritone(), route.outputs())),
                    new InventoryMilestone("note-portal-exit-walked", ctx -> {
                        exit.endWalk();
                        route.runtime().log("REGEAR_PORTAL_EXIT result=walked attempt=" + exit.attempts() + " stillInContact=" + route.regear().touchingPortal());
                    })),
                failure(exit, route.runtime()::log, "walk-failed", forgetBox)));
        });
    }

    static Node failure(HunterRegearPortalExit exit, Consumer<String> log, String reason) {
        return failure(exit, log, reason, new Succeed());
    }

    static Node failure(HunterRegearPortalExit exit, Consumer<String> log, String reason, Node forgetBox) {
        return new Sequence("give-up-regear-in-the-portal",
            new InventoryMilestone("note-portal-exit-failed", ctx -> {
                exit.giveUp();
                log.accept("REGEAR_PORTAL_EXIT result=failed reason=" + reason + " regear=fail-now");
            }),
            forgetBox,
            new Fail(FailureCode.UNREACHABLE, "regear touches a portal and no exit worked: " + reason));
    }

    private static BlockPos target(HunterRoute route) {
        WorldReader world = route.world();
        return HunterRegearPortalExit.target(world.feet(), cell -> tenable(world, cell),
            ground -> HunterChooseBox.firstClear(ground, route.regear().rejectedBoxes()::contains, pos -> HunterChooseBox.nearPortal(world, pos),
                pos -> HunterRegearBox.fits(world, pos), () -> { }) != null);
    }

    private static boolean tenable(WorldReader world, BlockPos cell) {
        if (!world.inBounds(cell.up()) || !world.loaded(cell) || !world.loaded(cell.up()) || !world.loaded(cell.down())) return false;
        if (!world.state(cell).isAir() || !world.state(cell.up()).isAir()) return false;
        if (!world.state(cell.down()).isSolidBlock(world.client().world, cell.down())) return false;
        BlockPos below = cell.down();
        for (BlockPos near : new BlockPos[] {below, below.north(), below.south(), below.east(), below.west()}) {
            if (world.loaded(near) && world.state(near).isOf(Blocks.MAGMA_BLOCK)) return false;
        }
        return !HunterRegearBox.lavaNear(world, cell, 0, 1);
    }
}
