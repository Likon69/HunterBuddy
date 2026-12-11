package com.hunterbuddy.modules.tridentfly;

import baritone.api.BaritoneAPI;

public final class TridentLandingGuard {
    private TridentFlightTrace observedTrace;
    private boolean observedLanding;

    public boolean withdrawIfLanding(boolean baritonePresent, TridentFlightTrace trace, Runnable withdraw) {
        boolean landing = isLanding(baritonePresent);
        observe(trace, landing);
        if (!landing) return false;
        withdraw.run();
        return true;
    }

    private boolean isLanding(boolean baritonePresent) {
        if (!baritonePresent) return false;
        try {
            var process = BaritoneAPI.getProvider().getPrimaryBaritone().getElytraProcess();
            return process.isActive() && "Elytra - Landing".equals(process.displayName());
        } catch (LinkageError | RuntimeException error) {
            return false;
        }
    }

    private void observe(TridentFlightTrace trace, boolean landing) {
        if (trace != observedTrace) {
            observedTrace = trace;
            observedLanding = false;
        }
        if (trace == null) return;
        if (landing != observedLanding) {
            trace.safe(() -> trace.emit("TF_BARITONE_LANDING", TridentFlightTrace.data("active", landing)));
        }
        observedLanding = landing;
        if (landing) trace.skip("baritone_landing");
    }
}
