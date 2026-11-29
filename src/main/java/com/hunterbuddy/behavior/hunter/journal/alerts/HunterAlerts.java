package com.hunterbuddy.behavior.hunter.journal.alerts;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteEnd;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import java.util.Objects;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HunterAlerts {
    static final int STAGE_FAILURES = 10;
    private static final String STAGE_PREFIX = "STAGE_FAILED:";
    private static final String TAG_MARK = "#";
    private static final String UNKNOWN = "unknown";
    private static final String BUDGET_PREFIX = "STAGE_BUDGET:";
    private static final long NO_RUN = 0L;
    private static final Logger LOG = LoggerFactory.getLogger(HunterAlerts.class);

    private record Context(Supplier<HunterAlertSink> sink, long run) {}

    private static volatile Context context;
    static volatile LongSupplier clock = System::currentTimeMillis;

    private HunterAlerts() {}

    public static void beginRun(HunterSettings settings, long run) { context = new Context(() -> sink(settings), run); }

    static void beginRun(HunterAlertSink sink, long run) { context = new Context(() -> sink, run); }

    public static void endRun() { context = null; }

    public static long currentRun() {
        Context bound = context;
        return bound == null ? NO_RUN : bound.run();
    }

    public static void budgetRefused(String stage, String tag) {
        Context bound = context;
        long run = bound == null ? NO_RUN : bound.run();
        boolean opened = HunterAnomalies.incident(BUDGET_PREFIX + stage + TAG_MARK + tag, run, HunterAnomaly.Level.WARNING,
            "Stage " + stage + ": failure notes refused, start budget exhausted", clock.getAsLong());
        if (bound != null) deliver(bound.sink().get(), opened, "Stage budget exhausted", "Stage " + stage + " start budget exhausted",
            "failure notes are refused until progress is accepted", HunterAlerts::state);
    }

    public static void stageFailed(HunterSettings settings, long run, String tag, String stage, String code, String reason) {
        stageFailed(sink(settings), run, tag, stage, code, reason, clock.getAsLong());
    }

    static void stageFailed(HunterAlertSink sink, long run, String tag, String stage, String code, String reason, long nowMs) {
        report(sink, STAGE_PREFIX + stage + ":" + code + TAG_MARK + tag, run, HunterAnomaly.Level.WARNING, "Stage stuck",
            "Stage " + stage + " keeps failing with " + code, reason, HunterAlerts::state, STAGE_FAILURES, nowMs);
    }

    public static void stageRecovered(String tag) { HunterAnomalies.recovered(TAG_MARK + tag, clock.getAsLong()); }

    public static void resumeCleanupSkipped(HunterSettings settings, long run, String reason) {
        announce(sink(settings), "RESUME_CLEANUP:" + reason, run, HunterAnomaly.Level.WARNING, "Regear box not stored", "Resume cleanup skipped", reason, HunterAlerts::state, clock.getAsLong());
    }

    public static boolean afloatStuck(HunterSettings settings, long run) { return afloatStuck(sink(settings), run, clock.getAsLong()); }

    static boolean afloatStuck(HunterAlertSink sink, long run, long nowMs) {
        return report(sink, "AFLOAT_STUCK", run, HunterAnomaly.Level.WARNING, "Bot stuck under water", "Submerged at the end of the run",
            "no way up for more than 30 seconds", HunterAlerts::state, 1, nowMs);
    }

    public static boolean sessionEnd(HunterSettings settings, long run, HunterRouteEnd end) { return sessionEnd(sink(settings), run, end, clock.getAsLong()); }

    static boolean sessionEnd(HunterAlertSink sink, long run, HunterRouteEnd end, long nowMs) {
        boolean found = isDiscovery(end);
        return report(sink, "END:" + end.kind(), run, endLevel(end), found ? "Discovery confirmed" : "Session ended", found ? "Site found" : "Run ended: " + end.kind(),
            end.reason(), HunterAlerts::state, 1, nowMs);
    }

    public static void stopOnFault(HunterSettings settings, ExitReason reason, String detail) {
        stopOnFault(sink(settings), currentRun(), reason, detail, clock.getAsLong());
    }

    static void stopOnFault(HunterAlertSink sink, long run, ExitReason reason, String detail, long nowMs) {
        if (reason != ExitReason.FAULT && reason != ExitReason.FAILED) return;
        announce(sink, "STOP:" + reason, run, HunterAnomaly.Level.STOP, reason == ExitReason.FAULT ? "Bot stopped on a fault" : "Bot stopped on a failure",
            "Stopped: " + reason, detail, HunterAlerts::state, nowMs);
    }

    static boolean isDiscovery(HunterRouteEnd end) { return end.kind() == HunterRouteEnd.Kind.FOUND; }

    static HunterAnomaly.Level endLevel(HunterRouteEnd end) { return isDiscovery(end) ? HunterAnomaly.Level.NOTICE : HunterAnomaly.Level.STOP; }

    static boolean report(HunterAlertSink sink, String code, long run, HunterAnomaly.Level level, String title, String event, String reason, Supplier<String> state, int threshold, long nowMs) {
        boolean due = HunterAnomalies.note(code, run, level, event + ": " + reason, nowMs, threshold);
        deliver(sink, due, title, event, reason, state);
        return due;
    }

    static void announce(HunterAlertSink sink, String code, long run, HunterAnomaly.Level level, String title, String event, String reason, Supplier<String> state, long nowMs) {
        deliver(sink, HunterAnomalies.event(code, run, level, event + ": " + reason, nowMs), title, event, reason, state);
    }

    private static void deliver(HunterAlertSink sink, boolean due, String title, String event, String reason, Supplier<String> state) {
        if (!due) return;
        try {
            sink.send(title, HunterAlertText.clean("Event: " + event + "\nReason: " + reason + "\nState: " + state.get()));
        } catch (RuntimeException ex) {
            LOG.error("[HB] alert not sent: {}", title, ex);
        }
    }

    private static HunterAlertSink sink(HunterSettings settings) { return (title, body) -> new HunterDiscordSink(settings::alertWebhook).send(title, body); }

    private static String state() {
        try {
            return Objects.toString(HunterActivity.current().action(), UNKNOWN);
        } catch (RuntimeException ex) {
            return UNKNOWN;
        }
    }
}
