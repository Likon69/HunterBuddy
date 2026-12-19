package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterBtLines;
import com.hunterbuddy.behavior.bot.BotContext;
import com.hunterbuddy.behavior.bot.LiveWorldBot;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.result.StopReport;
import com.hunterbuddy.behavior.hunter.route.lead.HunterLeadDeath;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterJournal;
import com.hunterbuddy.behavior.hunter.journal.alerts.HunterAlerts;
import com.hunterbuddy.behavior.hunter.journal.run.HunterPreflight;
import com.hunterbuddy.behavior.hunter.journal.run.HunterPreflightLast;
import com.hunterbuddy.behavior.hunter.journal.run.HunterPreflightRead;
import com.hunterbuddy.behavior.hunter.journal.run.HunterStartNotes;
import com.hunterbuddy.behavior.hunter.journal.run.HunterRunSummary;
import com.hunterbuddy.behavior.hunter.journal.run.HunterRunTime;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapSelection;
import com.hunterbuddy.behavior.hunter.route.line.HunterLeadWatch;
import com.hunterbuddy.behavior.hunter.route.resume.HunterResumeDecision;
import com.hunterbuddy.behavior.hunter.route.resume.HunterResumeOutcome;
import com.hunterbuddy.behavior.hunter.route.resume.HunterResumeStep;
import com.hunterbuddy.behavior.hunter.route.resume.HunterResumeWatch;
import com.hunterbuddy.behavior.hooks.Contributor;
import com.hunterbuddy.behavior.hooks.Hook;
import com.hunterbuddy.behavior.hooks.HookEntry;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassage;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterRecoveryLanding;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterClientPlayerView;
import com.hunterbuddy.behavior.hunter.regear.site.HunterMiningRule;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailChunks;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.mc.runtime.WorldIdentity;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.world.level.block.Blocks;

public final class HunterPilotBot extends HunterBot implements LiveWorldBot {
    private final WorldReader world;
    private final BaritoneBridge baritone;
    private final Outputs outputs;
    private WorldIdentity identity;
    private final HunterPassage passage;
    private HunterRoute route;

    public HunterPilotBot(HunterSettings settings, WorldReader world, BaritoneBridge baritone, Outputs outputs) {
        super(settings);
        this.world = world;
        this.baritone = baritone;
        this.outputs = outputs;
        passage = new HunterPassage(world, settings);
        identity = world.identity();
    }

    @Override
    public HookEntry taskEntry(BotContext context) {
        requireContext(context);
        Node work = new Deferred("hunter-pilot", () -> HunterPilotTree.build(Objects.requireNonNull(route, "HunterBot has not started")));
        return new HookEntry(Hook.BOT, context.owner(), Contributor.BOT, 0,
            new Guard(new Condition("hunter-pilot-ready", sensors -> true), work), true, work);
    }

    @Override
    public List<HookEntry> extraEntries(BotContext context) {
        requireContext(context);
        Node landing = new Deferred("land-before-safe-idle", () -> HunterRecoveryLanding.build(Objects.requireNonNull(route, "HunterBot has not started")));
        Guard guard = new Guard(new Condition("gliding-without-pilot", Sensors::gliding), landing);
        return List.of(new HookEntry(Hook.RECOVERY, context.owner(), Contributor.BOT, 0, guard, true, landing, 2));
    }

    @Override
    public void onStart(BotContext context) {
        super.onStart(context);
        identity = world.identity();
        passage.clear();
        route = new HunterRoute(runtime, settings, world, baritone, outputs, passage, new HunterClientPlayerView(world), new HunterTrailChunks(settings::trailKind));
        outputs.mining().breakRule(new HunterMiningRule(route)::allows);
        outputs.mining().protectFromBaritone(List.of(Blocks.OBSIDIAN));
        outputs.placement().airClicks(text -> runtime.log("FRAME_CLICK " + text + placementFacts(text)));
        outputs.placement().airWaits(text -> runtime.log("FRAME_WAIT " + text + placementFacts(text)));
        runtime.display().route(route);
        outputs.flight().claim(context.owner(), () -> outputs.flight().minimumRockets());
        HunterRunTime.begin(context.ticks().clock());
        HunterResumeOutcome.clear();
        HunterResumeWatch.forget();
        HunterResumeWatch.alive();
        logPreflight();
    }

    private void logPreflight() {
        HunterPreflight preflight;
        try {
            preflight = HunterPreflightRead.of(route);
            HunterPreflightLast.keep(preflight);
            runtime.log(preflight.line());
        } catch (RuntimeException ex) {
            HunterPreflightLast.keep(null);
            runtime.log("PREFLIGHT unavailable reason=" + ex.getClass().getSimpleName());
            return;
        }
        try {
            HunterStartNotes.say(route, preflight);
        } catch (RuntimeException ex) {
            runtime.log("START_NOTES_FAILED reason=" + ex.getClass().getSimpleName() + ": " + ex.getMessage());
        }
    }

    private void logRunSummary(StopReport report) {
        try {
            HunterRouteEnd end = route == null ? null : route.runState().end();
            runtime.log(new HunterRunSummary(report.reason(), end == null ? "none" : end.kind().name(), HunterRunTime.finish(), HunterJournal.get().tally().report()).line());
        } catch (RuntimeException ex) {
            runtime.log("RUN_SUMMARY unavailable reason=" + ex.getClass().getSimpleName());
        }
    }

