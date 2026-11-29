package com.hunterbuddy.behavior.hunter.flight.takeoff;

import net.minecraft.util.math.BlockPos;

final class HunterPortalExitState {
    static final int MAX_EXITS = 2;
    private BlockPos pending;
    private boolean led;
    private boolean firstFailureHandled;
    private int exits;

    void noteFirstFailure(HunterPortalTakeoff.Verdict verdict, BlockPos stand) {
        if (firstFailureHandled) return;
        firstFailureHandled = true;
        if (verdict == HunterPortalTakeoff.Verdict.EXIT_TO_PLATFORM) pending = stand.toImmutable();
    }

    boolean firstFailureHandled() { return firstFailureHandled; }

    boolean due(boolean onGround, boolean gliding) { return pending != null && onGround && !gliding && exits < MAX_EXITS; }

    BlockPos stand() { return pending; }

    BlockPos begin() {
        BlockPos stand = pending;
        pending = null;
        led = true;
        exits++;
        return stand;
    }

    boolean led() { return led; }

    void flew() {
        pending = null;
        led = false;
        firstFailureHandled = false;
        exits = 0;
    }
}
