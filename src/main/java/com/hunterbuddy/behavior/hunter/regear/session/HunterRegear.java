package com.hunterbuddy.behavior.hunter.regear.session;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterJournal;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.mc.inventory.EquipmentJournal;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingHold;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterFlightRecovery;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMovement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalMaterials;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropFlight;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterRegearChest;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterRegearNeeds;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterSupplyKind;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterSupplyNeed;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearBox;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.mc.inventory.InventoryTransaction;
import com.hunterbuddy.behavior.mc.inventory.TemporaryEquipment;
import com.hunterbuddy.util.GliderSwap;
import com.hunterbuddy.util.Rockets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.math.BlockPos;

public final class HunterRegear {
    private final HunterMovement movement;
    private final HunterFlightRecovery flightRecovery;
    private final HunterBranchRun branch;
    private final HunterCrossingHold hold;
    private final HunterRouteSession session;
    private final HunterNavigation navigation;
    private final HunterRunState runState;
    private final HunterPlayerView player;
    private final WorldReader world;
    private final Outputs outputs;
    private final EquipmentJournal journal;
    private final HunterSettings settings;
    private final HunterRouteRuntime runtime;

    private boolean regearRequested;

    public static final int PLATFORM_ATTEMPTS = 2;
    private static final int STEP_ATTEMPTS = 3;
    private static final int MAX_FORGOTTEN_BOXES = 3;
    public static final int MAX_SHULKER_RETURNS = 3;
    private static final int BOX_MISSED_TICKS = 100;
    private static final String BOX_SHORTAGE = "not enough obsidian for the box";
    private static final String JOURNAL = "regear";
    private static final String SHULKER = "regear-shulker";
    private static final long INVENTORY_FULL_LOG_TICKS = 60 * 20L;
    private long inventoryFullLoggedAt = Long.MIN_VALUE / 2;
    private final HunterRegearNeeds needs;
    private final HunterRegearApproach approach;
    private final HunterRegearChest service = new HunterRegearChest("service");
    private final HunterRegearChest spare = new HunterRegearChest("spare");
    private final HunterRegearBox box = new HunterRegearBox();
    private TemporaryEquipment shulker;
    private BlockPos shulkerPos;
    private String impossible;
    private String shortage;
    private String failure;
    private String requestReason;
    private String dimension;
    private long now;
    private long retryAt;
    private int failures;


    private int shulkerReturns;
    private final HunterRegearRounds roundsState = new HunterRegearRounds();
    private final HunterRegearRecovery recovery = new HunterRegearRecovery();

    private final Set<BlockPos> rejectedBoxes = new HashSet<>();

    private final Map<String, Integer> stepFailures = new HashMap<>();
    private final Map<String, Integer> placementFailures = new HashMap<>();
    private boolean spareConversionClosed;
    private boolean started;
    private boolean done;
    private boolean suppliesTaken;
    private boolean stored;
    private boolean toolHeld;
    private boolean obsidianExhausted;
    private boolean elytrasExhausted;


    public static boolean obsidianPickaxe(ItemStack stack) {
        return !stack.isEmpty() && stack.isIn(ItemTags.PICKAXES) && stack.isSuitableFor(Blocks.OBSIDIAN.getDefaultState())
            && stack.getMaxDamage() - stack.getDamage() > 10;
    }

    public static boolean breakPickaxe(ItemStack stack) {
        return !stack.isEmpty() && stack.isIn(ItemTags.PICKAXES) && stack.getMaxDamage() - stack.getDamage() > 10
            && !InventoryLayout.silkPickaxe(stack) && stack.isSuitableFor(Blocks.ENDER_CHEST.getDefaultState());
    }