    private String placementFacts(String text) {
        var check = route == null ? null : route.crossingRun().skip();
        if (check == null) return "";
        String facts = " " + check.placementState();
        var matcher = java.util.regex.Pattern.compile("pos=(-?\\d+),(-?\\d+),(-?\\d+)").matcher(text);
        if (text.contains("out of reach") && matcher.find()) {
            var eyes = world.eyes();
            facts += String.format(java.util.Locale.ROOT, " eyeDistance=%.2f", Math.sqrt(Math.pow(Integer.parseInt(matcher.group(1)) + .5 - eyes.x(), 2)
                + Math.pow(Integer.parseInt(matcher.group(2)) + .5 - eyes.y(), 2) + Math.pow(Integer.parseInt(matcher.group(3)) + .5 - eyes.z(), 2)));
        }
        return facts;
    }

    @Override
    public void onResume(BotContext context) {
        requireContext(context);
        identity = world.identity();
        outputs.mining().breakRule(new HunterMiningRule(route)::allows);
        outputs.mining().protectFromBaritone(List.of(Blocks.OBSIDIAN));
        HunterLeadWatch.resumed(route, context.ticks().tick());
        var sensors = context.ticks().sensors();
        if (route.session().savedArea() != null && !HunterMapOrders.areaCancelQueued(runtime.world().server()) && !HunterMapOrders.areaQueued(runtime.world().server())
            && !route.sessionKeeper().resumeArea(route.session().savedArea(), HunterDimension.from(sensors.dimensionKey()), world.feet())) {
            if (!outputs.flight().claimed()) outputs.flight().claim(context.owner(), () -> outputs.flight().minimumRockets());
            return;
        }
        HunterResumeStep.apply(settings.resumeLimits(), HunterResumeDecision.posture(sensors.onGround(), sensors.gliding(), sensors.inWater() || sensors.submerged()),
            outputs.flight()::claimed, () -> outputs.flight().claim(context.owner(), () -> outputs.flight().minimumRockets()), runtime::log);
    }

    @Override
    public void onStop(StopReport report) {
        HunterAlerts.stopOnFault(settings, report.reason(), report.detail());
        HunterAlerts.endRun();
        HunterResumeOutcome.clear();
        if (runtime != null) runtime.found().endRun();
        if (runtime != null) runtime.flushRepeated();
        HunterBtLines.flushPending();
        if (runtime != null) runtime.world().ignoreArrivalsWhile(() -> false);
        outputs.mining().breakRule(null);
        outputs.mining().protectFromBaritone(List.of());
        outputs.placement().airClicks(null);
        outputs.placement().airWaits(null);
        if (route != null && report.reason() == ExitReason.DEAD) HunterLeadDeath.release(route);
        if (route != null && userEnded(report.reason())) {
            boolean crossingReleased = route.pilot().releaseSelectionCrossing();
            if (route.selection().active()) {
                route.selection().releaseAfterStop();
                route.pilot().cancelMapOrder();
            } else if (crossingReleased) HunterMapSelection.clear(runtime.world().server());
        }
        if (route != null && route.runState().areaEnded()) {
            route.session().cancelArea();
            HunterMapOrders.hideArea(runtime.world().server());
        }
        if (route != null && route.session().stateRestored()) {
            try {
                runtime.regions().savePilotState(route.sessionKeeper().pilotState()).exceptionally(ex -> {
                    runtime.log("PILOT_STATE_SAVE_FAILED reason=" + ex.getMessage());
                    return null;
                });
            } catch (RuntimeException ex) { runtime.log("PILOT_STATE_SAVE_FAILED reason=" + ex.getMessage()); }
        }
        if (route != null) route.lineRun().logMeasureAtStop();
        if (runtime != null) logRunSummary(report);
        if (runtime != null) runtime.log("PILOT_TREE_STOP reason=" + report.reason() + " detail=" + report.detail());
        try {
            if (route != null) route.regear().releaseTool();
            if (route != null && route.crossingRun().skip() != null) {
                route.crossingRun().skip().saveInterrupted(report.reason());
            }
        } finally {
            passage.clear();
            baritone.clearPathCorridor();
            boolean elytra = baritone.releaseElytra();
            if (runtime != null) runtime.log("STOP_BARITONE elytra=" + elytra);
            outputs.flight().releasePilot("bot:" + name());
            super.onStop(report);
        }
    }

    @Override
    public WorldIdentity identity() {
        boolean entering = route != null && route.crossingRun().enteringThePortal();
        identity = passage.follow(identity, entering);
        return identity;
    }

    @Override
    public Set<Resource> resources() {
        return Set.of(Resource.MOVEMENT, Resource.LOOK, Resource.SLOT, Resource.BARITONE, Resource.ROCKETS, Resource.INVENTORY, Resource.INTERACT, Resource.MINING);
    }

    private static boolean userEnded(ExitReason reason) { return reason == ExitReason.STOPPED || reason == ExitReason.COMPLETED; }
}
