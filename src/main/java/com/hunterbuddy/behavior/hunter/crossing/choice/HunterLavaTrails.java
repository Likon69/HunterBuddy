package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterLavaColumns;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterLavaStopJudgment;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailChunks;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class HunterLavaTrails {
    private static final int BLOCKS_PER_CHUNK = 16;
    private static final int CHUNK_CENTER = 8;
    private static final int REACH = HunterTrailChunks.ALLOWED_REACH;

    private final HunterSettings settings;
    private final Supplier<HunterLavaColumns> columns;
    private final Consumer<String> log;
    private int judgedUpTo;

    HunterLavaTrails(HunterSettings settings, Supplier<HunterLavaColumns> columns, Consumer<String> log) {
        this.settings = settings;
        this.columns = columns;
        this.log = log;
    }

    void judge(HunterGrid grid, HunterDimension dimension, long now) {
        HunterLavaColumns lava = columns.get();
        if (dimension != HunterDimension.NETHER || lava == null) return;
        List<Long> fresh = lava.receivedSince(judgedUpTo);
        judgedUpTo += fresh.size();
        for (long cell : fresh) judgeChunk(grid, lava, cell, now);
    }

    private void judgeChunk(HunterGrid grid, HunterLavaColumns lava, long cell, long now) {
        HunterLavaColumns.Counts here = lava.of(HunterCell.x(cell), HunterCell.z(cell));
        HunterTrailMap.Branch branch = here == null || here.arrived() == 0 || !grid.isLoaded(cell) ? null : branchOf(grid.trailMap(), cell);
        if (branch == null) return;
        List<HunterLavaColumns.Counts> previous = previous(lava, branch, here);
        HunterLavaStopJudgment.Verdict verdict = HunterLavaStopJudgment.judge(here, previous, rules());
        if (verdict.stop()) write(grid, cell, new Stop(branch.id(), here.arrivedHeight(), verdict), now);
    }

    private record Stop(String branch, int height, HunterLavaStopJudgment.Verdict verdict) {}

    private static HunterTrailMap.Branch branchOf(HunterTrailMap map, long cell) {
        HunterGroundPoint point = new HunterGroundPoint(HunterCell.x(cell), HunterCell.z(cell));
        return map.around(HunterCell.x(cell), HunterCell.z(cell), REACH).stream()
            .filter(branch -> HunterPolyline.project(branch.line(), point).distance() <= REACH)
            .min(Comparator.comparingDouble((HunterTrailMap.Branch branch) -> HunterPolyline.project(branch.line(), point).distance())
                .thenComparing(HunterTrailMap.Branch::id)).orElse(null);
    }

    private List<HunterLavaColumns.Counts> previous(HunterLavaColumns lava, HunterTrailMap.Branch branch, HunterLavaColumns.Counts here) {
        Long2ObjectOpenHashMap<HunterLavaColumns.Counts> near = new Long2ObjectOpenHashMap<>();
        for (long lineCell : branch.line()) collect(lava, lineCell, here.order(), near);
        return near.values().stream().sorted(Comparator.comparingInt(HunterLavaColumns.Counts::order).reversed()).limit(settings.integer("lava-stop-previous")).toList();
    }

    private static void collect(HunterLavaColumns lava, long lineCell, int before, Long2ObjectOpenHashMap<HunterLavaColumns.Counts> into) {
        for (int dx = -REACH; dx <= REACH; dx++) for (int dz = -REACH; dz <= REACH; dz++) {
            HunterLavaColumns.Counts counts = Math.hypot(dx, dz) <= REACH ? lava.of(HunterCell.x(lineCell) + dx, HunterCell.z(lineCell) + dz) : null;
            if (counts != null && counts.any() && counts.order() < before) into.putIfAbsent(HunterCell.key(HunterCell.x(lineCell) + dx, HunterCell.z(lineCell) + dz), counts);
        }
    }

    private HunterLavaStopJudgment.Rules rules() {
        return new HunterLavaStopJudgment.Rules(settings.integer("lava-stop-previous"), settings.integer("lava-stop-min-judged"),
            settings.integer("lava-stop-min-suspended"), settings.decimal("lava-stop-height-factor"), settings.integer("lava-stop-min-height"));
    }

    private void write(HunterGrid grid, long cell, Stop stop, long now) {
        int x = HunterCell.x(cell);
        int z = HunterCell.z(cell);
        var chunk = grid.cell(x, z);
        HunterSignal signal = new HunterSignal(HunterSignal.Kind.LAVA_STOP, x * BLOCKS_PER_CHUNK + CHUNK_CENTER, 0, z * BLOCKS_PER_CHUNK + CHUNK_CENTER,
            now, chunk == null ? ChunkEra.UNSEEN : chunk.era());
        if (!grid.putSignal(signal, settings.signalPolicy().regionLimit())) return;
        log.accept(String.format(Locale.ROOT, "LAVA_STOP chunk=%d,%d branch=%s height=%d medianFall=%.1f suspended=%d/%d", x, z, stop.branch(), stop.height(),
            stop.verdict().medianFall(), stop.verdict().suspended(), settings.integer("lava-stop-previous")));
    }
}
