package com.hunterbuddy.behavior.core.runtime;

import com.hunterbuddy.behavior.bot.Bot;
import com.hunterbuddy.behavior.bot.BotContext;
import com.hunterbuddy.behavior.bot.BotRegistry;
import com.hunterbuddy.behavior.bot.BotStats;
import com.hunterbuddy.behavior.bot.LiveWorldBot;
import com.hunterbuddy.behavior.bot.RestartLimit;
import com.hunterbuddy.behavior.hooks.Hook;
import com.hunterbuddy.behavior.hooks.HookEntry;
import com.hunterbuddy.behavior.hooks.TreeHooks;
import com.hunterbuddy.behavior.mc.runtime.ResumeGate;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.persist.PersistentStore;
import com.hunterbuddy.behavior.plugin.PluginRegistry;
import com.hunterbuddy.behavior.resource.Leases;
import com.hunterbuddy.behavior.resource.LegacyGates;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.resource.ResourceArbiter;
import com.hunterbuddy.behavior.routine.Routine;
import com.hunterbuddy.behavior.trace.Kind;
import com.hunterbuddy.behavior.trace.RingSink;
import com.hunterbuddy.behavior.trace.Trace;
import com.hunterbuddy.behavior.trace.TraceReasons;
import com.hunterbuddy.behavior.trace.TraceSink;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.progress.ProgressPolicy;
import com.hunterbuddy.behavior.core.result.RootState;
import com.hunterbuddy.behavior.core.result.StopReport;

public final class BehaviorEngine {
    private final Clock clock;
    private final TickContext ctx;
    private final TreeHooks hooks;
    private Recovery recovery;
    private TreeRoot root;
    private final RestartBudget restarts = new RestartBudget();
    private final Consumer<String> alerts;
    private Consumer<String> botSession = name -> {};
    private List<ReactiveSelector> recoveryGroups = List.of();
    private final PluginRegistry plugins;
    private final BotRegistry bots = new BotRegistry();
    private final RingSink ring = new RingSink();
    private final Consumer<StopReport> stopped;
    private final EnginePending pending = new EnginePending();
    private final Sensors sensors = InitialSensors.idle();
    private final EngineBotSlot botSlot = new EngineBotSlot();
    private final EnginePersistence persistence;
    private final EngineRoutines routines;
    private final EngineDiagnostics diagnostics;
    private Callback callback = Callback.NONE;
    private StopReport announced;
    private boolean ticking;
    private ConnectionPhase connectionPhase = ConnectionPhase.CONNECTED;

    public BehaviorEngine(Clock clock, Consumer<StopReport> stopped, Consumer<String> alerts, TraceSink... sinks) {
        this.clock = Objects.requireNonNull(clock);
        this.stopped = Objects.requireNonNull(stopped);
        this.alerts = Objects.requireNonNull(alerts);
        List<TraceSink> allSinks = new ArrayList<>(List.of(sinks));
        allSinks.add(ring);
        Trace trace = new Trace(allSinks.toArray(TraceSink[]::new));
        ctx = new TickContext(clock, new Blackboard(), new ResourceArbiter(), trace, ProgressPolicy.DEFAULT);
        persistence = new EnginePersistence(clock, ctx, alerts, botSlot);
        ctx.checkpointHandler(persistence::checkpoint);
        ctx.bb().world(sensors.dimensionKey());
        ctx.begin(sensors);
        hooks = new TreeHooks(message -> alerts.accept("Hook change refused: " + message));
        plugins = new PluginRegistry(ctx, hooks, alerts);
        trace.add(plugins);
        routines = new EngineRoutines(ctx, hooks, alerts, restarts, botSlot, pending);
        diagnostics = new EngineDiagnostics(ctx, hooks, botSlot, routines, ring);
        recovery = new Recovery(new Fail(FailureCode.NO_OPTION, "no simulated alternative"), new Succeed(), alerts, restarts, () -> RestartLimit.STOP);
        root = new TreeRoot(ctx, hooks, recovery);
    }

    public void startBot(Bot next) {
        checkBot(next);
        if (running() || suspended()) throw new IllegalStateException("TreeJava is already running; use switch");
        if (ticking || callback != Callback.NONE) throw new IllegalStateException("cannot start during an engine tick or bot callback");
        try {
            install(next, TraceReasons.STARTED);
            while (running() && !pending.isEmpty()) pending.removeFirst().run();
        } catch (RuntimeException ex) {
            pending.clear();
            root.fault(ex);
            finishStop();
            throw ex;
        }
    }

