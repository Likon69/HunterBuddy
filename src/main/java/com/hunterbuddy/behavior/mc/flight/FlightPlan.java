package com.hunterbuddy.behavior.mc.flight;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.util.GliderSwap;
import com.hunterbuddy.util.Rockets;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.mc.navigation.BaritoneSnapshot;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.mc.world.WorldReader;

public final class FlightPlan {
    public static final int DEFAULT_FLIGHT_ITEM_SLOT = 8;
    public static final int MIN_GLIDER_REMAINING = 16;
    public static final Key<String> LAST_FAILURE = new Key<>("flight-last-failure", String.class, Scope.WORLD, true);
    private final WorldReader world;
    private final BaritoneBridge baritone;
    private final Outputs outputs;
    private final Supplier<BlockPos> destinationSource;
    private final Supplier<BlockPos> homeSource;
    private final FlightCourse course;
    private final FlightPilotSettings pilot = new FlightPilotSettings();
    private final FlightAttempts attempts = new FlightAttempts();
    private FlightPerformance performance;
    private FlightBudget budget;
    private int flightItemSlot = DEFAULT_FLIGHT_ITEM_SLOT;
    private boolean hotbarFirst;
    private boolean freeSlotRequired = true;

    public FlightPlan(Supplier<BlockPos> destination, Supplier<BlockPos> home, boolean returning,
                      WorldReader world, BaritoneBridge baritone, Outputs outputs) {
        destinationSource = destination;
        homeSource = home;
        course = new FlightCourse(returning);
        this.world = world;
        this.baritone = baritone;
        this.outputs = outputs;
    }

    public WorldReader world() { return world; }
    public BaritoneBridge baritone() { return baritone; }
    public Outputs outputs() { return outputs; }
    public FlightCourse course() { return course; }
    public FlightPilotSettings pilot() { return pilot; }
    public FlightAttempts attempts() { return attempts; }
    public FlightPerformance performance() { return performance; }
    public FlightBudget budget() { return budget; }

    public void beginAttempt(TickContext ctx) {
        course.restartProgress(ctx);
    }

    public void rejectLanding() {
        if (course.landing() != null) attempts.noteFailedLanding(course.landing());
        course.clearLanding();
    }

    public void initialize(TickContext ctx) {
        course.initialize(destinationSource, homeSource, world);
        FlightKnowledge knowledge = outputs.flight().knowledge(ctx);
        if (!knowledge.biomeBounded()) knowledge.biomeBounds(course.home(), 3000);
        performance = FlightPerformance.load(ctx);
        budget = new FlightBudget(performance, outputs.flight().minimumRockets());
        course.clearLanding();
        attempts.resetSites();
        course.prepareCruise(ctx, world, pilot.minimumCruiseY());
        if (!world.client().level.getWorldBorder().isWithinBounds(course.destination())) {
            throw new OperationFailure(FailureCode.REFUSED, "flight destination outside world border");
        }
        if (atDestination()) return;
        if (world.countMatching(GliderSwap::isGlider) == 0 || bestGlider().isEmpty()) {
            throw new OperationFailure(FailureCode.MISSING_ITEM, "elytra missing for flight");
        }
        if (!GliderSwap.isChestPiece(world.client().player.getItemBySlot(EquipmentSlot.CHEST))
            && world.countMatching(GliderSwap::isChestPiece) == 0) {
            throw new OperationFailure(FailureCode.MISSING_ITEM, "chestplate missing for landing");
        }
        if (freeSlotRequired && !course.returning() && new InventoryLayout(world).freeSlot() < 0) {
            throw new OperationFailure(FailureCode.MISSING_ITEM, "flight needs a free inventory slot; nothing will be discarded");
        }
    }

    public double distance(BlockPos point) {
        return Math.hypot(point.getX() + 0.5 - world.client().player.getX(), point.getZ() + 0.5 - world.client().player.getZ());
    }

