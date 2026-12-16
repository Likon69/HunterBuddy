package com.hunterbuddy.behavior.hunter.trail.exits;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;

public record HunterExit(String id, HunterDimension dimension, long attach, long entry, List<Long> fragment, List<Long> cells,
                         List<Long> backbone, Status status, ChunkEra era) {
    public enum Status { EXPLORE, ENGAGED, CLOSED, FORGOTTEN }

    public HunterExit {
        fragment = fragment == null ? List.of() : List.copyOf(fragment);
        cells = cells == null ? List.of() : List.copyOf(cells);
        backbone = backbone == null ? List.of() : List.copyOf(backbone);
        status = status == null ? Status.EXPLORE : status;
    }

    HunterExit withMemory(List<Long> trace, List<Long> merged, List<Long> spine, long next) { return new HunterExit(id, dimension, attach, next, trace, merged, spine, status, era); }
    HunterExit withBackbone(List<Long> trace) { return new HunterExit(id, dimension, attach, entry, fragment, cells, trace, status, era); }
    HunterExit withStatus(Status next) { return new HunterExit(id, dimension, attach, entry, fragment, cells, backbone, next, era); }
    HunterExit withEra(ChunkEra next) { return new HunterExit(id, dimension, attach, entry, fragment, cells, backbone, status, next); }

    public boolean open() { return status == Status.EXPLORE || status == Status.ENGAGED; }

    public boolean overlaps(List<Long> other) { return other.stream().anyMatch(cells::contains); }
}
