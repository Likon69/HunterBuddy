package com.hunterbuddy.behavior.core.engine;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.RestartBudget;
import com.hunterbuddy.behavior.core.runtime.TickContext;

import com.hunterbuddy.behavior.bot.RestartLimit;
import com.hunterbuddy.behavior.core.result.StopReport;
import com.hunterbuddy.behavior.hooks.Hook;
import com.hunterbuddy.behavior.hooks.TreeHooks;
import com.hunterbuddy.behavior.routine.DeathPolicy;
import com.hunterbuddy.behavior.routine.DeathRoutine;
import com.hunterbuddy.behavior.routine.FlightKeeperRoutine;
import com.hunterbuddy.behavior.routine.IdleRoutine;
import com.hunterbuddy.behavior.routine.Routine;
import com.hunterbuddy.behavior.routine.RoutineContext;
import com.hunterbuddy.behavior.routine.RoutineStatus;
import com.hunterbuddy.behavior.routine.SessionRoutine;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

final class EngineRoutines {
    private final TickContext ctx;
    private final TreeHooks hooks;
    private final EngineBotSlot botSlot;
    private final EnginePending pending;
    private final List<Routine> routines;
    private final Map<Hook, Routine> selectedRoutines = new EnumMap<>(Hook.class);
    private final RoutineContext routineContext;
    private final SessionRoutine session;

    EngineRoutines(TickContext ctx, TreeHooks hooks, Consumer<String> alerts, RestartBudget restarts, EngineBotSlot botSlot,
                   EnginePending pending) {
        this.ctx = ctx;
        this.hooks = hooks;
        this.botSlot = botSlot;
        this.pending = pending;
        session = new SessionRoutine();
        routines = new ArrayList<>(List.of(session, new DeathRoutine(), new IdleRoutine(alerts, restarts,
            () -> botSlot.botContext() == null ? RestartLimit.STOP : botSlot.botContext().config().restartLimit())));
        routineContext = new RoutineContext(ctx,
            () -> botSlot.botContext() == null ? DeathPolicy.STOP : botSlot.botContext().config().deathPolicy());
        for (Routine routine : routines) routine.entries(routineContext).forEach(hooks::insert);
        hooks.applyPendingChanges(ctx, true);
    }

    SessionRoutine session() {
        return session;
    }

    void onInstall() {
        routines.forEach(routine -> routine.onInstall(routineContext));
    }

    void onUninstall(StopReport report) {
        for (Routine routine : routines) routine.onUninstall(report);
    }

    List<RoutineStatus> states() {
        return routines.stream().map(this::routineState).toList();
    }

    private RoutineStatus routineState(Routine routine) {
        if ((routine.slot() == Hook.SURVIVAL || routine.slot() == Hook.COMBAT || routine.slot() == Hook.REGEAR)
            && selectedRoutines.get(routine.slot()) != routine) return new RoutineStatus(routine.name(), routine.slot(), "off", "not selected");
        return routine.status();
    }

    void registerRoutine(Routine routine) {
        if (botSlot.bot() != null) throw new IllegalStateException("register routines before starting");
        if (routines.stream().anyMatch(other -> other.name().equals(routine.name()))) throw new IllegalArgumentException("duplicate routine");
        routines.add(routine);
        selectedRoutines.put(routine.slot(), routine);
        routine.entries(routineContext).forEach(entry -> {
            entry.guard().availableWhen(() -> selectedRoutines.get(routine.slot()) == routine);
            hooks.insert(entry);
        });
        hooks.applyPendingChanges(ctx, true);
    }

    void queueSelection(Hook slot, String name) {
        if (slot != Hook.SURVIVAL && slot != Hook.COMBAT && slot != Hook.REGEAR) throw new IllegalArgumentException("routine slot must be survival, combat or regear");
        Routine next = name.equals("none") ? null : routines.stream().filter(routine -> routine.slot() == slot && routine.name().equals(name))
            .findFirst().orElseThrow(() -> new IllegalArgumentException("unknown routine for " + slot + ": " + name));
        pending.addLast(() -> {
            Routine old = selectedRoutines.get(slot);
            if (old == next) return;
            if (old != null) old.entries(routineContext).forEach(entry -> hooks.remove(entry.owner()));
            if (next == null) selectedRoutines.remove(slot);
            else {
                selectedRoutines.put(slot, next);
                next.entries(routineContext).forEach(hooks::insert);
            }
        });
    }

    void applyIdleSelection() {
        while (!pending.isEmpty()) pending.removeFirst().run();
        hooks.applyPendingChanges(ctx);
        ctx.end();
    }

    List<String> routineStatus() {
        return routines.stream().map(routine -> routine.slot() + " " + routine.name() + " "
            + ((routine.slot() == Hook.SURVIVAL || routine.slot() == Hook.COMBAT || routine.slot() == Hook.REGEAR)
                && selectedRoutines.get(routine.slot()) != routine ? "off" : routine.status().state()) + " | " + routine.status().detail()).toList();
    }

    List<Routine> all() {
        return List.copyOf(routines);
    }

    void flightKeeper(Node keepFlying) {
        if (botSlot.bot() != null || routines.stream().anyMatch(routine -> routine instanceof FlightKeeperRoutine)) {
            throw new IllegalStateException("FlightKeeper must be connected once before starting");
        }
        Routine routine = new FlightKeeperRoutine(keepFlying);
        routine.entries(routineContext).forEach(hooks::insert);
        hooks.applyPendingChanges(ctx, true);
        routines.add(routine);
    }
}
