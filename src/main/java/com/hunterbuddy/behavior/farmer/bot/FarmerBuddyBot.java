package com.hunterbuddy.behavior.farmer.bot;

import com.hunterbuddy.behavior.bot.Bot;
import com.hunterbuddy.behavior.bot.BotConfig;
import com.hunterbuddy.behavior.bot.BotContext;
import com.hunterbuddy.behavior.bot.BotStatus;
import com.hunterbuddy.behavior.bot.LiveWorldBot;
import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.progress.ProgressPolicy;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.StopReport;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TargetPoint;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hooks.Contributor;
import com.hunterbuddy.behavior.hooks.Hook;
import com.hunterbuddy.behavior.hooks.HookEntry;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.farmer.mission.FarmerMissionContext;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.farmer.logistics.LogisticsContext;
import com.hunterbuddy.behavior.farmer.logistics.LogisticsInventory;
import com.hunterbuddy.behavior.mc.inventory.ShulkerSignature;
import com.hunterbuddy.behavior.mc.runtime.WorldIdentity;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.mc.world.XaeroWaypoints;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.farmer.logistics.FieldLogisticsResult;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.progress.UtilityOption;
import com.hunterbuddy.behavior.nodes.progress.UtilitySelector;
import com.hunterbuddy.behavior.farmer.survey.WaitForFarmerZone;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.routine.DeathPolicy;
import com.hunterbuddy.behavior.farmer.base.FarmerBaseTree;
import com.hunterbuddy.behavior.farmer.mining.FarmerSiteTree;
import com.hunterbuddy.behavior.farmer.survey.FarmerSurveyTree;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;
import com.hunterbuddy.behavior.farmer.logistics.RegearTree;
import com.hunterbuddy.behavior.farmer.logistics.StoreTree;
import com.hunterbuddy.util.Rockets;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import meteordevelopment.meteorclient.settings.SettingGroup;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import com.hunterbuddy.behavior.farmer.base.BaseVisitFacts;
import com.hunterbuddy.behavior.farmer.mining.MaterialSite;
import com.hunterbuddy.behavior.farmer.mission.MissionJournal;
import com.hunterbuddy.behavior.farmer.zones.FarmerZoneLookup;
import com.hunterbuddy.behavior.farmer.profile.FarmerCatalog;
import com.hunterbuddy.behavior.farmer.profile.FarmerProfile;
import com.hunterbuddy.behavior.farmer.profile.FarmerSettings;
import com.hunterbuddy.behavior.farmer.profile.FarmerStepConfig;

public final class FarmerBuddyBot implements Bot, LiveWorldBot {
    private final FarmerSettings settings;
    private final FarmerCatalog catalog;
    private final WorldReader world;
    private final BaritoneBridge baritone;
    private final Outputs outputs;
    private final MissionJournal journal;
    private final FarmerMissionContext mission;
    private WorldIdentity identity;
    private long mined;
    private String currentTarget = "idle";
    private String statusLine = "idle";
    private FarmerProfile activeProfile;
    private boolean regearAvailable = true;
    private Node mining;
    private Node base;
    private Node survey;
    private Node store;
    private Node regear;
    private boolean recoveryOnSite;

    public FarmerBuddyBot(FarmerSettings settings, FarmerCatalog catalog, WorldReader world, BaritoneBridge baritone,
                          Outputs outputs, XaeroWaypoints waypoints) {
        this.settings = Objects.requireNonNull(settings);
        this.catalog = Objects.requireNonNull(catalog);
        this.world = Objects.requireNonNull(world);
        this.baritone = Objects.requireNonNull(baritone);
        this.outputs = Objects.requireNonNull(outputs);
        journal = new MissionJournal(FarmerSettings.MAX_STEPS);
        mission = new FarmerMissionContext(settings, catalog, world, baritone, outputs,
            new FarmerZoneLookup(Objects.requireNonNull(waypoints), settings::zone), journal);
        identity = world.identity();
    }

    @Override
    public String name() {
        return "farmerbuddy";
    }

    @Override
    public String description() {
        return "FarmerBuddy: prospects, mines verified sites and combines delivery and resupply at base.";
    }

