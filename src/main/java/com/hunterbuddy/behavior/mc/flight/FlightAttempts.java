package com.hunterbuddy.behavior.mc.flight;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.util.math.BlockPos;

public final class FlightAttempts {
    private final Set<BlockPos> failedLandings = new HashSet<>();
    private final Set<BlockPos> failedTakeoffs = new HashSet<>();

    public boolean landingFailed(BlockPos point) { return failedLandings.contains(point); }
    public boolean takeoffFailed(BlockPos point) { return failedTakeoffs.contains(point); }
    public void noteFailedLanding(BlockPos point) { failedLandings.add(point); }
    public void noteFailedTakeoff(BlockPos point) { failedTakeoffs.add(point); }

    void resetSites() {
        failedLandings.clear();
        failedTakeoffs.clear();
    }
}