    public boolean wanted() { return regearRequested || needs.triggered() || flightReserveReached(); }
    public boolean needed() { return box.known() || (paused() ? standing() : wanted() || cleanupNeeded()); }
    boolean paused() { return now < retryAt; }
    boolean standing() { return started && !done && (service.placed() || spare.placed()) || spareConversionClosed && spare.placed() || shulkerStanding(); }
    public boolean finished() { return (done || failure != null) && !box.known(); }
    boolean exitDue() { return (done || failure != null) && box.known() && !standing(); }
    boolean recoverDue() { return (done || failure != null) && box.known() && standing(); }
    public boolean boxMissed() { return box.forgetReason() != null || recovery.offFloorTicks() >= BOX_MISSED_TICKS; }
    boolean boxUncentered() { return box.known() && !box.built() && !box.centered(); }
    public boolean done() { return done; }
    boolean spareChestAvailable() { return needs.enderChests() > needs.enderChestFloor(); }
    boolean impossible() { return impossibleReason() != null; }
    boolean suppliesTaken() { return suppliesTaken || hasShortage() && shulker != null; }
    boolean noSupplyShulker() { return shulker == null && (hasShortage() || stored); }
    boolean hasShortage() { return shortage != null; }
    boolean nextRoundDue() { return stored && !hasShortage() && !roundsState.roundsDone(); }
    boolean shulkerStored() { return stored || noSupplyShulker(); }
    boolean shulkerRecovered() { return shulker != null && shulker.pickedUpConfirmed(); }
    boolean serviceChestBroken() { return service.broken(world); }
    boolean serviceChestPlaced() { return service.placed() && service.present(world); }
    boolean serviceChestOpen() { return service.pos() != null && outputs.inventory().at(service.pos()); }
    boolean shulkerOpen() { return shulker != null && outputs.inventory().at(shulker.pos()); }
    public boolean cleanupNeeded() { return standing(); }
    public boolean boxKnown() { return box.known(); }
    boolean boxBuilt() { return box.known() && box.built(); }
    boolean boxShort() { return box.known() && !box.built() && world.count(Items.OBSIDIAN) < box.missing(world); }
    public boolean platformAttemptsLeft() { return recovery.platformFailures() < PLATFORM_ATTEMPTS; }
    public boolean returnAttemptsLeft() { return recovery.returnFailures() < settings.integer("regear-return-attempts"); }

    public boolean landedOnSite() {
        var player = world.client().player;
        return player.isOnGround() && (box.known() ? box.onFloor(player.getBlockPos(), true) : !awayFromSite());
    }

    public BlockPos site() { return service.pos() == null ? shulkerPos : service.pos(); }
    public boolean inCurrentDimension() { return dimension != null && dimension.equals(world.identity().dimensionKey()); }

    public boolean shulkerStanding() {
        return shulker != null && (shulker.tracked() || shulker.placementRequested() && shulkerBlockPresent());
    }

    boolean shulkerPlaced() { return shulkerStanding() && shulkerBlockPresent(); }

    public boolean shulkerBlockPresent() {
        return world.loaded(shulker.pos()) && shulker.signature().matchesBlock(world.state(shulker.pos()));
    }

    public boolean shulkerInInventory() {
        return shulker != null && world.countMatching(shulker.signature()::matches) > 0;
    }

    boolean breakPickaxeAvailable() { return world.countMatching(HunterRegear::breakPickaxe) > 0; }

    private boolean lowBoxCase() {
        if (needs.enderChests() <= needs.enderChestFloor() + 1 || !breakPickaxeAvailable()) return false;
        List<HunterSupplyNeed> triggers = needs.triggers();
        return boxShort() || !flightReserveReached() && triggers.size() == 1 && triggers.getFirst().kind() == HunterSupplyKind.OBSIDIAN;
    }

    private void chooseBoxShape() {
        if (box.known() && !box.low() && !box.built() && !box.wallsStarted() && lowBoxCase()) box.lowerRoof();
    }

    boolean lowBoxConversionDue() {
        return boxBuilt() && box.low() && !spareConversionClosed && !hasShortage() && (spare.running()
            || world.count(Items.OBSIDIAN) < needs.obsidianTarget()
                && needs.enderChests() > needs.enderChestFloor() + 1 && breakPickaxeAvailable());
    }

    boolean spareConversionDue() {
        return !spareConversionClosed && !hasShortage() && (spare.running() || (service.confirmed() && settings.autopilot()
            && world.count(Items.OBSIDIAN) < needs.obsidianTarget()
            && needs.enderChests() > needs.enderChestFloor() + 1 && breakPickaxeAvailable()));
    }

    String impossibleReason() {
        if (impossible != null) return impossible;
        if (boxShort()) return BOX_SHORTAGE;
        if (boxBuilt() && box.low()) return null;
        if (service.placed() || service.present(world)) return null;
        if (!spareChestAvailable()) return "no spare ender chest";
        if (!breakPickaxeAvailable()) return "no pickaxe without silk touch";
        if (world.client().player.isGliding() && noChestplate()) return "no chestplate";
        int free = needs.freeSlots();
        int obsidian = world.count(Items.OBSIDIAN);
        int needed = HunterRegearNeeds.reservedSlots(obsidian) + (box.known() ? 0 : 1);
        if (free < needed) return HunterRegearNeeds.inventoryFull(free, obsidian);
        return null;
    }