    @Override
    public void onRegister(SettingGroup settings) {
    }

    private void requireContext(BotContext context) {
        Objects.requireNonNull(context);
        if (!context.owner().equals("bot:" + name())) throw new IllegalArgumentException("wrong FarmerBuddyBot owner");
    }

    @Override
    public HookEntry taskEntry(BotContext context) {
        requireContext(context);
        Node work = new StatusTracker(new FarmerTracker(buildCycle(), value -> currentTarget = value));
        return new HookEntry(Hook.BOT, context.owner(), Contributor.BOT, 0,
            new Guard(new Condition("farmer-ready", sensors -> true), work), true, work);
    }

    @Override
    public List<HookEntry> extraEntries(BotContext context) {
        requireContext(context);
        Node recovery = new Deferred("return-to-last-support-with-Baritone", () -> {
            if (mission.tick == null || mission.unfinishedMine() || mission.fieldActive() || mission.baseActive()) {
                return new Succeed();
            }
            if (!mission.tick.sensors().onGround()) {
                return new Fail(FailureCode.UNREACHABLE, "return to last support deferred until mission retreat");
            }
            TargetPoint last = mission.tick.bb().get(context.owner(), FarmerTracker.LAST_SAFE).orElse(null);
            BlockPos destination = last == null ? world.feet() : BlockPos.ofFloored(last.x(), last.y(), last.z());
            return GroundTravel.build(destination, 2, baritone, outputs);
        });
        Guard guard = new Guard(new Condition("farmer-recovery", sensors -> true), recovery);
        Node change = new InventoryMilestone("request-another-site-after-failed-resume", ctx -> {
            mission.tick = ctx;
            if (mission.facts == null || !recoveryOnSite || mission.fieldActive() || mission.baseActive()) return;
            mission.facts.changeRequested = true;
            mission.facts.changeReason = "site inaccessible after recovery to the last safe position";
            if (ctx.sensors().gliding()) mission.facts.baseRequested = true;
            mission.save(ctx, mission.facts.changeReason);
        });
        Guard changeGuard = new Guard(new Condition("farmer-change-site-recovery", sensors -> true), change);
        return List.of(new HookEntry(Hook.RECOVERY, context.owner(), Contributor.BOT, 0, guard, true, recovery, 2),
            new HookEntry(Hook.RECOVERY, context.owner(), Contributor.BOT, 0, changeGuard, true, change, 3));
    }

    @Override
    public BotConfig config() {
        return new BotConfig(DeathPolicy.STOP, true, ProgressPolicy.DEFAULT, 1_200);
    }

    @Override
    public void onStart(BotContext context) {
        requireContext(context);
        identity = world.identity();
    }

    @Override
    public void onResume(BotContext context) {
        requireContext(context);
        identity = world.identity();
    }

    @Override
    public void onStop(StopReport report) {
        Objects.requireNonNull(report);
        outputs.flight().releasePilot("bot:" + name());
    }

    @Override
    public BotStatus status() {
        return new BotStatus("farmerbuddy", statusLine, mined);
    }

    @Override
    public WorldIdentity identity() {
        return identity;
    }

    @Override
    public Set<Resource> resources() {
        return Set.of(Resource.MOVEMENT, Resource.MINING, Resource.INVENTORY, Resource.INTERACT,
            Resource.BARITONE, Resource.ROCKETS);
    }

    private List<FarmerStepConfig> enabledSteps() {
        return settings.steps().stream().filter(FarmerStepConfig::enabled).toList();
    }

    private FarmerStepConfig currentStep(TickContext ctx) {
        int stored = journal.currentStep(ctx);
        return enabledSteps().stream().filter(step -> step.index() >= stored).findFirst().orElse(null);
    }

