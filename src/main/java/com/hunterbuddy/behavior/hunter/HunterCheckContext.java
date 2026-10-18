package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.util.math.BlockPos;

public final class HunterCheckContext {
    final HunterRoute route;
    final String node;
    final String id = UUID.randomUUID().toString();
    final long startedAt = System.currentTimeMillis();
    final Map<String, Long> stages = new HashMap<>();
    final Set<String> flags = new HashSet<>();
    final List<BlockPos> placed = new ArrayList<>();
    final Map<Long, ChunkEra> eras = new HashMap<>();
    final Map<HunterSignal.Kind, Long> signals = new EnumMap<>(HunterSignal.Kind.class);
    final List<HunterPortalSighting> sightings = new ArrayList<>();
    HunterCheckPoint nether;
    HunterCheckPoint expected;
    HunterCheckPoint destination;
    HunterPortalSite site;
    HunterPortalShape sourcePortal;
    HunterPortalShape destinationPortal;
    HunterCheckRecord.Result result = HunterCheckRecord.Result.ABORTED;
    String detail = "check started";
    String stage = "Candidate";
    long stageAt = startedAt;
    long arrivedAt;
    long departedAt;
    boolean fatal;
    boolean persisted;
    boolean committed;
    boolean toolHeld;
    int obsidianBeforeBuild;

    public HunterCheckContext(HunterRoute route, HunterNode node, HunterCheckPoint point) {
        this.route = route; this.node = node.dimension + ":" + node.id; nether = point; expected = point.overworld();
    }

    void begin(String next) {
        finishStage(); stage = next; stageAt = System.currentTimeMillis();
        route.runtime.log("PORTAL_STAGE check=" + id + " stage=" + stage);
        route.runtime.checkLines(List.of("Portal check=" + stage + " target=" + expected.x() + "," + expected.z()));
    }

    void finishStage() { stages.merge(stage, Math.max(0, System.currentTimeMillis() - stageAt), Long::sum); stageAt = System.currentTimeMillis(); }

    void abort(String reason, HunterCheckRecord.Result failure) {
        if (result == HunterCheckRecord.Result.LINKED_EXISTING_PORTAL || result == HunterCheckRecord.Result.CREATED_NEW_PORTAL) flags.add("OBSERVED_" + result);
        result = failure; detail = reason;
        fatal |= route.runtime.dimension() != HunterDimension.NETHER || failure == HunterCheckRecord.Result.FAILED_RETURN;
        route.runtime.log("PORTAL_ABORT check=" + id + " result=" + result + " reason=" + reason);
    }

    HunterCheckRecord record() {
        Map<String,Long> durations = new HashMap<>(stages);
        durations.merge(stage, Math.max(0, System.currentTimeMillis() - stageAt), Long::sum);
        return new HunterCheckRecord(id, node, nether, expected, destination, startedAt, System.currentTimeMillis() - startedAt,
            durations, result, flags, HunterCheckRecord.Coverage.around(nether), eras, signals, detail, sightings);
    }
}
