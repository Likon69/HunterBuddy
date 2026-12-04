package com.hunterbuddy.behavior.hunter.regear.session;

import com.hunterbuddy.behavior.hunter.journal.alerts.HunterAlerts;
import com.hunterbuddy.behavior.hunter.route.composition.HunterFinishRun;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteEnd;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

final class HunterRegearAbandon {
    static final int AFTER_FAILURES = 6;

    private final HunterRunState runState;
    private final HunterSettings settings;
    private final HunterRouteRuntime runtime;
    private final BooleanSupplier minimumCrossed;
    private final Supplier<String> minimumSummary;
    private boolean abandoned;
    private boolean ended;

    HunterRegearAbandon(HunterRunState runState, HunterSettings settings, HunterRouteRuntime runtime, BooleanSupplier minimumCrossed, Supplier<String> minimumSummary) {
        this.runState = runState;
        this.settings = settings;
        this.runtime = runtime;
        this.minimumCrossed = minimumCrossed;
        this.minimumSummary = minimumSummary;
    }

    boolean holds() { return abandoned; }

    void failed(int consecutiveFailures, String reason) {
        if (consecutiveFailures >= AFTER_FAILURES && !abandoned) {
            abandoned = true;
            runtime.log("REGEAR_ABANDONED failures=" + consecutiveFailures + " reason=" + reason);
            HunterAlerts.stageFailed(settings, HunterAlerts.currentRun(), "regear-abandoned", "REGEAR", "ABANDONED", reason);
        }
        watch();
    }

    void watch() {
        if (!abandoned || ended || !minimumCrossed.getAsBoolean()) return;
        ended = true;
        HunterFinishRun.finish(runState, new HunterRouteEnd(HunterRouteEnd.Kind.NO_RESOURCES, "regear abandoned and a supply minimum is crossed: " + minimumSummary.get()));
    }

    void lift() {
        abandoned = false;
        ended = false;
    }
}