    private Node buildCycle() {
        mining = new Deferred("mine-verified-site", () -> {
            recoveryOnSite = true;
            return FarmerSiteTree.mine(mission, value -> mined += value);
        }).resumable();
        base = new Deferred("single-base-visit", () -> {
            recoveryOnSite = false;
            return FarmerBaseTree.build(mission);
        }).resumable();
        survey = new Deferred("survey-zone", () -> {
            recoveryOnSite = false;
            return FarmerSurveyTree.build(mission);
        }).resumable();
        store = new Deferred("store-and-regear-under-the-same-shelter", () -> {
            recoveryOnSite = false;
            LogisticsContext logistics = new LogisticsContext(() -> activeProfile, () -> mission.zone, true,
                () -> regearAvailable && LogisticsInventory.needsRegear(world, activeProfile), mission::flightAfterField,
                () -> mission.step.index() - 1, world, baritone, outputs, journal);
            logistics.evacuationRequested = () -> mission.players() || mission.fuelDue();
            logistics.materialSite = () -> mission.selected == null ? "" : Long.toString(mission.selected.shelterId);
            logistics.requiredFlightWear = mission.returnWear();
            return new FieldLogisticsResult(mission, logistics, StoreTree.build(logistics));
        }).resumable();
        regear = new Deferred("field-regear", () -> {
            recoveryOnSite = false;
            LogisticsContext logistics = new LogisticsContext(() -> activeProfile, () -> mission.zone, false,
                () -> true, mission::flightAfterField, () -> mission.step.index() - 1, world, baritone, outputs, journal);
            logistics.materialSite = () -> mission.selected == null ? "" : Long.toString(mission.selected.shelterId);
            logistics.requiredFlightWear = mission.returnWear();
            return new FieldLogisticsResult(mission, logistics, RegearTree.build(logistics));
        }).resumable();
        return new Sequence("mission-brain",
            new ResolveProfile(),
            new UtilitySelector("farmer-task",
                new UtilityOption(store, this::storeScore, ctx -> "store"),
                new UtilityOption(regear, this::regearScore, ctx -> "regear"),
                new UtilityOption(base, this::baseScore, ctx -> "base"),
                new UtilityOption(new Deferred("change-site", () -> FarmerSiteTree.change(mission)),
                    this::changeScore, ctx -> "change site"),
                new UtilityOption(survey, this::surveyScore, ctx -> "survey"),
                new UtilityOption(mining, this::mineScore, ctx -> "mine site=" + mission.facts.site),
                new UtilityOption(new WaitForFarmerZone(mission), this::waitScore, ctx -> "wait at base"),
                new UtilityOption(new NextStep(), this::nextStepScore, ctx -> "next-step")));
    }

    private boolean busy() {
        return mission.facts.siteActive || mission.unfinishedMine() || mission.fieldActive() || mission.baseActive()
            || mining.active() || store.active() || regear.active() || base.active() || survey.active();
    }

    private double mineScore(TickContext ctx) {
        if (mining.active() || mission.facts.siteActive || mission.unfinishedMine()) return 4;
        if (busy() || mission.facts.waitUntil > 0 || mission.facts.baseRequested || mission.facts.changeRequested) return 0;
        if (mission.selected == null || !mission.selected.usable() || !mission.eligible(mission.selected)) return 0;
        if (mission.retreatDue()) return 0;
        return delivered(ctx, mission.step) < mission.step.shulkerTarget() ? 0.5 : 0;
    }

    private double storeScore(TickContext ctx) {
        if (store.active()) return 5;
        if (mission.fieldActive()) return mission.fieldFacts().store ? 5 : 0;
        if (busy() || mission.facts.waitUntil > 0 || mission.storageUnavailable() || mission.players()) return 0;
        int objects = world.countMatching(LogisticsInventory.accepted(activeProfile))
            + world.countMatching(LogisticsInventory.miscellaneous(activeProfile));
        if (objects == 0) return 0;
        if (mission.facts.changeRequested && mission.capacity() == 0) return 0;
        if (mission.mineFacts() != null && mission.mineFacts().exited
            && mission.mineFacts().storageNeeded) return 1;
        return world.countMatching(LogisticsInventory.accepted(activeProfile)) >= MaterialSite.SHULKER_BLOCKS
            || mission.freeSlots() <= 2 ? 1 : 0;
    }