    public String step() {
        if (failure != null) return "failed " + failures + ": " + failure;
        if (!started) return regearRequested ? "requested" : "idle";
        if (done) return "done";
        if (awayFromSite()) return "RETURN_SITE";
        if (impossible()) return "EXHAUSTED: " + impossibleReason();
        if (lowBoxConversionDue() || spareConversionDue()) return "SPARE";
        if (boxBuilt() && box.low()) return "DONE";
        if (serviceChestBroken()) return "COLLECT";
        if (nextRoundDue()) return "NEXT_ROUND";
        if (shulkerStored()) return "BREAK";
        if (shulkerRecovered()) return "STORE";
        if (suppliesTaken()) return "RECOVER";
        if (shulkerOpen()) return "TAKE";
        if (shulkerPlaced()) return "OPEN_SHULKER";
        if (shulkerInInventory()) return "PLACE_SHULKER";
        if (serviceChestOpen()) return "TAKE_SHULKER";
        if (serviceChestPlaced()) return "OPEN_SERVICE";
        if (boxBuilt()) return "PLACE_SERVICE";
        if (!box.known()) return "BOX_SITE";
        return box.centered() ? "BUILD_BOX" : "CENTER_BOX";
    }

    void begin() {
        if (done && box.known()) return;
        if (done) clearProgress();
        stepFailures.clear();
        placementFailures.clear();
        spareConversionClosed = false;
        dimension = world.identity().dimensionKey();
        done = false;
        failure = null;
        impossible = null;
        recovery.resetApproach();
        approach.clear();
        recovery.noteBoxEstablished();
        shulkerReturns = 0;
        rejectedBoxes.clear();
        started = true;
        runtime.log("REGEAR_START needs=" + needs.triggerSummary() + " requested=" + (regearRequested ? Objects.toString(requestReason,
            "unknown") : "none") + branch.operationPosition());
    }

    public void tick(long tick, Sensors sensors) {
        now = tick;
        chooseBoxShape();
        recovery.observeFloor(box, sensors);
    }

    public void forgetMissedBox(TickContext ctx) {
        String reason = box.forgetReason();
        if (reason == null) {
            recovery.notePlatformFailure();
            reason = "off the box floor for " + BOX_MISSED_TICKS + " ticks";
        }
        recovery.noteBoxForgotten();
        runtime.log("REGEAR_BOX_FORGOTTEN center=" + (box.known() ? box.center().toShortString() : "none") + " forgotten=" + recovery.forgottenBoxes()
            + "/" + MAX_FORGOTTEN_BOXES + " platformFailures=" + recovery.platformFailures() + " reason=" + reason);
        if (box.known()) rejectedBoxes.add(box.center());
        box.release(outputs.mining());
        box.clear();
        recovery.noteFloorReset();
        save(ctx, "box-missed");
        if (recovery.forgottenBoxes() >= MAX_FORGOTTEN_BOXES) fail(ctx, "box forgotten " + recovery.forgottenBoxes() + " times in a row, last: " + reason);
    }

    public void complete(TickContext ctx) {
        HunterJournal.get().tally().regear();
        done = true;
        failures = 0;
        regearRequested = false;
        hold.regearDone();
        obsidianExhausted = world.count(Items.OBSIDIAN) < needs.obsidianTarget();
        elytrasExhausted = needs.elytraCount() < needs.elytraTarget();
        if (hold.crossingRefused()) {
            String refusal = HunterPortalMaterials.refusal(player, settings);
            hold.noteCrossingRefused(refusal != null);
            hold.noteCrossingRefusal(refusal);
        }
        runtime.log("REGEAR_DONE obsidian=" + world.count(Items.OBSIDIAN) + " enderChests=" + needs.enderChests());
        save(ctx, "done");
    }

    public void stepFailed(TickContext ctx, String label) {
        String reason = runState.failure(ctx);
        int attempt = stepFailures.merge(label, 1, Integer::sum);
        if (boxBuilt() && attempt < STEP_ATTEMPTS) {
            runtime.log("REGEAR_STEP_RETRY step=" + label + " attempt=" + attempt + "/" + STEP_ATTEMPTS + " reason=" + reason);
            return;
        }
        runState.noteFailure(ctx, "REGEAR_STEP");
        if (boxBuilt() && label.equals("SPARE")) {
            spareConversionClosed = true;
            spare.endConversion();
            return;
        }
        fail(ctx, reason);
    }

