package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.util.math.BlockPos;

public final class HunterCrossingHold {
    private HunterDimension arrivalSupplyIn;
    private static final long RETURN_RETRY_MILLIS = 5000;

    private final WorldReader world;
    private final Consumer<String> log;

    public HunterCrossingHold(WorldReader world, Consumer<String> log) { this.world = world; this.log = log; }
    private boolean stayAfterUserCrossing;
    private boolean lookOnly;
    private boolean lookArrived;
    private long lookReadyTick = -1;
    private boolean lookBlockedNoted;
    private boolean crossingRefused;
    private String crossingRefusal;
    private boolean regear;
    private BlockPos chunk;
    private long returnRetryAt;
    private String inPlaceSitesFor;
    private String lastAttemptFor;
    private final List<BlockPos> inPlaceSites = new ArrayList<>();

    void waitForRegear(Consumer<String> log) {
        if (!regear) log.accept("CROSSING_HOLD start reason=regear");
        regear = true;
    }

    public void regearDone() {
        if (regear) log.accept("CROSSING_HOLD clear reason=regear-done");
        regear = false;
    }

    void waitForChunk(BlockPos point, Consumer<String> log) {
        if (chunk == null) log.accept("CROSSING_HOLD start reason=chunk-in-view");
        chunk = point;
    }

    public boolean held() {
        if (chunk != null && world.loaded(chunk)) {
            log.accept("CROSSING_HOLD clear reason=chunk-loaded");
            chunk = null;
        }
        return regear || chunk != null || awaitingArrivalObsidian();
    }

    public void waitForArrivalObsidian(HunterDimension dimension) { arrivalSupplyIn = dimension; }

    public boolean awaitingArrivalObsidian() { return arrivalSupplyIn != null; }

    public enum ArrivalWaitEnd {
        OBSIDIAN_UNAVAILABLE("arrival-obsidian-unavailable"), FOOTING_GONE("arrival-footing-gone");

        private final String label;

        ArrivalWaitEnd(String label) { this.label = label; }
    }

    public void giveUpArrivalObsidian(ArrivalWaitEnd reason) {
        if (arrivalSupplyIn != null) log.accept("CROSSING_HOLD clear reason=" + reason.label);
        arrivalSupplyIn = null;
    }

    public void arrivalObsidianChanged(int available, HunterDimension dimension) { if (available > 0 || dimension != arrivalSupplyIn) arrivalSupplyIn = null; }

    private String returnFailedFor;

    public boolean returnFailedFor(String crossingId) { return crossingId != null && crossingId.equals(returnFailedFor); }

    public void noteReturnFailed(String crossingId) {
        returnFailedFor = crossingId;
        returnRetryAt = System.currentTimeMillis() + RETURN_RETRY_MILLIS;
        log.accept("CROSSING_RETURN_WAIT crossing=" + crossingId + " seconds=" + RETURN_RETRY_MILLIS / 1000);
    }

    private String groundRetriedFor;
    private String absurdArrivalFor;

    public boolean groundRetried(String crossingId) { return crossingId.equals(groundRetriedFor); }

    public void noteGroundRetried(String crossingId) { groundRetriedFor = crossingId; }

    public boolean firstAbsurdArrival(String crossingId) {
        if (crossingId.equals(absurdArrivalFor)) return false;
        absurdArrivalFor = crossingId;
        return true;
    }

    public boolean lastAttemptMade(String crossingId) { return crossingId.equals(lastAttemptFor); }

    public void noteLastAttempt(String crossingId) { lastAttemptFor = crossingId; }

    public List<BlockPos> inPlaceSites(String crossingId) { return crossingId.equals(inPlaceSitesFor) ? List.copyOf(inPlaceSites) : List.of(); }

    public void noteInPlaceSites(String crossingId, List<BlockPos> sites) {
        if (!crossingId.equals(inPlaceSitesFor)) inPlaceSites.clear();
        inPlaceSitesFor = crossingId;
        for (BlockPos site : sites) if (!inPlaceSites.contains(site)) inPlaceSites.add(site);
    }

    public boolean returnRetryWaiting() { return System.currentTimeMillis() < returnRetryAt; }

    public boolean crossingRefused() { return crossingRefused; }
    public String crossingRefusal() { return crossingRefusal; }
    public boolean stayAfterUserCrossing() { return stayAfterUserCrossing; }
    public boolean lookOnly() { return lookOnly; }
    public void noteCrossingRefused(boolean value) { crossingRefused = value; }
    public void noteCrossingRefusal(String value) { crossingRefusal = value; }
    public void noteStayAfterUserCrossing(boolean value) { stayAfterUserCrossing = value; }
    public void noteLookOnly(boolean value) {
        arrivalSupplyIn = null;
        lookOnly = value;
        lookArrived = false;
        lookReadyTick = -1;
        lookBlockedNoted = false;
    }
    public void noteLookArrived() { lookArrived = lookOnly; }
    public boolean lookArrived() { return lookArrived; }
    public void lookViewDone(boolean found) {
        if (found) noteLookOnly(false);
        else stayAfterUserCrossing = false;
    }

    public void noteLookReady(long tick) { lookReadyTick = tick; }
    public boolean lookReady() { return lookOnly && lookReadyTick >= 0; }
    public long lookReadyTick() { return lookReadyTick; }
    public boolean lookBlockedNoted() { return lookBlockedNoted; }
    public void noteLookBlocked() { lookBlockedNoted = true; }

}