    private double regearScore(TickContext ctx) {
        if (regear.active()) return 5;
        if (mission.fieldActive()) return mission.fieldFacts().store ? 0 : 5;
        if (busy() || mission.facts.waitUntil > 0 || mission.players() || mission.facts.changeRequested) return 0;
        return regearAvailable && LogisticsInventory.needsRegear(world, activeProfile) ? 0.9 : 0;
    }

    private double baseScore(TickContext ctx) {
        if (base.active() || mission.baseActive()) return 5;
        if (busy() || mission.facts.waitUntil > 0) return 0;
        long remaining = mission.step.shulkerTarget() - delivered(ctx, mission.step);
        if (remaining <= 0) return 0;
        if (mission.facts.baseRequested || mission.fuelDue()
            || !regearAvailable && LogisticsInventory.needsRegear(world, activeProfile)) return 1.2;
        if (mission.players() && (mission.freeSlots() <= 2
            || world.countMatching(LogisticsInventory.accepted(activeProfile)) >= MaterialSite.SHULKER_BLOCKS
            || LogisticsInventory.needsRegear(world, activeProfile))) return 1.2;
        if (mission.stock().isEmpty() || mission.storageUnavailable()) return 1.1;
        long carried = journal.carried(ctx, mission.step.index() - 1);
        return mission.capacity() == 0 || carried >= remaining ? 1.1 : 0;
    }

    private double changeScore(TickContext ctx) {
        if (busy() || mission.facts.waitUntil > 0 || mission.facts.baseRequested) return 0;
        if (mission.facts.changeRequested || mission.siteOccupied()
            || mission.selected != null && (!mission.selected.usable() || !mission.eligible(mission.selected))) return 0.85;
        return mission.selected == null && (mission.best() != null || mission.occupiedOnly()) ? 0.75 : 0;
    }

    private double surveyScore(TickContext ctx) {
        if (survey.active()) return 4;
        if (busy() || mission.facts.waitUntil > 0 || mission.facts.baseRequested || mission.facts.changeRequested) return 0;
        return mission.selected == null && mission.best() == null && !mission.occupiedOnly() ? 0.6 : 0;
    }

    private double waitScore(TickContext ctx) {
        return !busy() && (mission.facts.waitUntil > 0 || canWaitAtBase(ctx)) ? 3 : 0;
    }

    private boolean canWaitAtBase(TickContext ctx) {
        if (!mission.facts.waitAtBase || !world.client().player.isOnGround() || !regearAvailable
            || mission.fuelDue() || LogisticsInventory.needsRegear(world, activeProfile)
            || mission.storageUnavailable() || mission.stock().isEmpty() || mission.capacity() == 0
            || journal.carried(ctx, mission.step.index() - 1) > 0
            || world.countMatching(LogisticsInventory.accepted(activeProfile)) > 0
            || world.countMatching(LogisticsInventory.miscellaneous(activeProfile)) > 0) return false;
        if (Math.hypot(world.client().player.getX() - mission.step.deliveryChest().getX(),
            world.client().player.getZ() - mission.step.deliveryChest().getZ()) > 32) return false;
        BaseVisitFacts visit = mission.baseFacts();
        return visit != null && visit.recoveredAt != null && visit.world.equals(world.storageKey())
            && visit.step == mission.step.index() - 1 && visit.profile.equals(activeProfile.key())
            && world.countMatching(Rockets::isPlain) >= visit.rocketBudget
            && FlightPlan.totalDurability(world) >= visit.wearBudget;
    }

    private double nextStepScore(TickContext ctx) {
        FarmerStepConfig step = currentStep(ctx);
        if (step == null || busy()) return 0;
        return delivered(ctx, step) >= step.shulkerTarget() ? 3.5 : 0;
    }

    private long delivered(TickContext ctx, FarmerStepConfig step) {
        return journal.delivered(ctx, step.index() - 1);
    }

