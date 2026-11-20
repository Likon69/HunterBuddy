package com.hunterbuddy.behavior.routine;

import com.hunterbuddy.behavior.bot.RestartLimit;
import com.hunterbuddy.behavior.core.runtime.RestartBudget;
import com.hunterbuddy.behavior.hooks.Hook;
import com.hunterbuddy.behavior.hooks.HookEntry;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.recovery.SafeRestart;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import meteordevelopment.meteorclient.settings.SettingGroup;

public final class IdleRoutine extends CoreRoutine {
    private final Consumer<String> alert;
    private final RestartBudget restarts;
    private final Supplier<RestartLimit> limit;

    public IdleRoutine(Consumer<String> alert, RestartBudget restarts, Supplier<RestartLimit> limit) {
        super("idle", Hook.IDLE);
        this.alert = Objects.requireNonNull(alert);
        this.restarts = Objects.requireNonNull(restarts);
        this.limit = Objects.requireNonNull(limit);
    }

    @Override
    public void onRegister(SettingGroup settings) {
        Objects.requireNonNull(settings);
    }

    @Override
    protected List<HookEntry> buildEntries(RoutineContext context) {
        return List.of(entry(new Condition("fallback", sensors -> true), new SafeRestart(alert, restarts, limit)));
    }

    @Override
    protected String readyDetail() {
        return "safe idle; restarts=" + restarts.count();
    }
}