    public void beginReturn(TickContext ctx) {
        course.beginReturn(this, ctx);
    }

    public int rocketReserve() {
        return course.returning() ? 0 : budget.reserve(0);
    }

    public void flightItemSlot(int slot) {
        flightItemSlot = slot;
        hotbarFirst = true;
    }

    public void allowFullInventory() { freeSlotRequired = false; }

    public int flightItemSlot() { return flightItemSlot; }
    public boolean hotbarFirst() { return hotbarFirst; }

    public GliderChoice gliderChoice() {
        var player = world.client().player;
        int[] remaining = new int[player.getInventory().getContainerSize()];
        for (int i = 0; i < remaining.length; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            remaining[i] = GliderSwap.isGlider(stack) && stack.getCount() == 1 ? remaining(stack) : 0;
        }
        ItemStack worn = player.getItemBySlot(EquipmentSlot.CHEST);
        return GliderChoice.choose(remaining, GliderSwap.isGlider(worn) ? remaining(worn) : 0, renewalThreshold());
    }

    public ItemStack bestGlider() {
        ItemStack best = ItemStack.EMPTY;
        for (int i = 0; i < world.client().player.getInventory().getContainerSize(); i++) {
            ItemStack stack = world.client().player.getInventory().getItem(i);
            if (GliderSwap.isGlider(stack) && stack.getCount() == 1 && remaining(stack) > MIN_GLIDER_REMAINING
                && (best.isEmpty() || remaining(stack) > remaining(best))) best = stack.copy();
        }
        return best;
    }

    public boolean renewalNeeded() {
        ItemStack worn = world.client().player.getItemBySlot(EquipmentSlot.CHEST);
        return renewalNeeded(GliderSwap.isGlider(worn) ? remaining(worn) : 0, renewalThreshold(), remaining(bestGlider()));
    }

    public static boolean renewalNeeded(int wornRemaining, int threshold, int bestRemaining) {
        return wornRemaining <= MIN_GLIDER_REMAINING || wornRemaining < threshold && bestRemaining >= threshold;
    }

    public int renewalThreshold() {
        return Math.max(64, returnWear());
    }

    public int totalDurability() {
        return totalDurability(world);
    }

    public static int totalDurability(WorldReader world) {
        int total = 0;
        for (int i = 0; i < world.client().player.getInventory().getContainerSize(); i++) {
            ItemStack stack = world.client().player.getInventory().getItem(i);
            if (GliderSwap.isGlider(stack) && stack.getCount() == 1) total += usableDurability(stack);
        }
        return total;
    }

    public int returnWear() {
        return budget.returnWear(0);
    }

    public boolean nearDestination() {
        return !course.cruiseThrough() && distance(course.destination()) <= 96 && world.loaded(course.destination());
    }

    public boolean atDestination() {
        return !course.cruiseThrough() && world.client().player.onGround() && distance(course.destination()) <= 12
            && FlightTerrain.landing(world.feet(), world);
    }

    public boolean maintenanceNeeded() {
        return equipmentNeeded() || !world.client().player.isFallFlying();
    }

    public boolean equipmentNeeded() {
        return renewalNeeded() || world.findSlot(Rockets::isPlain) < 0;
    }

    public boolean nativeMovement() {
        BaritoneSnapshot nativeState = baritone.capture();
        return nativeState.inControl() || nativeState.pathing() || nativeState.calcInProgress();
    }

    public static int usableDurability(ItemStack stack) {
        return Math.max(0, remaining(stack) - 16);
    }

    public static int remaining(ItemStack stack) {
        return stack.isEmpty() ? 0 : stack.isDamageableItem() ? Math.max(0, stack.getMaxDamage() - stack.getDamageValue() - 1) : 100000;
    }

    public double speed(Sensors sensors) {
        return Math.hypot(sensors.velocityX(), sensors.velocityZ());
    }
}
