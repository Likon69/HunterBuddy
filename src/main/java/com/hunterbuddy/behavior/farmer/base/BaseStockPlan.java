package com.hunterbuddy.behavior.farmer.base;

import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.farmer.profile.FarmerCatalog;
import com.hunterbuddy.behavior.farmer.profile.FarmerProfile;
import com.hunterbuddy.behavior.farmer.profile.FarmerStepConfig;
import com.hunterbuddy.behavior.farmer.zones.FarmerZone;
import com.hunterbuddy.behavior.farmer.logistics.LogisticsRoles;
import com.hunterbuddy.util.Rockets;
import java.util.List;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import com.hunterbuddy.behavior.mc.flight.FlightBudget;
import com.hunterbuddy.behavior.mc.flight.FlightPerformance;
import com.hunterbuddy.behavior.farmer.logistics.LogisticsInventory;
import com.hunterbuddy.behavior.mc.inventory.ShulkerSignature;

public final class BaseStockPlan {
    private BaseStockPlan() {}

    public static void measure(TickContext ctx, BaseVisitContext visit) {
        FlightPerformance performance = FlightPerformance.load(ctx);
        FarmerZone zone = visit.logistics.facts.activeZone();
        BlockPos departure = visit.position(visit.facts.departure);
        double x = departure.getX();
        double z = departure.getZ();
        if (!zone.contains(x + 0.5, z + 0.5)) {
            x = zone.corners().stream().mapToInt(BlockPos::getX).average().orElseThrow();
            z = zone.corners().stream().mapToInt(BlockPos::getZ).average().orElseThrow();
        }
        BlockPos base = visit.position(visit.facts.delivery);
        double distance = Math.hypot(x - base.getX(), z - base.getZ());
        for (BlockPos corner : zone.corners()) {
            distance = Math.max(distance, Math.hypot(corner.getX() - base.getX(), corner.getZ() - base.getZ()));
        }
        if (distance > visit.settings.flightRadius()) {
            throw new IllegalStateException("zone outside configured flight radius");
        }
        FlightBudget budget = new FlightBudget(performance, visit.logistics.outputs.flight().minimumRockets());
        visit.facts.rocketBudget = budget.departureRockets(distance);
        visit.facts.wearBudget = budget.departureWear(distance);
        visit.logistics.requiredFlightWear = visit.facts.wearBudget;
        visit.save(ctx, "measured budget: " + visit.facts.rocketBudget + " rockets and " + visit.facts.wearBudget + " durability");
    }

    public static void empties(TickContext ctx, BaseVisitContext visit) {
        FarmerProfile profile = visit.logistics.profile;
        long remaining = Math.max(0, visit.facts.target - visit.logistics.mission.delivered(ctx, visit.facts.step));
        if (remaining == 0) {
            FarmerStepConfig next = visit.settings.steps().stream().filter(FarmerStepConfig::enabled)
                .filter(step -> step.index() > visit.facts.step + 1).findFirst().orElse(null);
            if (next != null) {
                profile = FarmerCatalog.load().profile(next.profile()).orElseThrow();
                remaining = Math.max(0, next.shulkerTarget() - visit.logistics.mission.delivered(ctx, next.index() - 1));
            }
        }
        List<ItemStack> contents = visit.enderContents();
        int partials = 0;
        int other = 0;
        for (int i = 0; i < contents.size(); i++) {
            ItemStack stack = contents.get(i);
            if (stack.isEmpty() || visit.roleSlot(i, LogisticsRoles.RESERVE) || visit.roleSlot(i, LogisticsRoles.MISCELLANEOUS)) continue;
            if (Rockets.isPlain(stack)) continue;
            if (ShulkerSignature.isShulker(stack)) {
                ShulkerSignature signature = ShulkerSignature.of(stack, visit.logistics.world);
                if (LogisticsInventory.pure(signature, profile)) {
                    if (!signature.empty()) partials++;
                    continue;
                }
            }
            other++;
        }
        remaining = Math.max(0, remaining - partials);
        long rocketSlots = contents.stream().filter(Rockets::isPlain).count();
        int capacity = Math.max(0, 27 - 2 - (int) rocketSlots - partials - other);
        visit.facts.emptyTarget = (int) Math.min(remaining, capacity);
        visit.save(ctx, "ender chest plan: " + visit.facts.emptyTarget + " useful empties, reserve, miscellaneous and fuel");
    }
}