    public void switchBot(Bot next) {
        switchBot(next, persistence.worldKey());
    }

    public void switchBot(Bot next, String key) {
        checkBot(next);
        if (!running() && !suspended()) throw new IllegalStateException("TreeJava is not running");
        pending.addLast(() -> {
            stopNow(ExitReason.STOPPED, "Switching to " + next.name());
            if (root.stopReport().orElseThrow().reason() == ExitReason.FAULT) {
                pending.clear();
                return;
            }
            bindWorld(key);
            install(next, TraceReasons.SWITCHED);
        });
        if (suspended() && !ticking && callback == Callback.NONE) while (!pending.isEmpty()) pending.removeFirst().run();
    }

    private void checkBot(Bot next) {
        Objects.requireNonNull(next);
        if (!bots.names().contains(next.name())) {
            throw new IllegalArgumentException("Bot not registered: " + next.name());
        }
    }

    private void install(Bot next, String reason) {
        botSession.accept(next.name());
        persistence.clearReadFailure();
        botSlot.stats(null);
        ctx.botStats(null);
        BotContext context = new BotContext(ctx, "bot:" + next.name(), next.config());
        List<HookEntry> entries = BotTreeEntries.botEntries(next, context);
        List<HookEntry> mainEntries = entries.stream().filter(entry -> entry.hook() != Hook.RECOVERY).toList();
        List<ReactiveSelector> groups = new ArrayList<>();
        Recovery nextRecovery = new Recovery(
            BotTreeEntries.recoveryOptions(2, entries, groups), BotTreeEntries.recoveryOptions(3, entries, groups), alerts, restarts,
            () -> botSlot.botContext() == null ? RestartLimit.STOP : botSlot.botContext().config().restartLimit());
        List<HookEntry> candidate = new ArrayList<>(hooks.entries());
        candidate.addAll(mainEntries);
        TreeValidator.validate(candidate);
        TreeValidator.validate(ReactiveSelector.hooks(candidate.stream().map(HookEntry::guard).toArray(Node[]::new)), nextRecovery);
        botSlot.botOwner(context.owner());
        recoveryGroups = List.copyOf(groups);
        hooks.recovery(nextRecovery);
        mainEntries.forEach(hooks::insert);
        hooks.applyPendingChanges(ctx, true);
        plugins.applyPendingCleanup();
        recovery = nextRecovery;
        root = new TreeRoot(ctx, hooks, recovery);
        botSlot.bot(next);
        botSlot.botContext(context);
        botSlot.stats(persistence.statsFor(next));
        botSlot.stats().startSession();
        persistence.beginLoad(next, context);
        ctx.botStats(botSlot.stats());
        ctx.monitor().configure(context.config().progress());
        ctx.resetSeries();
        diagnostics.markEvidenceBaseline();
        routines.onInstall();
        botSlot.lifecycleBot(next);
        callBot(Callback.START, () -> next.onStart(context));
        root.start();
        ctx.event(hooks.build(), Kind.BOT, null, reason, next.description());
        ctx.end();
    }

    public void stopBot(ExitReason reason, String detail) {
        stopBot(reason, detail, false);
    }

    public void stopBot(ExitReason reason, String detail, boolean disconnect) {
        Objects.requireNonNull(reason);
        Objects.requireNonNull(detail);
        if (callback == Callback.STOP) return;
        pending.clear();
        if (ticking || callback != Callback.NONE) pending.addLast(() -> stopNow(reason, detail, disconnect));
        else stopNow(reason, detail, disconnect);
    }

    private void stopNow(ExitReason reason, String detail) {
        stopNow(reason, detail, false);
    }

    private void stopNow(ExitReason reason, String detail, boolean disconnect) {
        if (botSlot.bot() == null) return;
        try {
            if (disconnect) root.requestStop(reason, detail, true);
            else root.stop(reason, detail);
            ctx.end();
        } catch (RuntimeException ex) {
            root.fault(ex);
        }
        if (root.state() == RootState.STOPPED) finishStop();
    }

    public void tick() {
        tick(sensors);
    }

    public void tick(Sensors capturedSensors) {
        Objects.requireNonNull(capturedSensors);
        tickCaptured(() -> capturedSensors);
    }

    public void tickCaptured(Supplier<Sensors> capture) {
        tickCaptured(capture, null);
    }

