package com.hunterbuddy.behavior.hunter.regear.session;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterFlightRecovery;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMovement;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.mc.inventory.InventoryBridge;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.util.GliderSwap;
import com.hunterbuddy.util.Rockets;
import net.minecraft.entity.EquipmentSlot;

public final class HunterRegearTriggers {
    private static final long INVENTORY_FULL_LOG_TICKS = 60 * 20L;

    private final HunterMovement movement;
    private final HunterFlightRecovery flightRecovery;
    private final HunterRouteSession session;
    private final WorldReader world;
    private final InventoryBridge inventory;
    private final HunterRunState runState;
    private final HunterRouteRuntime runtime;
    private long inventoryFullLoggedAt = Long.MIN_VALUE / 2;

    HunterRegearTriggers(HunterMovement movement, HunterFlightRecovery flightRecovery, HunterRouteSession session, WorldReader world,
                         HunterRunState runState, HunterRouteRuntime runtime, InventoryBridge inventory) {
        this.movement = movement;
        this.flightRecovery = flightRecovery;
        this.session = session;
        this.world = world;
        this.inventory = inventory;
        this.runState = runState;
        this.runtime = runtime;
    }

    boolean flightReserveReached() {
        return movement.flightPlan() != null && movement.flightPlan().budget() != null
            && (movement.flightPlan().world().countMatching(Rockets::isPlain) < movement.flightPlan().budget().tripRockets(1, 0, false)
                || movement.flightPlan().totalDurability() <= movement.flightPlan().returnWear() + 16);
    }

    public int chestplatesHeld() { return Math.max(world.countMatching(GliderSwap::isChestPiece), inventory.confirmedTotal(GliderSwap::isChestPiece)); }

    public boolean noChestplate() {
        return !GliderSwap.isChestPiece(world.client().player.getEquippedStack(EquipmentSlot.CHEST)) && chestplatesHeld() == 0;
    }

    public boolean flightBudgetShort() { return flightRecovery.flightFailureCode() == FailureCode.BUDGET; }

    public boolean noFreeInventorySlot() { return new InventoryLayout(world).freeSlot() < 0; }

    public void noteInventoryFull() {
        if (runState.clockTick() - inventoryFullLoggedAt < INVENTORY_FULL_LOG_TICKS || !noFreeInventorySlot()) return;
        inventoryFullLoggedAt = runState.clockTick();
        runtime.log("INVENTORY_FULL");
    }

    public boolean glidingWithoutChestplate() { return !session.stateRestored() && world.client().player.isGliding() && noChestplate(); }
}
