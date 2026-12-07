package com.hunterbuddy.behavior.core.engine;

import com.hunterbuddy.behavior.core.result.RootState;
import com.hunterbuddy.behavior.core.runtime.Blackboard;
import com.hunterbuddy.behavior.core.runtime.Clock;
import com.hunterbuddy.behavior.core.runtime.InitialSensors;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.RestartBudget;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;

import com.hunterbuddy.behavior.bot.Bot;
import com.hunterbuddy.behavior.bot.BotRegistry;
import com.hunterbuddy.behavior.bot.BotStats;
import com.hunterbuddy.behavior.bot.LiveWorldBot;
import com.hunterbuddy.behavior.hooks.Hook;
import com.hunterbuddy.behavior.hooks.TreeHooks;
import com.hunterbuddy.behavior.mc.runtime.ResumeGate;
import com.hunterbuddy.behavior.persist.PersistentStore;
import com.hunterbuddy.behavior.plugin.PluginRegistry;
import com.hunterbuddy.behavior.resource.Leases;
import com.hunterbuddy.behavior.resource.LegacyGates;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.resource.ResourceArbiter;
import com.hunterbuddy.behavior.routine.Routine;
import com.hunterbuddy.behavior.trace.RingSink;
import com.hunterbuddy.behavior.trace.Trace;
import com.hunterbuddy.behavior.trace.TraceSink;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.progress.ProgressPolicy;
import com.hunterbuddy.behavior.core.result.StopReport;

public final class BehaviorEngine {
    private final TickContext ctx;
    private final TreeHooks hooks;
    private final RestartBudget restarts = new RestartBudget();
    private final PluginRegistry plugins;
    private final BotRegistry bots = new BotRegistry();
    private final RingSink ring = new RingSink();
    private final EnginePending pending = new EnginePending();
    private final Sensors sensors = InitialSensors.idle();
    private final EngineBotSlot botSlot = new EngineBotSlot();
    private final EnginePersistence persistence;
    private final EngineRoutines routines;
    private final EngineDiagnostics diagnostics;
    private final EngineTicking ticking = new EngineTicking();
    private final EngineBotLifecycle lifecycle;
    private final EngineConnection connection;
    private final EngineTick engineTick;

    public BehaviorEngine(Clock clock, Consumer<StopReport> stopped, Consumer<String> alerts, TraceSink... sinks) {
        Objects.requireNonNull(clock);
        Objects.requireNonNull(stopped);
        Objects.requireNonNull(alerts);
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
        lifecycle = new EngineBotLifecycle(ctx, hooks, plugins, bots, persistence, botSlot, routines, diagnostics, restarts, alerts, stopped, pending, ticking);
        connection = new EngineConnection(ctx, hooks, botSlot, persistence, routines, pending, lifecycle);
        engineTick = new EngineTick(clock, ctx, hooks, plugins, sensors, pending, botSlot, persistence, routines, diagnostics, ticking, connection, lifecycle);
    }

    public void startBot(Bot next) {
        lifecycle.startBot(next);
    }

    public void switchBot(Bot next) {
        switchBot(next, persistence.worldKey());
    }

    public void switchBot(Bot next, String key) {
        lifecycle.switchBot(next, key);
    }

    public void stopBot(ExitReason reason, String detail) {
        lifecycle.stopBot(reason, detail);
    }

    public void stopBot(ExitReason reason, String detail, boolean disconnect) {
        lifecycle.stopBot(reason, detail, disconnect);
    }

    public void tick() {
        engineTick.tick();
    }

    public void tick(Sensors capturedSensors) {
        engineTick.tick(capturedSensors);
    }

    public void tickCaptured(Supplier<Sensors> capture) {
        engineTick.tickCaptured(capture);
    }

    public void tickCaptured(Supplier<Sensors> capture, BooleanSupplier sampleValidity) {
        engineTick.tickCaptured(capture, sampleValidity);
    }

    public void tickPost() {
        engineTick.tickPost();
    }

    public void persistence(PersistentStore store, ResumeGate gate) {
        if (botSlot.bot() != null) throw new IllegalStateException("connect persistence before starting");
        persistence.connect(store);
        routines.session().connect(gate);
    }

    public void botSession(Consumer<String> session) {
        if (botSlot.bot() != null) throw new IllegalStateException("connect bot sessions before starting");
        lifecycle.botSession(Objects.requireNonNull(session));
    }

    public void bindWorld(String key) {
        lifecycle.bindWorld(key);
    }

    public String worldKey() { return persistence.worldKey(); }
    public boolean suspended() { return lifecycle.suspended(); }

    public boolean landingToStop() { return lifecycle.landingToStop(); }

    public RootState rootState() { return lifecycle.root().state(); }

    public void requestStop(ExitReason reason, String detail, Sensors sensors) {
        lifecycle.requestStop(reason, detail, sensors);
    }

    public Map<Key<?>, Object> durableMemory(String owner) {
        return persistence.durableMemory(owner);
    }

    public void editDurableMemory(String key, String owner, Consumer<TickContext> update) {
        Objects.requireNonNull(key);
        Objects.requireNonNull(owner);
        Objects.requireNonNull(update);
        if ((lifecycle.running() || lifecycle.suspended()) && owner.equals(botSlot.botOwner())) {
            throw new IllegalStateException("Stop the bot before editing its durable memory");
        }
        persistence.editDurableMemory(key, owner, update);
    }

    public void disconnected() {
        connection.disconnected();
    }

    public void joined() {
        connection.joined();
    }

    public EngineSnapshot snapshot() {
        return diagnostics.snapshot(lifecycle.root(), lifecycle.recovery());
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
        if (!lifecycle.running() && !ticking.active()) routines.applyIdleSelection();
    }

    public List<String> routineStatus() {
        return routines.routineStatus();
    }

    public List<String> why() {
        return diagnostics.why(lifecycle.root());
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
        lifecycle.fault(failure);
    }
}