    public void tickCaptured(Supplier<Sensors> capture, BooleanSupplier sampleValidity) {
        Objects.requireNonNull(capture);
        if (!running() && !suspended()) return;
        if (ticking) throw new IllegalStateException("reentrant engine tick");
        ticking = true;
        long started = System.nanoTime();
        ctx.monitor().sampleValidity(sampleValidity);
        try {
            try {
                clock.advance();
                Sensors capturedSensors = Objects.requireNonNull(capture.get(), "sensor capture returned null");
                ctx.bb().world(persistence.storeAbsent() ? capturedSensors.dimensionKey() + "/" + capturedSensors.worldId() + "/" + capturedSensors.playerId() : persistence.worldKey());
                ctx.begin(capturedSensors);
                MemoryLoadResult memory = persistence.loadMemory();
                if (memory.stops()) stopNow(memory.stopReason(), memory.stopDetail());
                if (!memory.ready()) { root.sessionCause("loading persistent world"); ctx.end(); return; }
                if (suspended()) {
                    if (connectionPhase != ConnectionPhase.CONNECTED) { root.sessionCause("waiting for GameJoined"); ctx.end(); return; }
                    ResumeGate.Decision decision = routines.session().resume(capturedSensors, clock.nowMs());
                    root.sessionCause(decision.cause());
                    if (decision.state() == ResumeGate.State.STOP || decision.state() == ResumeGate.State.DEAD) {
                        stopNow(decision.state() == ResumeGate.State.DEAD ? ExitReason.DEAD : ExitReason.STOPPED, decision.cause());
                    } else if (decision.state() == ResumeGate.State.READY) {
                        ctx.bb().restoreOwner(botSlot.botOwner());
                        ctx.resetSeries();
                        callBot(Callback.RESUME, () -> botSlot.bot().onResume(botSlot.botContext()));
                        root.resumeSession();
                        ctx.event(hooks.build(), Kind.BOT, null, TraceReasons.RECONNECTED, "RESUME gate=ok");
                    }
                    ctx.end();
                    return;
                }
                plugins.pulse();
                long activeBefore = clock.activeMs();
                try {
                    root.tick(capturedSensors);
                } finally {
                    if (botSlot.stats() != null) {
                        botSlot.stats().sampleTime(clock.activeMs() - activeBefore, ctx.executedHook());
                        if (root.state() == RootState.PAUSED) botSlot.stats().samplePause(clock.activeGapMs(), ctx.executedHook() != null ? ctx.executedHook()
                            : ctx.gates().active().isEmpty() ? Hook.BOT_PRE : ctx.gates().active().getFirst().hook());
                    }
                }
                plugins.applyPendingCleanup();
                if (running()) {
                    while (!pending.isEmpty()) pending.removeFirst().run();
                }
                hooks.applyPendingChanges(ctx);
                plugins.applyPendingCleanup();
                ctx.end();
                ctx.outputs().flush(ctx.tick());
                persistence.saveIfDue();
            } catch (RuntimeException ex) {
                pending.clear();
                root.fault(ex);
            }
            if (root.state() == RootState.STOPPED) {
                pending.clear();
                finishStop();
            }
        } finally {
            ctx.monitor().sampleValidity(null);
            diagnostics.recordTick(started);
            ticking = false;
        }
    }

    private void finishStop() {
        StopReport report = root.stopReport().orElseThrow();
        if (announced == report) return;
        Bot ending = botSlot.lifecycleBot();
        botSlot.lifecycleBot(null);
        if (ending != null) {
            StopReport callbackReport = report;
            try {
                callBot(Callback.STOP, () -> ending.onStop(callbackReport));
            } catch (RuntimeException ex) {
                root.fault(ex);
                report = root.stopReport().orElseThrow();
            }
        }
        try {
            for (ReactiveSelector group : recoveryGroups) group.detachForRebuild(Set.copyOf(group.children()));
            recoveryGroups = List.of();
            BotCleanup.remove(ctx, hooks, botSlot.botOwner());
            plugins.applyPendingCleanup();
            botSlot.botOwner(null);
            ctx.end();
        } catch (RuntimeException ex) {
            root.fault(ex);
            report = root.stopReport().orElseThrow();
        }
        routines.onUninstall(report);
        if (botSlot.stats() != null) botSlot.stats().stopped(report.reason());
        persistence.persist();
        announced = report;
        stopped.accept(report);
    }

    private void callBot(Callback call, Runnable work) {
        if (callback != Callback.NONE) throw new IllegalStateException("reentrant bot callback");
        callback = call;
        ctx.stopReportHandler((reason, detail, disconnect) -> stopBot(reason, detail, disconnect));
        try {
            work.run();
        } finally {
            ctx.stopReportHandler((reason, detail, disconnect) -> root.requestStop(reason, detail, disconnect));
            callback = Callback.NONE;
        }
    }