    private void updateStatus(TickContext ctx) {
        FarmerStepConfig step = currentStep(ctx);
        if (step == null) {
            statusLine = "no enabled step";
            return;
        }
        statusLine = String.format(Locale.ROOT,
            "step=%d zone=%s profile=%s hint=%s delivered=%d/%d carried=%d filling=%d activity=%s rockets=%d elytra=%.0f%%",
            step.index(), settings.zone(), step.profile(), step.hint().isBlank() ? "none" : step.hint(), delivered(ctx, step), step.shulkerTarget(),
            journal.carried(ctx, step.index() - 1), journal.inProgress(ctx, step.index() - 1), currentTarget, ctx.sensors().rockets(),
            world.elytraDurabilityFraction() * 100);
    }

    private final class StatusTracker extends Decorator {
        private StatusTracker(Node child) {
            super("farmer-status", child);
        }

        @Override
        protected NodeResult onTick(TickContext ctx) {
            mission.tick = ctx;
            if (mission.zone != null) {
                outputs.mining().breakRule(mission.baseActive() || base.active() ? pos -> false
                    : pos -> mission.zone.contains(pos.getX() + 0.5, pos.getZ() + 0.5));
            }
            if (mission.facts != null && mission.zone != null) mission.avoidVisiblePlayers(ctx);
            NodeResult result = child().execute(ctx);
            updateStatus(ctx);
            return result;
        }
    }

    private final class ResolveProfile extends Node {
        private long waypointStarted;
        private ResolveProfile() {
            super("resolve-profile");
        }

        @Override
        protected void onStart(TickContext ctx) {
            waypointStarted = ctx.nowMs();
        }

        @Override
        protected NodeResult onTick(TickContext ctx) {
            FarmerStepConfig step = currentStep(ctx);
            if (step == null) return fail(FailureCode.NO_OPTION, "no enabled farmer step");
            Optional<FarmerProfile> profile = catalog.profile(step.profile());
            if (profile.isEmpty()) return fail(FailureCode.REFUSED, "unknown catalog profile: " + step.profile());
            activeProfile = profile.get();
            try {
                if (!mission.resolve(ctx, step, activeProfile)) {
                    if (ctx.nowMs() - waypointStarted < 30_000) return new Running("waiting for the four zone waypoints to load");
                    throw new IllegalStateException("Zone waypoints unavailable after 30 seconds: " + mission.lookup.resolve(step.hint()).refusal());
                }
                String reserve = journal.equipment(ctx, "reserve-status");
                regearAvailable = reserve.isEmpty() || reserve.equals("ready");
                String signature = journal.equipment(ctx, "logistics-reserve");
                if (!signature.isEmpty()) {
                    List<String> missing = LogisticsInventory.missing(world, activeProfile,
                        ShulkerSignature.decode(signature, world).contents());
                    regearAvailable = regearAvailable && missing.isEmpty();
                }
                String refusal = outputs.mining().temporaryRefusal();
                if (refusal == null && world.countMatching(InventoryLayout::silkPickaxe) == 0) {
                    refusal = "Silk Touch pickaxe missing from inventory";
                }
                if (refusal == null && world.count(Items.ENDER_CHEST) == 0 && !mission.fieldActive() && !mission.baseActive()) {
                    refusal = "ender chest missing from inventory";
                }
                if (refusal != null) throw new IllegalStateException(refusal);
                return Success.INSTANCE;
            } catch (IllegalStateException ex) {
                ctx.stopBot(ExitReason.FAILED, ex.getMessage());
                return fail(FailureCode.REFUSED, ex.getMessage());
            }
        }
    }

    private final class NextStep extends Node {
        private NextStep() {
            super("farmer-next-step");
        }

        @Override
        protected NodeResult onTick(TickContext ctx) {
            FarmerStepConfig step = currentStep(ctx);
            if (step == null) return fail(FailureCode.NO_OPTION, "no enabled farmer step");
            journal.milestone(ctx, "step-" + step.index() + "-complete");
            FarmerStepConfig next = enabledSteps().stream().filter(candidate -> candidate.index() > step.index()).findFirst().orElse(null);
            if (next == null) {
                ctx.stopBot(ExitReason.COMPLETED, "FarmerBuddy mission complete: step " + step.index()
                    + " was the last one. Use .bt farmer reset to start a new mission.");
                return Success.INSTANCE;
            }
            journal.currentStep(ctx, next.index());
            return Success.INSTANCE;
        }
    }

}
