package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalMaterials;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegearFeasibility;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

public final class HunterObsidianHold {
    public enum Kind { PROCEED, HOLD, REFUSE }

    public record Verdict(Kind kind, String reason) {}

    private static final String TIMEOUT = "regear-timeout";
    private static final String IMPOSSIBLE = "regear-impossible";
    private static final int RETRIES_ALLOWED = 3;
    private static final long MILLIS_PER_SECOND = 1000;
    private static final Verdict PROCEED = new Verdict(Kind.PROCEED, null);
    private static final Verdict HOLD = new Verdict(Kind.HOLD, "regear-for-obsidian");

    private final Supplier<String> regearBlocker;
    private final IntSupplier failureCount;
    private final Supplier<String> lastFailedStep;
    private int arrivalCount;
    private Verdict current = PROCEED;
    private Verdict refusal;
    private long heldSince = -1;
    private boolean noted;
    private String waiting;
    private String waitingNoted;

    public HunterObsidianHold(HunterRegear regear) {
        this(() -> HunterRegearFeasibility.blocker(regear), regear::failureCount, regear::lastFailedStep);
    }

    public HunterObsidianHold(Supplier<String> regearBlocker, IntSupplier failureCount, Supplier<String> lastFailedStep) {
        this.regearBlocker = regearBlocker;
        this.failureCount = failureCount;
        this.lastFailedStep = lastFailedStep;
    }

    public Verdict current() { return current; }

    public void observe(HunterPlayerView player, HunterSettings settings, String server, HunterDimension here, Consumer<String> log) {
        observe(HunterMapOrders.portalCrossingPending(server, here), HunterPortalMaterials.obsidianRefusal(player, settings) != null, System.currentTimeMillis(),
            limitMs(settings.integer("regear-retry-seconds"), settings.integer("regear-seconds")));
        logHeld(HunterMapOrders.crossSelectionPending(server), log);
    }

    public void logHeld(boolean selectionPending, Consumer<String> log) {
        if (current.kind() == Kind.HOLD && selectionPending && noteHeldOnce()) log.accept("MAP_ORDER kind=cross-selection state=held reason=regear-for-obsidian");
        if (waiting != null && !waiting.equals(waitingNoted)) {
            waitingNoted = waiting;
            log.accept("MAP_ORDER state=waiting reason=" + waiting + " action=" + (waiting.startsWith(IMPOSSIBLE) ? "wait-without-regear" : "obsidian-regear-again"));
        }
    }

    public void observe(boolean crossingOrderPending, boolean obsidianShort, long nowMs, long limitMs) {
        if (!crossingOrderPending || !obsidianShort) {
            clear();
            current = PROCEED;
            return;
        }
        if (refusal != null) {
            current = refusal;
            return;
        }
        if (heldSince < 0) {
            heldSince = nowMs;
            arrivalCount = failureCount.getAsInt();
        }
        String blocker = regearBlocker.get();
        if (blocker == null && siteFailedSinceArrival()) blocker = HunterRegearFeasibility.NO_SITE;
        Verdict verdict = decide(true, blocker, nowMs - heldSince, limitMs);
        waiting = verdict.kind() == Kind.REFUSE ? verdict.reason() : null;
        current = waiting == null ? verdict : HOLD;
    }

    public void refuse(String reason) {
        refusal = new Verdict(Kind.REFUSE, reason);
        current = refusal;
    }

    public void consumed() {
        clear();
        current = PROCEED;
    }

    public boolean noteHeldOnce() {
        if (noted) return false;
        noted = true;
        return true;
    }

    private boolean siteFailedSinceArrival() {
        return failureCount.getAsInt() != arrivalCount && HunterRegearFeasibility.siteStep(lastFailedStep.get());
    }

    private void clear() {
        refusal = null;
        waiting = null;
        waitingNoted = null;
        heldSince = -1;
        noted = false;
    }

    public static long limitMs(int retrySeconds, int regearSeconds) { return (RETRIES_ALLOWED * (long) retrySeconds + regearSeconds) * MILLIS_PER_SECOND; }

    public static Verdict decide(boolean obsidianShort, String regearBlocker, long heldMs, long limitMs) {
        if (!obsidianShort) return PROCEED;
        if (regearBlocker != null) return new Verdict(Kind.REFUSE, IMPOSSIBLE + ": " + regearBlocker);
        if (heldMs > limitMs) return new Verdict(Kind.REFUSE, TIMEOUT + ": the regear did not bring the obsidian back in time");
        return HOLD;
    }
}