    private enum Callback {
        NONE, START, STOP, RESUME
    }

    public void persistence(PersistentStore store, ResumeGate gate) {
        if (botSlot.bot() != null) throw new IllegalStateException("connect persistence before starting");
        persistence.connect(store);
        routines.session().connect(gate);
    }

    public void botSession(Consumer<String> session) {
        if (botSlot.bot() != null) throw new IllegalStateException("connect bot sessions before starting");
        botSession = Objects.requireNonNull(session);
    }

    public void bindWorld(String key) {
        if (running() && !persistence.worldKey().equals(key)) throw new IllegalStateException("world must be stopped before rebinding");
        persistence.bind(key);
    }

    public String worldKey() { return persistence.worldKey(); }
    public boolean suspended() { return root.state() == RootState.SUSPENDED; }

    public boolean landingToStop() { return root.landingToStop(); }

    public void requestStop(ExitReason reason, String detail, Sensors sensors) {
        ctx.begin(sensors);
        root.requestStop(reason, detail);
        ctx.end();
        if (root.state() == RootState.STOPPED) finishStop();
    }

    public Map<Key<?>, Object> durableMemory(String owner) {
        return persistence.durableMemory(owner);
    }

    public void editDurableMemory(String key, String owner, Consumer<TickContext> update) {
        Objects.requireNonNull(key);
        Objects.requireNonNull(owner);
        Objects.requireNonNull(update);
        if ((running() || suspended()) && owner.equals(botSlot.botOwner())) {
            throw new IllegalStateException("Stop the bot before editing its durable memory");
        }
        persistence.editDurableMemory(key, owner, update);
    }

    public void disconnected() {
        if (suspended() || botSlot.bot() == null || !running()) return;
        if (!botSlot.bot().config().resumeAfterReconnect()) { stopBot(ExitReason.DISCONNECTED, "Game session ended"); return; }
        pending.clear();
        persistence.persist();
        root.suspendSession();
        if (root.state() == RootState.STOPPED) {
            finishStop();
            return;
        }
        connectionPhase = ConnectionPhase.DISCONNECTED;
        ctx.bb().removeOwner(botSlot.botOwner());
        routines.session().worldLost();
        persistence.reloadMemory(botSlot.botOwner());
        ctx.event(hooks.build(), Kind.BOT, null, "suspended", "disconnected; all outputs released");
        ctx.end();
    }

    public void joined() { if (suspended()) { connectionPhase = ConnectionPhase.CONNECTED; routines.session().worldLost(); } }

    private enum ConnectionPhase { CONNECTED, DISCONNECTED }

    public void tickPost() {
        if (!running()) return;
        try { root.tickPost(); ctx.end(); }
        catch (RuntimeException ex) { fault(ex); }
    }

    public EngineSnapshot snapshot() {
        return diagnostics.snapshot(root, recovery);
    }

    public LegacyGates gates() {
        return ctx.gates();
    }

    public BotStats stats() {
        return botSlot.stats();
    }

    public void resetStats() {
        persistence.resetStats();
    }

    public void registerSharedOwner(String owner) {
        persistence.registerSharedOwner(owner);
    }

    public void registerRoutine(Routine routine) {
        routines.registerRoutine(routine);
    }

    public void selectRoutine(Hook slot, String name) {
        routines.queueSelection(slot, name);
        if (!running() && !ticking) routines.applyIdleSelection();
    }

    public List<String> routineStatus() {
        return routines.routineStatus();
    }

    public List<String> why() {
        return diagnostics.why(root);
    }

    public List<Routine> routines() {
        return routines.all();
    }

    public void flightKeeper(Node keepFlying) {
        routines.flightKeeper(keepFlying);
    }

    public void advanceNativeOutputs() {
        ctx.outputs().advanceNative();
        ctx.end();
    }

    public PluginRegistry plugins() {
        return plugins;
    }

    public BotRegistry bots() {
        return bots;
    }

    public Outputs outputs() {
        return ctx.outputs();
    }

    public Leases leases() {
        return ctx.leases();
    }

    public LiveWorldBot liveBot() {
        return botSlot.bot() instanceof LiveWorldBot live ? live : null;
    }

    public String botName() {
        return botSlot.bot() == null ? "none" : botSlot.bot().name();
    }

    public void fault(RuntimeException failure) {
        Objects.requireNonNull(failure);
        pending.clear();
        root.fault(failure);
        if (root.state() == RootState.STOPPED) finishStop();
    }

    private boolean running() {
        return root.state() == RootState.RUNNING || root.state() == RootState.PAUSED;
    }
}
