package com.hunterbuddy.behavior.hunter.flight.recovery;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirDropTree;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirEquipment;
import com.hunterbuddy.behavior.hunter.flight.lava.HunterLavaFallTree;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.nodes.flight.FlightScope;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.timing.WaitUntil;
import com.hunterbuddy.behavior.trees.flight.FlyToTree;
import net.minecraft.world.item.Items;

public final class HunterRecoveryLanding {
    private HunterRecoveryLanding() {}

    public static Node build(HunterRoute route) {
        FlightPlan plan = HunterTreeKit.flightPlan(route, route.player()::feet);
        plan.pilot().useEquipmentJournal(route.journal());
        return FlightScope.unmeasured(plan, FlyToTree.land(plan));
    }

    public static Node restoreGlideOrCatch(HunterRoute route) {
        return new Selector("airborne-rescue",
            new Sequence("regain-the-glide", new Condition("elytra-available", sensors -> elytraAvailable(route)),
                new Selector("elytra-worn-or-equipped", new Condition("elytra-worn", sensors -> route.world().elytraEquipped()),
                    HunterAirDropTree.equipElytra(route, route.regear().drop(), "airborne-rescue")),
                HunterAirDropTree.redeployGlide(route), new Condition("glide-regained", Sensors::gliding)),
            new Sequence("rescue-with-obsidian", new Condition("obsidian-available", sensors -> obsidianAvailable(route)),
                HunterLavaFallTree.blockUnderFall(route)),
            new Sequence("nothing-to-catch-the-fall",
                new InventoryMilestone("log-airborne-rescue-none", ctx -> route.runtime().log("AIRBORNE_RESCUE_NONE elytra=" + elytraAvailable(route)
                    + " obsidian=" + obsidianAvailable(route))),
                new WaitUntil(new Condition("supported", sensors -> !HunterAirborneDanger.unsupported(sensors)), Integer.MAX_VALUE)));
    }

    private static boolean elytraAvailable(HunterRoute route) {
        return route.world().elytraEquipped() || HunterAirEquipment.ELYTRA.owned(route.world());
    }

    private static boolean obsidianAvailable(HunterRoute route) {
        return route.world().countMatching(stack -> stack.is(Items.OBSIDIAN)) > 0;
    }
}