    public int placementFailed(String item) { return placementFailures.merge(item, 1, Integer::sum); }

    void fail(TickContext ctx, String reason) {
        releaseTool();
        if (done || impossible != null || failure != null) return;
        failure = reason;
        failures++;
        retryAt = ctx.tick() + settings.integer("regear-retry-seconds") * 20L;
        runtime.log("REGEAR_FAILED count=" + failures + " reason=" + reason);
        if (!standing()) forgetSite();
        save(ctx, "failed");
    }

    public void forgetItems(TickContext ctx) {
        service.clear();
        spare.clear();
        shulker = null;
        shulkerPos = null;
        suppliesTaken = false;
        stored = false;
        shortage = null;
        save(ctx, "items-forgotten");
    }

    public void releaseBox(TickContext ctx) {
        releaseTool();
        box.release(outputs.mining());
        box.clear();
        save(ctx, "box-released");
    }

    public void request(TickContext ctx, String reason) {
        regearRequested = true;
        requestReason = reason;
        runtime.log("REGEAR_REQUESTED reason=" + reason);
        save(ctx, "requested");
    }

    public void refreshSupplies(TickContext ctx) {
        if (obsidianExhausted && world.count(Items.OBSIDIAN) >= needs.obsidianTarget()) {
            obsidianExhausted = false;
            save(ctx, "obsidian-restored");
        }
        if (elytrasExhausted && needs.elytraCount() >= needs.elytraTarget()) {
            elytrasExhausted = false;
            save(ctx, "elytras-restored");
        }
        if (hold.crossingRefused() && HunterPortalMaterials.refusal(player, settings) == null) {
            hold.noteCrossingRefused(false);
            hold.noteCrossingRefusal(null);
        }
    }

    public void holdTool(BlockPos pos, int slot) {
        outputs.mining().trackTemporaryBlock(pos);
        outputs.mining().holdTool(pos, slot);
        toolHeld = true;
    }

    public void releaseTool() {
        if (!toolHeld) return;
        outputs.mining().releaseTool();
        toolHeld = false;
    }

    void noteShulkerTaken(TickContext ctx) {
        shulker.milestone(ctx, "transferred-from-ender-chest");
        save(ctx, "shulker-taken");
    }

    public void noteShulkerContents(TickContext ctx) {
        shulker.contents(ctx, outputs.inventory());
        save(ctx, "shulker-contents");
    }

    void noteStored(TickContext ctx) {
        stored = true;
        save(ctx, "shulker-stored");
    }

    InventoryTransaction takeShulkerTransaction() {
        requireShulker();
        return outputs.inventory().takeShulker(shulker.signature());
    }

    InventoryTransaction storeShulkerTransaction() {
        requireShulker();
        return outputs.inventory().storeShulker(shulker.signature());
    }

    public void save(TickContext ctx, String event) {
        journal.equipment(ctx, JOURNAL, json().toString());
        journal.milestone(ctx, "regear " + event);
    }

    public void restore(TickContext ctx, boolean resetRequested) {
        String saved = journal.equipment(ctx, JOURNAL);
        if (saved.isEmpty()) return;
        try {
            JsonObject state = JsonParser.parseString(saved).getAsJsonObject();
            dimension = state.get("dimension").getAsString();
            if (!inCurrentDimension()) {
                runtime.log("REGEAR_STATE_DROPPED reason=dimension changed");
                reset();
                return;
            }
            started = state.get("started").getAsBoolean();
            done = state.get("done").getAsBoolean();
            regearRequested = state.get("requested").getAsBoolean();
            if (regearRequested && !started && !needs.triggered()) {
                regearRequested = false;
                runtime.log("REGEAR_REQUEST_DROPPED reason=no minimum below its threshold");
            }
            suppliesTaken = state.get("suppliesTaken").getAsBoolean();
            stored = state.get("stored").getAsBoolean();
            roundsState.restore(state);
            requestReason = state.has("requestReason") ? state.get("requestReason").getAsString() : null;
            obsidianExhausted = state.has("obsidianExhausted") && state.get("obsidianExhausted").getAsBoolean();
            elytrasExhausted = state.has("elytrasExhausted") && state.get("elytrasExhausted").getAsBoolean();
            shortage = state.has("shortage") ? state.get("shortage").getAsString() : null;
            shulkerPos = state.has("shulkerPos") ? HunterRegearChest.position(state.getAsJsonObject("shulkerPos")) : null;
            service.read(state.getAsJsonObject("service"));
            spare.read(state.getAsJsonObject("spare"));
            box.read(state.has("box") ? state.getAsJsonObject("box") : null);
            if (state.get("shulkerChosen").getAsBoolean()) {
                shulker = new TemporaryEquipment(SHULKER, shulkerPos, false, world, journal);
                shulker.restore(ctx);
                shulker.signature();
            }
            if (started && !done && !standing()) {
                runtime.log("REGEAR_STATE_DROPPED reason=" + (needs.triggered() ? "restarting here" : "no minimum below its threshold"));
                reset();
                save(ctx, "reset");
                return;
            }
            if (resetRequested) {
                if (standing()) runtime.log("REGEAR_FORGOTTEN left=" + String.join(", ", standingItems()));
                reset();
                save(ctx, "reset");
                return;
            }
            runtime.log("REGEAR_STATE_RESTORED started=" + started + " done=" + done + " failures=" + failures
                + " service=" + (service.pos() == null ? "none" : service.pos().toShortString()) + " shulker=" + (shulker != null));
        } catch (RuntimeException ex) {
            runtime.log("REGEAR_STATE_UNREADABLE reason=" + ex.getMessage());
            reset();
        }
    }

