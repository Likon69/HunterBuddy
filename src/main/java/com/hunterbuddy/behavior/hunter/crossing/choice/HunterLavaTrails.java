package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterLavaBreak;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterLavaColumns;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class HunterLavaTrails {
    private static final int BLOCKS_PER_CHUNK = 16;
    private static final int CHUNK_CENTER = 8;

    record Reading(int carriers, long breakCell, boolean broken, boolean saturated) {}

    private final HunterSettings settings;
    private final Supplier<HunterLavaColumns> columns;
    private final Consumer<String> log;
    private final Map<String, Reading> readings = new HashMap<>();

    HunterLavaTrails(HunterSettings settings, Supplier<HunterLavaColumns> columns, Consumer<String> log) {
        this.settings = settings;
        this.columns = columns;
        this.log = log;
    }

    void addTo(List<HunterSignal> window, HunterGrid grid, int chunkX, int chunkZ, long now) {
        int radius = settings.integer("motif-window-chunks");
        List<HunterSegment> saturated = new ArrayList<>();
        for (HunterSegment segment : grid.segmentIndex().query(chunkX - radius, chunkZ - radius, chunkX + radius, chunkZ + radius)) {
            Reading reading = of(segment, settings.integer("census-min-chunks"), settings.decimal("motif-concentration-factor"));
            if (reading.saturated()) saturated.add(segment);
            else if (reading.broken() && Math.max(Math.abs(HunterCell.x(reading.breakCell()) - chunkX), Math.abs(HunterCell.z(reading.breakCell()) - chunkZ)) <= radius) {
                window.add(new HunterSignal(HunterSignal.Kind.LAVA_STOP, HunterCell.x(reading.breakCell()) * BLOCKS_PER_CHUNK + CHUNK_CENTER, 0,
                    HunterCell.z(reading.breakCell()) * BLOCKS_PER_CHUNK + CHUNK_CENTER, now, ChunkEra.UNSEEN, 1, Set.of()));
            }
        }
        if (!saturated.isEmpty()) window.removeIf(signal -> (signal.kind() == HunterSignal.Kind.LAVA_FLOW || signal.kind() == HunterSignal.Kind.LAVA_STOP)
            && saturated.stream().anyMatch(segment -> onTrail(segment, signal.chunkX(), signal.chunkZ())));
    }

    static boolean onTrail(HunterSegment segment, int chunkX, int chunkZ) {
        int half = (int) Math.ceil(segment.width() / 2);
        for (long cell : segment.centerline()) {
            if (Math.max(Math.abs(HunterCell.x(cell) - chunkX), Math.abs(HunterCell.z(cell) - chunkZ)) <= half) return true;
        }
        return false;
    }

    Reading of(HunterSegment segment, int minimum, double factor) {
        HunterLavaColumns lava = columns.get();
        if (lava == null) return new Reading(0, 0, false, false);
        List<Long> cells = new ArrayList<>();
        List<HunterLavaColumns.Counts> counts = new ArrayList<>();
        for (long cell : segment.centerline()) {
            HunterLavaColumns.Counts at = lava.of(HunterCell.x(cell), HunterCell.z(cell));
            if (at == null || !at.any()) continue;
            cells.add(cell);
            counts.add(at);
        }
        Reading known = readings.get(segment.id());
        if (known != null && known.carriers() == counts.size()) return known;
        OptionalInt at = HunterLavaBreak.find(counts, minimum);
        Reading reading = new Reading(counts.size(), at.isPresent() ? cells.get(at.getAsInt()) : 0, at.isPresent(), HunterLavaBreak.saturated(counts, factor));
        readings.put(segment.id(), reading);
        note(segment, known, reading);
        return reading;
    }

    private void note(HunterSegment segment, Reading before, Reading now) {
        if (now.broken() && (before == null || !before.broken() || before.breakCell() != now.breakCell())) {
            log.accept("HunterBot LAVA_STOP trail=" + segment.id() + " chunk=" + HunterCell.x(now.breakCell()) + "," + HunterCell.z(now.breakCell()) + " carriers=" + now.carriers());
        }
        if (now.saturated() && (before == null || !before.saturated())) log.accept("HunterBot LAVA_SATURATED trail=" + segment.id() + " carriers=" + now.carriers());
    }
}
