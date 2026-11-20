package com.hunterbuddy.behavior.core.engine;

import com.hunterbuddy.behavior.core.runtime.Clock;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.RootState;
import com.hunterbuddy.behavior.hooks.Hook;
import com.hunterbuddy.behavior.hooks.TreeHooks;
import com.hunterbuddy.behavior.mc.runtime.ResumeGate;
import com.hunterbuddy.behavior.plugin.PluginRegistry;
import com.hunterbuddy.behavior.trace.Kind;
import com.hunterbuddy.behavior.trace.TraceReasons;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

final class EngineTick {
    private final Clock clock;
    private final TickContext ctx;
    private final TreeHooks hooks;
    private final PluginRegistry plugins;
    private final Sensors sensors;
    private final EnginePending pending;
    private final EngineBotSlot botSlot;
    private final EnginePersistence persistence;
    private final EngineRoutines routines;
    private final EngineDiagnostics diagnostics;
    private final EngineTicking ticking;
    private final EngineConnection connection;
    private final EngineBotLifecycle lifecycle;

    EngineTick(Clock clock, TickContext ctx, TreeHooks hooks, PluginRegistry plugins, Sensors sensors, EnginePending pending, EngineBotSlot botSlot,
               EnginePersistence persistence, EngineRoutines routines, EngineDiagnostics diagnostics, EngineTicking ticking, EngineConnection connection,
               EngineBotLifecycle lifecycle) {
        this.clock = clock;
        this.ctx = ctx;
        this.hooks = hooks;
        this.plugins = plugins;
        this.sensors = sensors;
        this.pending = pending;
        this.botSlot = botSlot;
        this.persistence = persistence;
        this.routines = routines;
        this.diagnostics = diagnostics;
        this.ticking = ticking;
        this.connection = connection;
        this.lifecycle = lifecycle;
    }

    void tick() {
        tick(sensors);
    }

    void tick(Sensors capturedSensors) {
        Objects.requireNonNull(capturedSensors);
        tickCaptured(() -> capturedSensors);
    }

    void tickCaptured(Supplier<Sensors> capture) {
        tickCaptured(capture, null);
    }

    void tickCaptured(Supplier<Sensors> capture, BooleanSupplier sampleValidity) {
        Objects.requireNonNull(capture);
        if (!lifecycle.running() && !lifecycle.suspended()) return;
        if (ticking.active()) throw new IllegalStateException("reentrant engine tick");
        ticking.enter();
        long started = System.nanoTime();
        ctx.monitor().sampleValidity(sampleValidity);
        try {
            try {
                if (!captureAndTick(capture)) return;
            } catch (RuntimeException ex) {
                pending.clear();
                lifecycle.root().fault(ex);
            }
            if (lifecycle.root().state() == RootState.STOPPED) {
                pending.clear();
                lifecycle.finishStop();
            }
        } finally {
            ctx.monitor().sampleValidity(null);
            diagnostics.recordTick(started);
            ticking.leave();
        }
    }

    private boolean captureAndTick(Supplier<Sensors> capture) {
        clock.advance();
        Sensors capturedSensors = Objects.requireNonNull(capture.get(), "sensor capture returned null");
        ctx.bb().world(persistence.storeAbsent() ? capturedSensors.dimensionKey() + "/" + capturedSensors.worldId() + "/" + capturedSensors.playerId() : persistence.worldKey());
        ctx.begin(capturedSensors);
        MemoryLoadResult memory = persistence.loadMemory();
        if (memory.stops()) lifecycle.stopNow(memory.stopReason(), memory.stopDetail());
        if (!memory.ready()) { lifecycle.root().sessionCause("loading persistent world"); ctx.end(); return false; }
        if (lifecycle.suspended()) {
            resumeSuspended(capturedSensors);
            return false;
        }
        plugins.pulse();
        tickRoot(capturedSensors);
        plugins.applyPendingCleanup();
        if (lifecycle.running()) {
            while (!pending.isEmpty()) pending.removeFirst().run();
        }
        hooks.applyPendingChanges(ctx);
        plugins.applyPendingCleanup();
        ctx.end();
        ctx.outputs().flush(ctx.tick());
        persistence.saveIfDue();
        return true;
    }

    private void resumeSuspended(Sensors capturedSensors) {
        if (!connection.connected()) { lifecycle.root().sessionCause("waiting for GameJoined"); ctx.end(); return; }
        ResumeGate.Decision decision = routines.session().resume(capturedSensors, clock.nowMs());
        lifecycle.root().sessionCause(decision.cause());
        if (decision.state() == ResumeGate.State.STOP || decision.state() == ResumeGate.State.DEAD) {
            lifecycle.stopNow(decision.state() == ResumeGate.State.DEAD ? ExitReason.DEAD : ExitReason.STOPPED, decision.cause());
        } else if (decision.state() == ResumeGate.State.READY) {
            ctx.bb().restoreOwner(botSlot.botOwner());
            ctx.resetSeries();
            lifecycle.callBot(EngineBotLifecycle.Callback.RESUME, () -> botSlot.bot().onResume(botSlot.botContext()));
            lifecycle.root().resumeSession();
            ctx.event(hooks.build(), Kind.BOT, null, TraceReasons.RECONNECTED, "RESUME gate=ok");
        }
        ctx.end();
        return;

    }

    private void tickRoot(Sensors capturedSensors) {
        long activeBefore = clock.activeMs();
        try {
            lifecycle.root().tick(capturedSensors);
        } finally {
            if (botSlot.stats() != null) {
                botSlot.stats().sampleTime(clock.activeMs() - activeBefore, ctx.executedHook());
                if (lifecycle.root().state() == RootState.PAUSED) botSlot.stats().samplePause(clock.activeGapMs(), pausedHook());
            }
        }
    }

    void tickPost() {
        if (!lifecycle.running()) return;
        try { lifecycle.root().tickPost(); ctx.end(); }
        catch (RuntimeException ex) { lifecycle.fault(ex); }
    }

    private Hook pausedHook() {
        if (ctx.executedHook() != null) return ctx.executedHook();
        if (ctx.gates().active().isEmpty()) return Hook.BOT_PRE;
        return ctx.gates().active().getFirst().hook();
    }

}
