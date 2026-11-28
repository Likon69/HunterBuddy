package com.hunterbuddy.behavior.hunter.crossing.check;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalSighting;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record HunterCheckRecord(String id, String node, HunterCheckPoint nether, HunterCheckPoint expected,
                               HunterCheckPoint destination, long startedAt, long durationMs, Map<String, Long> stages,
                               Result result, Set<String> flags, Coverage coverage, Map<Long, ChunkEra> eras,
                               Map<HunterSignal.Kind, Long> signals, String detail, List<HunterPortalSighting> sightings,
                               HunterDimension target) {
    public HunterCheckRecord {
        stages = Map.copyOf(stages); flags = Set.copyOf(flags); eras = Map.copyOf(eras); signals = Map.copyOf(signals);
        sightings = sightings == null ? List.of() : List.copyOf(sightings);
    }
    public HunterDimension destinationDimension() {
        if (target != null) {
            return target;
        }
        if (nether != null && nether.equals(expected)) {
            return HunterDimension.NETHER;
        }
        return HunterDimension.OVERWORLD; }
    public enum Result {
        LINKED_EXISTING_PORTAL, CREATED_NEW_PORTAL, FAILED_PLACEMENT, FAILED_RETURN, ABORTED;

        public boolean crossed() { return this != FAILED_PLACEMENT && this != ABORTED; }
    }
    public record Coverage(double minX, double minZ, double maxX, double maxZ) {
        public static Coverage around(HunterCheckPoint point) { return new Coverage(point.x() - 16, point.z() - 16, point.x() + 16, point.z() + 16); }
    }
    public static Result classify(HunterCheckPoint expected, HunterCheckPoint actual, int corners) {
        return expected.chebyshev(actual) > 16 || corners < 4 ? Result.LINKED_EXISTING_PORTAL : Result.CREATED_NEW_PORTAL;
    }
}
