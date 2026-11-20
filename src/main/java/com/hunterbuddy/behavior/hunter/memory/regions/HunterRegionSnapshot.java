package com.hunterbuddy.behavior.hunter.memory.regions;

import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRecord;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record HunterRegionSnapshot(int x, int z, List<HunterFrontier> frontier, List<HunterNode> nodes,
                                    List<HunterSegment> segments, Set<String> traversed, List<HunterPortal> portals,
                                    short[] states, long[] firstSeen, long[] lastSeen, int[] arrivalMs, byte[] widths,
                                    List<HunterSignal> signals, int[] signalKinds, List<HunterCheckRecord> checks, HunterTrailMap.Saved trailMap) {
    public HunterRegionSnapshot {
        Map<HunterSignal.Key, HunterSignal> grouped = new LinkedHashMap<>();
        if (signals != null) for (HunterSignal signal : signals) grouped.merge(signal.key(), signal, HunterSignal::combine);
        signals = List.copyOf(grouped.values());
        signalKinds = signalKinds == null ? new int[1024] : signalKinds;
        checks = checks == null ? List.of() : List.copyOf(checks);
    }
    public HunterRegion region() {
        if (states == null || states.length != 1024 || firstSeen == null || firstSeen.length != 1024
            || lastSeen == null || lastSeen.length != 1024 || arrivalMs == null || arrivalMs.length != 1024
            || widths == null || widths.length != 1024 || signalKinds.length != 1024) throw new IllegalStateException("Invalid hunter region arrays");
        HunterRegion region = new HunterRegion(x, z, states, firstSeen, lastSeen, arrivalMs, widths);
        region.restoreSignalKinds(signalKinds);
        return region;
    }
}
