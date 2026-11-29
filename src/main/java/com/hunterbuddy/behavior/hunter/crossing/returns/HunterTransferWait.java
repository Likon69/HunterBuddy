package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

final class HunterTransferWait {
    enum Verdict { SETTLED, WAIT, RESYNC, FAIL }

    static final int SETTLE_TICKS = 200;

    private HunterTransferWait() {}

    static Verdict verdict(HunterDimension session, HunterDimension real, boolean loaded, long waitedTicks) {
        if (HunterReturnPlan.settled(session, real, session, loaded)) return Verdict.SETTLED;
        if (waitedTicks < SETTLE_TICKS) return Verdict.WAIT;
        return loaded && real != null && real != session ? Verdict.RESYNC : Verdict.FAIL;
    }
}