    public boolean awayFromSite() {
        if (!cleanupNeeded()) return false;
        BlockPos feet = world.feet();
        return service.pos() != null && service.pos().getSquaredDistance(feet) > 1024
            || shulkerPos != null && shulkerPos.getSquaredDistance(feet) > 1024;
    }

    private void requireShulker() {
        if (shulker == null) throw new IllegalStateException("no supply shulker chosen");
    }

    private List<String> standingItems() {
        List<String> items = new ArrayList<>();
        if (service.placed() && service.pos() != null) items.add("ender-chest@" + service.pos().toShortString());
        if (spare.placed() && spare.pos() != null) items.add("ender-chest@" + spare.pos().toShortString());
        if (shulkerStanding()) items.add("shulker@" + shulker.pos().toShortString());
        return items;
    }

    private void forgetSite() {
        if (!box.built() && box.known()) box.requestForget("regear failed: " + failure);
        recovery.resetApproach();
        approach.clear();
        if (!service.placed()) service.clearPosition();
        if (shulker == null) shulkerPos = null;
    }

    private void clearProgress() {
        stepFailures.clear();
        placementFailures.clear();
        spareConversionClosed = false;
        dimension = null;
        service.clear();
        spare.clear();
        shulker = null;
        shulkerPos = null;
        box.clear();
        recovery.resetApproach();
        approach.clear();
        recovery.noteBoxEstablished();
        shulkerReturns = 0;
        roundsState.clear();
        rejectedBoxes.clear();
        shortage = null;
        suppliesTaken = false;
        stored = false;
        started = false;
    }

    private void reset() {
        clearProgress();
        done = false;
        failures = 0;
        failure = null;
        impossible = null;
        requestReason = null;
        hold.regearDone();
        regearRequested = false;
        obsidianExhausted = false;
        elytrasExhausted = false;
    }

    private JsonObject json() {
        JsonObject state = new JsonObject();
        state.addProperty("dimension", dimension == null ? world.identity().dimensionKey() : dimension);
        state.addProperty("started", started);
        state.addProperty("done", done);
        state.addProperty("requested", regearRequested);
        if (requestReason != null) state.addProperty("requestReason", requestReason);
        state.addProperty("suppliesTaken", suppliesTaken);
        state.addProperty("stored", stored);
        if (roundsState.roundKind() != null) state.addProperty("roundKind", roundsState.roundKind().name());
        state.addProperty("rounds", roundsState.rounds());
        state.addProperty("rocketRounds", roundsState.rocketRounds());
        state.addProperty("roundsDone", roundsState.roundsDone());
        state.addProperty("obsidianExhausted", obsidianExhausted);
        state.addProperty("elytrasExhausted", elytrasExhausted);
        if (shortage != null) state.addProperty("shortage", shortage);
        state.addProperty("shulkerChosen", shulker != null);
        if (shulkerPos != null) state.add("shulkerPos", HunterRegearChest.position(shulkerPos));
        state.add("service", service.json());
        state.add("spare", spare.json());
        state.add("box", box.json());
        return state;
    }

