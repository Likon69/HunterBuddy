package com.hunterbuddy.behavior.hunter.regear.session;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterJournal;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.relocation.HunterRelocation;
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
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalMaterials;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropFlight;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterConversionSite;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterLowBoxRule;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterRegearChest;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterRegearNeeds;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterChestplateMissing;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterSupplyKind;
import com.hunterbuddy.behavior.mc.inventory.ShulkerSignature;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterSupplyNeed;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearBox;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearPortalExit;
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

    private final HunterRegearAbandon abandon;
    private boolean regearRequested;

    public static final int PLATFORM_ATTEMPTS = 2;
    private static final int STEP_ATTEMPTS = 3;
    private static final int MAX_FORGOTTEN_BOXES = 3;
    public static final int MAX_SHULKER_RETURNS = 3;
    public static final String BOX_SITE_STEP = "BOX_SITE";
    private static final int BOX_MISSED_TICKS = 100;
    private static final String BOX_SHORTAGE = "not enough obsidian for the box";
    private static final String JOURNAL = "regear";
    private final HunterRegearTriggers readiness;
    private final HunterRegearShulker supply;
    private final HunterRegearNeeds needs;
    private final HunterRegearApproach approach;
    private final HunterRegearChest service = new HunterRegearChest("service");
    private final HunterRegearChest spare = new HunterRegearChest("spare");
    private final HunterRegearBox box = new HunterRegearBox();
    private String impossible;
    private String failure;
    private String requestReason;
    private String dimension;
    private long now;
    private long retryAt;
    private final HunterRegearFailureFacts failures = new HunterRegearFailureFacts();


    private final HunterRegearRecovery recovery = new HunterRegearRecovery();
    private final HunterRelocation relocation = new HunterRelocation();

    private final Set<BlockPos> rejectedBoxes = new HashSet<>();
    private final HunterRegearPortalExit portalExit = new HunterRegearPortalExit();

    private final Map<String, Integer> stepFailures = new HashMap<>();
    private final Map<String, Integer> placementFailures = new HashMap<>();
    private boolean spareConversionClosed;
    private boolean started;
    private boolean done;
    private boolean toolHeld;
    private final HunterObsidianBlock obsidianBlock = new HunterObsidianBlock();
    private boolean elytrasExhausted;


    public static boolean obsidianPickaxe(ItemStack stack) {
        return !stack.isEmpty() && stack.isIn(ItemTags.PICKAXES) && stack.isSuitableFor(Blocks.OBSIDIAN.getDefaultState())
            && stack.getMaxDamage() - stack.getDamage() > 10;
    }

    public static boolean breakPickaxe(ItemStack stack) {
        return !stack.isEmpty() && stack.isIn(ItemTags.PICKAXES) && stack.getMaxDamage() - stack.getDamage() > 10
            && !InventoryLayout.silkPickaxe(stack) && stack.isSuitableFor(Blocks.ENDER_CHEST.getDefaultState());
    }

    public boolean wanted() { return !abandon.holds() && (regearRequested || needs.triggered() || readiness.flightReserveReached()); }
    public boolean needed() { return !portalExit.gaveUp() && (box.known() || (paused() ? standing() : wanted() || cleanupNeeded())); }
    boolean paused() { return now < retryAt; }
    boolean standing() { return started && !done && (service.placed() || spare.placed()) || spareConversionClosed && spare.placed() || supply.standing(); }
    public boolean finished() { return (done || failure != null) && !box.known(); }
    boolean exitDue() { return (done || failure != null) && box.known() && !standing(); }
    boolean recoverDue() { return (done || failure != null) && box.known() && standing(); }
    public boolean boxMissed() { return box.forgetReason() != null || recovery.offFloorTicks() >= BOX_MISSED_TICKS; }
    boolean boxUncentered() { return box.known() && !box.built() && !box.centered(); }
    public boolean done() { return done; }
    boolean spareChestAvailable() { return needs.enderChests() > needs.enderChestFloor(); }
    boolean impossible() { return impossibleReason() != null; }
    boolean serviceChestBroken() { return service.broken(world); }
    boolean serviceChestPlaced() { return service.placed() && service.present(world); }
    boolean serviceChestOpen() { return service.pos() != null && outputs.inventory().at(service.pos()); }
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

    public BlockPos site() { return service.pos() == null ? supply.position() : service.pos(); }
    public boolean inCurrentDimension() { return dimension != null && dimension.equals(world.identity().dimensionKey()); }

    boolean breakPickaxeAvailable() { return world.countMatching(HunterRegear::breakPickaxe) > 0; }

    private boolean lowBoxCase() {
        if (needs.enderChests() <= needs.enderChestFloor() + 1 || !breakPickaxeAvailable()) return false;
        List<HunterSupplyNeed> triggers = needs.triggers();
        return boxShort() || !readiness.flightReserveReached() && triggers.size() == 1 && triggers.getFirst().kind() == HunterSupplyKind.OBSIDIAN
            && HunterLowBoxRule.covers(world.count(Items.OBSIDIAN), box.lowMissing(world), needs.enderChests(), needs.enderChestFloor(), needs.obsidianTarget());
    }

    private void chooseBoxShape() {
        if (box.known() && !box.low() && !box.built() && !box.wallsStarted() && lowBoxCase()) box.lowerRoof();
    }

    boolean lowBoxConversionDue() {
        return boxBuilt() && box.low() && !spareConversionClosed && !supply.hasShortage() && (spare.running()
            || world.count(Items.OBSIDIAN) < needs.obsidianTarget()
                && needs.enderChests() > needs.enderChestFloor() + 1 && breakPickaxeAvailable());
    }

    private boolean enderChestsInShulker() {
        var inventory = world.client().player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (ShulkerSignature.isShulker(stack) && ShulkerSignature.of(stack, world).contents().stream().anyMatch(HunterSupplyKind.ENDER_CHESTS.filter)) return true;
        }
        return false;
    }

    public boolean obsidianNeeded() {
        return needs.triggers().stream().anyMatch(need -> need.kind() == HunterSupplyKind.OBSIDIAN);
    }

    boolean spareConversionDue() {
        return !spareConversionClosed && !supply.hasShortage() && (spare.running() || (HunterConversionSite.of(box) != null && (service.confirmed() || obsidianNeeded() && !supply.chosen()) && settings.autopilot()
            && world.count(Items.OBSIDIAN) < needs.obsidianTarget()
            && needs.enderChests() > needs.enderChestFloor() + 1 && breakPickaxeAvailable()));
    }

    String impossibleReason() {
        if (impossible != null) return impossible;
        if (boxShort()) return BOX_SHORTAGE;
        if (boxBuilt() && box.low()) return null;
        if (service.placed() || service.present(world)) return null;
        if (needs.enderChests() < 1) return "no ender chest to place the service chest";
        if (!breakPickaxeAvailable()) return "no pickaxe without silk touch";
        if (world.client().player.isGliding() && readiness.noChestplate()) return "no chestplate";
        int free = needs.freeSlots();
        int obsidian = world.count(Items.OBSIDIAN);
        int needed = HunterRegearNeeds.reservedSlots(obsidian) + (box.known() ? 0 : 1);
        if (free < needed) return HunterRegearNeeds.inventoryFull(free, obsidian);
        return null;
    }

    public String step() {
        if (failure != null) return "failed " + failures.count() + ": " + failure;
        if (!started) return regearRequested ? "requested" : "idle";
        if (done) return "done";
        if (awayFromSite()) return "RETURN_SITE";
        if (impossible()) return "EXHAUSTED: " + impossibleReason();
        if (lowBoxConversionDue() || spareConversionDue()) return "SPARE";
        if (boxBuilt() && box.low()) return "DONE";
        if (serviceChestBroken()) return "COLLECT";
        if (supply.nextRoundDue()) return "NEXT_ROUND";
        if (supply.storedOrNone()) return "BREAK";
        if (supply.recovered()) return "STORE";
        if (supply.suppliesTaken()) return "RECOVER";
        if (supply.open()) return "TAKE";
        if (supply.placed()) return "OPEN_SHULKER";
        if (supply.inInventory()) return "PLACE_SHULKER";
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
        portalExit.endWalk();
        portalExit.clearRefusal();
        dimension = world.identity().dimensionKey();
        done = false;
        failure = null;
        impossible = null;
        recovery.resetReturns();
        approach.clear();
        recovery.noteBoxEstablished();
        supply.resetReturns();
        rejectedBoxes.clear();
        started = true;
        String again = obsidianBlock.continueReason();
        runtime.log("REGEAR_START needs=" + needs.triggerSummary() + " requested=" + (regearRequested ? Objects.toString(requestReason,
            "unknown") : "none") + " enderChests=" + needs.enderChests() + " inShulker=" + enderChestsInShulker()
            + (again == null ? "" : " again=" + again) + branch.operationPosition());
        obsidianBlock.beginPass(stock(), obsidianNeeded() || regearRequested && HunterPortalMaterials.obsidianRefusal(player, settings) != null);
        if (needs.triggers().stream().anyMatch(need -> need.kind() == HunterSupplyKind.CHESTPLATE)) HunterChestplateMissing.note(world.client().player, runtime::log);
    }

    public void tick(long tick, Sensors sensors) {
        now = tick;
        if (world.available()) portalExit.observe(touchingPortal());
        chooseBoxShape();
        recovery.observeFloor(box, sensors);
        abandon.watch();
    }

    public HunterRelocation relocation() { return relocation; }

    public void restartAfterRelocation() {
        recovery.resetNeed();
        box.release(outputs.mining());
        box.clear();
        endUnplacedConversion();
        recovery.noteFloorReset();
    }

    private void endUnplacedConversion() {
        if (spare.running() && !spare.placed()) spare.clear();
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
        endUnplacedConversion();
        recovery.noteFloorReset();
        save(ctx, "box-missed");
        if (recovery.forgottenBoxes() >= MAX_FORGOTTEN_BOXES) fail(ctx, "box forgotten " + recovery.forgottenBoxes() + " times in a row, last: " + reason);
    }

    public void complete(TickContext ctx) {
        HunterJournal.get().tally().regear();
        done = true;
        abandon.lift();
        failures.clear();
        regearRequested = false;
        hold.regearDone();
        HunterObsidianOutcome.Verdict outcome = obsidianBlock.conclude(new HunterObsidianOutcome.Stock(world.count(Items.OBSIDIAN) + box.recoverable(), needs.enderChests(), needs.shulkerCount()),
            needs.obsidianTarget(), needs.enderChestFloor(), breakPickaxeAvailable(), runtime::log);
        elytrasExhausted = needs.elytrasBelowMinimum();
        if (hold.crossingRefused()) {
            String refusal = HunterPortalMaterials.refusal(player, settings);
            hold.noteCrossingRefused(refusal != null);
            hold.noteCrossingRefusal(refusal);
        }
        relocation.reset();
        String report = " obsidian=" + world.count(Items.OBSIDIAN) + " recoverable=" + box.recoverable() + " target=" + needs.obsidianTarget() + " enderChests=" + needs.enderChests();
        runtime.log(switch (outcome.kind()) {
            case REACHED -> "REGEAR_DONE" + report;
            case SKIPPED -> "REGEAR_DONE" + report + " note=" + outcome.reason();
            case AGAIN -> "REGEAR_PARTIAL" + report + " again=" + outcome.reason();
            case BLOCKED -> "REGEAR_DONE" + report + " impossible=" + outcome.reason();
        });
        save(ctx, "done");
    }

    public void stepFailed(TickContext ctx, Node step, String label) {
        String reason = runState.failure(ctx);
        int attempt = stepFailures.merge(label, 1, Integer::sum);
        if (boxBuilt() && attempt < STEP_ATTEMPTS) {
            runtime.log("REGEAR_STEP_RETRY step=" + label + " attempt=" + attempt + "/" + STEP_ATTEMPTS + " reason=" + reason);
            return;
        }
        runState.noteFailure(ctx, step, "REGEAR_STEP");
        if (boxBuilt() && label.equals("SPARE")) {
            spareConversionClosed = true;
            spare.endConversion();
            return;
        }
        fail(ctx, reason, label);
    }

    public int placementFailed(String item) { return placementFailures.merge(item, 1, Integer::sum); }

    void fail(TickContext ctx, String reason) { fail(ctx, reason, null); }

    private void fail(TickContext ctx, String reason, String step) {
        releaseTool();
        portalExit.clearRefusal();
        if (done || impossible != null || failure != null) return;
        failure = reason;
        obsidianBlock.dropContinuation("pass-failed: " + reason, runtime::log);
        failures.note(step);
        retryAt = ctx.tick() + settings.integer("regear-retry-seconds") * 20L;
        runtime.log("REGEAR_FAILED count=" + failures.count() + " reason=" + reason);
        abandon.failed(failures.count(), reason);
        if (!standing()) forgetSite();
        save(ctx, "failed");
    }

    public void forgetItems(TickContext ctx) {
        service.clear();
        spare.clear();
        supply.forget();
        save(ctx, "items-forgotten");
    }

    public void releaseBox(TickContext ctx) {
        releaseTool();
        box.release(outputs.mining());
        box.clear();
        endUnplacedConversion();
        save(ctx, "box-released");
    }

    public void request(TickContext ctx, String reason) {
        regearRequested = true;
        requestReason = reason;
        runtime.log("REGEAR_REQUESTED reason=" + reason);
        save(ctx, "requested");
    }

    public void refreshSupplies(TickContext ctx) {
        hold.arrivalObsidianChanged(world.count(Items.OBSIDIAN), HunterDimension.from(ctx.sensors().dimensionKey()));
        if (obsidianBlock.blocked() || obsidianBlock.continues()) {
            obsidianBlock.observe(stock(), needs.obsidianTarget(), HunterRegearBox.FULL_BOX_CELLS, box.known(), needs::freeSlots, runtime::log);
        }
        if (elytrasExhausted && !needs.elytrasBelowMinimum()) {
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

    public void save(TickContext ctx, String event) {
        journal.equipment(ctx, JOURNAL, HunterRegearSnapshot.write(new HunterRegearSnapshot.State(dimension == null ? world.identity().dimensionKey() : dimension,
            started, done, regearRequested, requestReason, supply.taken(), supply.stored(), supply.rounds(), elytrasExhausted, supply.shortage(),
            supply.chosen(), supply.position(), service, spare, box)).toString());
        journal.milestone(ctx, "regear " + event);
    }

    public void restore(TickContext ctx, boolean resetRequested) {
        String saved = journal.equipment(ctx, JOURNAL);
        if (saved.isEmpty()) return;
        try {
            HunterRegearSnapshot.Saved state = HunterRegearSnapshot.read(saved);
            dimension = state.dimension();
            if (!inCurrentDimension()) {
                runtime.log("REGEAR_STATE_DROPPED reason=dimension changed");
                reset();
                return;
            }
            started = state.started();
            done = state.done();
            regearRequested = state.requested();
            if (regearRequested && !started && !needs.triggered()) {
                regearRequested = false;
                runtime.log("REGEAR_REQUEST_DROPPED reason=no minimum below its threshold");
            }
            supply.restore(state.suppliesTaken(), state.stored(), state.rounds(), state.shortage(), state.shulkerPos());
            requestReason = state.requestReason();
            elytrasExhausted = state.elytrasExhausted();
            service.read(state.service());
            spare.read(state.spare());
            box.read(state.box());
            if (state.shulkerChosen()) supply.restoreChosen(ctx);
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
            runtime.log("REGEAR_STATE_RESTORED started=" + started + " done=" + done + " failures=" + failures.count()
                + " service=" + (service.pos() == null ? "none" : service.pos().toShortString()) + " shulker=" + supply.chosen());
        } catch (RuntimeException ex) {
            runtime.log("REGEAR_STATE_UNREADABLE reason=" + ex.getMessage());
            reset();
        }
    }

    public boolean awayFromSite() {
        if (!cleanupNeeded()) return false;
        BlockPos feet = world.feet();
        return service.pos() != null && service.pos().getSquaredDistance(feet) > 1024
            || supply.position() != null && supply.position().getSquaredDistance(feet) > 1024;
    }

    private List<String> standingItems() {
        List<String> items = new ArrayList<>();
        if (service.placed() && service.pos() != null) items.add("ender-chest@" + service.pos().toShortString());
        if (spare.placed() && spare.pos() != null) items.add("ender-chest@" + spare.pos().toShortString());
        if (supply.standing()) items.add("shulker@" + supply.shulker().pos().toShortString());
        return items;
    }

    private void forgetSite() {
        if (!box.built() && box.known()) box.requestForget("regear failed: " + failure);
        recovery.resetReturns();
        approach.clear();
        if (!service.placed()) service.clearPosition();
        supply.forgetPositionWithoutShulker();
    }

    private void clearProgress() {
        stepFailures.clear();
        placementFailures.clear();
        spareConversionClosed = false;
        dimension = null;
        service.clear();
        spare.clear();
        box.clear();
        recovery.resetNeed();
        drop().forgetRescues();
        approach.clear();
        recovery.noteBoxEstablished();
        supply.clear();
        rejectedBoxes.clear();
        portalExit.reset();
        started = false;
    }

    private void reset() {
        clearProgress();
        done = false;
        abandon.lift();
        failures.clear();
        failure = null;
        impossible = null;
        requestReason = null;
        hold.regearDone();
        regearRequested = false;
        obsidianBlock.reset();
        elytrasExhausted = false;
    }

    public boolean regearRequested() { return regearRequested; }

    public void noteRequested(boolean value) { regearRequested = value; }

    public HunterRegearShulker supply() { return supply; }
    public HunterRegearTriggers triggers() { return readiness; }
    public HunterRegearBox box() { return box; }
    public HunterRegearChest spare() { return spare; }
    public HunterRegearChest service() { return service; }
    public HunterRegearNeeds needs() { return needs; }
    public HunterRegearPortalExit portalExit() { return portalExit; }
    public boolean touchingPortal() { return HunterRegearPortalExit.contact(world.feet(), pos -> HunterRegearBox.portalAt(world, pos)); }
    public Set<BlockPos> rejectedBoxes() { return java.util.Collections.unmodifiableSet(rejectedBoxes); }
    public BlockPos airTarget() { return approach.target(); }
    public HunterDropFlight drop() { return approach.drop(); }

    public void endStandingDrop() { drop().clear(); }

    public boolean awaitingItsAnchor(Sensors sensors, long nowMs) { return started && !done && drop().awaitingAnchor(sensors, nowMs); }
    public boolean obsidianExhausted() { return obsidianBlock.blocked(); }
    public boolean obsidianContinues() { return obsidianBlock.continues(); }
    boolean continuationImpossible() { return obsidianBlock.continues() && impossibleReason() != null; }
    void dropContinuation() { obsidianBlock.dropContinuation("pass-impossible: " + impossibleReason(), runtime::log); }
    public String obsidianBlocker() { return obsidianBlock.blocker(); }
    public HunterObsidianBlock obsidianBlock() { return obsidianBlock; }

    private HunterObsidianOutcome.Stock stock() {
        return new HunterObsidianOutcome.Stock(world.count(Items.OBSIDIAN), needs.enderChests(), needs.shulkerCount());
    }

    public boolean lowBoxCanBecomeNormal() {
        return boxBuilt() && box.low() && HunterObsidianOutcome.raiseLowBox(world.count(Items.OBSIDIAN), needs.obsidianTarget(), box.fullMissing(world));
    }

    public void raiseBox(TickContext ctx) {
        runtime.log("REGEAR_BOX_RAISED reason=the low box conversions left enough obsidian for the normal box obsidian=" + world.count(Items.OBSIDIAN)
            + " target=" + needs.obsidianTarget() + " missing=" + box.fullMissing(world));
        box.raiseRoof();
        save(ctx, "box-raised");
    }

    public boolean elytrasExhausted() { return elytrasExhausted; }
    public boolean started() { return started; }
    public String failure() { return failure; }
    public int failureCount() { return failures.count(); }
    public String lastFailedStep() { return failures.lastStep(); }
    public HunterRegearRecovery recovery() { return recovery; }

    public void finishCleanup() { done = true; started = false; }
    public void resumeCleanup() { done = false; started = true; }

    public void chooseNextAirTarget(BlockPos here, double fall) { approach.chooseNextTarget(here, fall, settings.integer("lava-anchor-margin")); }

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
        readiness = new HunterRegearTriggers(movement, flightRecovery, session, world, runState, runtime, outputs.inventory());
        supply = new HunterRegearShulker(world, outputs, journal, runtime, this::save);
        needs = new HunterRegearNeeds(this, settings, world);
        abandon = new HunterRegearAbandon(runState, settings, runtime, () -> needs.triggered() || readiness.flightReserveReached(), needs::triggerSummary);
        approach = new HunterRegearApproach(runtime, session, navigation, world, branch);
    }

}
