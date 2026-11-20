package com.hunterbuddy.behavior.core.engine;

import com.hunterbuddy.behavior.core.runtime.BotCleanup;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Recovery;
import com.hunterbuddy.behavior.core.runtime.RestartBudget;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.core.runtime.TreeRoot;
import com.hunterbuddy.behavior.core.runtime.TreeValidator;

import com.hunterbuddy.behavior.bot.Bot;
import com.hunterbuddy.behavior.bot.BotContext;
import com.hunterbuddy.behavior.bot.BotRegistry;
import com.hunterbuddy.behavior.bot.RestartLimit;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.RootState;
import com.hunterbuddy.behavior.core.result.StopReport;
import com.hunterbuddy.behavior.hooks.Hook;
import com.hunterbuddy.behavior.hooks.HookEntry;
import com.hunterbuddy.behavior.hooks.TreeHooks;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.plugin.PluginRegistry;
import com.hunterbuddy.behavior.trace.Kind;
import com.hunterbuddy.behavior.trace.TraceReasons;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

final class EngineBotLifecycle {
    enum Callback {
        NONE, START, STOP, RESUME
    }

    private final TickContext ctx;
    private final TreeHooks hooks;
    private final PluginRegistry plugins;
    private final BotRegistry bots;
    private final EnginePersistence persistence;
    private final EngineBotSlot botSlot;
    private final EngineRoutines routines;
    private final EngineDiagnostics diagnostics;
    private final RestartBudget restarts;
    private final Consumer<String> alerts;
    private final Consumer<StopReport> stopped;
    private final EnginePending pending;
    private final EngineTicking ticking;
    private Consumer<String> botSession = name -> {};
    private Recovery recovery;
    private TreeRoot root;
    private List<ReactiveSelector> recoveryGroups = List.of();
    private Callback callback = Callback.NONE;
    private StopReport announced;

    EngineBotLifecycle(TickContext ctx, TreeHooks hooks, PluginRegistry plugins, BotRegistry bots, EnginePersistence persistence, EngineBotSlot botSlot,
                       EngineRoutines routines, EngineDiagnostics diagnostics, RestartBudget restarts, Consumer<String> alerts, Consumer<StopReport> stopped,
                       EnginePending pending, EngineTicking ticking) {
        this.ctx = ctx;
        this.hooks = hooks;
        this.plugins = plugins;
        this.bots = bots;
        this.persistence = persistence;
        this.botSlot = botSlot;
        this.routines = routines;
        this.diagnostics = diagnostics;
        this.restarts = restarts;
        this.alerts = alerts;
        this.stopped = stopped;
        this.pending = pending;
        this.ticking = ticking;
        recovery = new Recovery(new Fail(FailureCode.NO_OPTION, "no simulated alternative"), new Succeed(), alerts, restarts, () -> RestartLimit.STOP);
        root = new TreeRoot(ctx, hooks, recovery);
    }

    TreeRoot root() {
        return root;
    }

    Recovery recovery() {
        return recovery;
    }

    void botSession(Consumer<String> session) {
        botSession = session;
    }

    boolean running() {
        return root.state() == RootState.RUNNING || root.state() == RootState.PAUSED;
    }

    boolean suspended() {
        return root.state() == RootState.SUSPENDED;
    }

    boolean landingToStop() {
        return root.landingToStop();
    }

    void startBot(Bot next) {
        checkBot(next);
        if (running() || suspended()) throw new IllegalStateException("TreeJava is already running; use switch");
        if (ticking.active() || callback != Callback.NONE) throw new IllegalStateException("cannot start during an engine tick or bot callback");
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

    void switchBot(Bot next, String key) {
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
        if (suspended() && !ticking.active() && callback == Callback.NONE) while (!pending.isEmpty()) pending.removeFirst().run();
    }

    void bindWorld(String key) {
        if (running() && !persistence.worldKey().equals(key)) throw new IllegalStateException("world must be stopped before rebinding");
        persistence.bind(key);
    }

    void stopBot(ExitReason reason, String detail) {
        stopBot(reason, detail, false);
    }

    void stopBot(ExitReason reason, String detail, boolean disconnect) {
        Objects.requireNonNull(reason);
        Objects.requireNonNull(detail);
        if (callback == Callback.STOP) return;
        pending.clear();
        if (ticking.active() || callback != Callback.NONE) pending.addLast(() -> stopNow(reason, detail, disconnect));
        else stopNow(reason, detail, disconnect);
    }

    void requestStop(ExitReason reason, String detail, Sensors sensors) {
        ctx.begin(sensors);
        root.requestStop(reason, detail);
        ctx.end();
        if (root.state() == RootState.STOPPED) finishStop();
    }

    void fault(RuntimeException failure) {
        Objects.requireNonNull(failure);
        pending.clear();
        root.fault(failure);
        if (root.state() == RootState.STOPPED) finishStop();
    }

    void stopNow(ExitReason reason, String detail) {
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

    void finishStop() {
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

    void callBot(Callback call, Runnable work) {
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
}