    boolean flightReserveReached() {
        return movement.flightPlan() != null && movement.flightPlan().budget() != null
            && (movement.flightPlan().world().countMatching(Rockets::isPlain) < movement.flightPlan().budget().tripRockets(1, 0, false)
                || movement.flightPlan().totalDurability() <= movement.flightPlan().returnWear() + 16);
    }

    public boolean noChestplate() {
        return !GliderSwap.isChestPiece(world.client().player.getEquippedStack(EquipmentSlot.CHEST))
            && world.countMatching(GliderSwap::isChestPiece) == 0;
    }

    public boolean flightBudgetShort() { return flightRecovery.flightFailureCode() == FailureCode.BUDGET; }

    public boolean noFreeInventorySlot() { return new InventoryLayout(world).freeSlot() < 0; }

    public void noteInventoryFull() {
        if (runState.clockTick() - inventoryFullLoggedAt < INVENTORY_FULL_LOG_TICKS || !noFreeInventorySlot()) return;
        inventoryFullLoggedAt = runState.clockTick();
        runtime.log("INVENTORY_FULL");
    }

    public boolean glidingWithoutChestplate() { return !session.stateRestored() && world.client().player.isGliding() && noChestplate(); }

    public boolean regearRequested() { return regearRequested; }

    public void noteRequested(boolean value) { regearRequested = value; }

    public HunterRegearBox box() { return box; }
    public HunterRegearChest spare() { return spare; }
    public HunterRegearChest service() { return service; }
    public HunterRegearNeeds needs() { return needs; }
    public Set<BlockPos> rejectedBoxes() { return java.util.Collections.unmodifiableSet(rejectedBoxes); }
    public BlockPos airTarget() { return approach.target(); }
    public HunterDropFlight drop() { return approach.drop(); }
    public BlockPos shulkerPos() { return shulkerPos; }
    public boolean obsidianExhausted() { return obsidianExhausted; }
    public boolean elytrasExhausted() { return elytrasExhausted; }
    public TemporaryEquipment shulker() { return shulker; }
    public boolean started() { return started; }
    public String failure() { return failure; }
    public int shulkerReturns() { return shulkerReturns; }
    public boolean stored() { return stored; }
    String shortage() { return shortage; }
    public HunterRegearRounds roundsState() { return roundsState; }
    public HunterRegearRecovery recovery() { return recovery; }

    public void chooseSupply(TemporaryEquipment chosen, HunterSupplyKind kind) {
        shulker = chosen;
        roundsState.chooseSupply(kind);
    }

    public void beginNextRound() {
        roundsState.advance();
        shulker = null;
        suppliesTaken = false;
        stored = false;
    }

    public void finishRounds(List<ItemStack> contents, List<String> missing, String blocked) {
        roundsState.finishChoice();
        if (missing.isEmpty()) {
            roundsState.complete();
            stored = true;
        } else {
            shortage = blocked != null ? blocked : contents.stream().anyMatch(com.hunterbuddy.behavior.mc.inventory.ShulkerSignature::isShulker)
                ? "supplies missing: " + String.join(", ", missing) : "no supply shulker";
            runtime.log("REGEAR_SUPPLIES_MISSING " + missing);
        }
    }

    public void finishCleanup() { done = true; started = false; }
    public void resumeCleanup() { done = false; started = true; }
    public void confirmSupplies() { suppliesTaken = true; }
    public void locateShulker(BlockPos point) { shulkerPos = point.toImmutable(); }
    public void confirmShulkerTaken() { shulkerReturns = 0; }
    public void noteShulkerNotTaken() { shulkerReturns++; }

    public void chooseNextAirTarget(BlockPos here) { approach.chooseNextTarget(here); }

    public HunterRegear(HunterMovement movement, HunterFlightRecovery flightRecovery, HunterBranchRun branch, HunterCrossingHold hold,
                        HunterRouteSession session, HunterNavigation navigation, HunterRunState runState, HunterPlayerView player,
                        WorldReader world, Outputs outputs, EquipmentJournal journal, HunterSettings settings, HunterRouteRuntime runtime) {
        this.movement = movement;
        this.flightRecovery = flightRecovery;
        this.branch = branch;
        this.hold = hold;
        this.session = session;
        this.navigation = navigation;
        this.runState = runState;
        this.player = player;
        this.world = world;
        this.outputs = outputs;
        this.journal = journal;
        this.settings = settings;
        this.runtime = runtime;
        needs = new HunterRegearNeeds(this, settings, world);
        approach = new HunterRegearApproach(runtime, session, navigation, world, branch);
    }

}
