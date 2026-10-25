package com.hunterbuddy.behavior.hunter;

import java.util.Iterator;
import java.util.NoSuchElementException;

final class HunterPerceptionBatch implements Iterable<HunterPerceptionEvent> {
    private static final ChunkEra[] ERAS = ChunkEra.values();
    final long dropped;
    final long[] keys;
    final int[] details;
    final Object[] values;
    final HunterDimension[] dimensions;
    final HunterPerceptionEvent.Kind[] kinds;
    final HunterPerceptionEvent.Time[] times;
    final long[] sequences;

    HunterPerceptionBatch(HunterPerceptionReads source, int count) {
        dropped = source.dropped + source.size - count;
        keys = java.util.Arrays.copyOf(source.keys, count);
        details = java.util.Arrays.copyOf(source.details, count);
        values = java.util.Arrays.copyOf(source.values, count);
        dimensions = java.util.Arrays.copyOf(source.dimensions, count);
        kinds = java.util.Arrays.copyOf(source.kinds, count);
        times = java.util.Arrays.copyOf(source.times, count);
        sequences = java.util.Arrays.copyOf(source.sequences, count);
    }

    int size() { return keys.length; }

    @Override
    public Iterator<HunterPerceptionEvent> iterator() {
        return new Iterator<>() {
            private int next;
            public boolean hasNext() { return next < keys.length; }
            public HunterPerceptionEvent next() {
                if (!hasNext()) throw new NoSuchElementException();
                return event(next++);
            }
        };
    }

    private HunterPerceptionEvent event(int index) {
        var data = HunterPerceptionLog.data("x", HunterCell.x(keys[index]), "z", HunterCell.z(keys[index]));
        switch (kinds[index]) {
            case CELL_READ -> data.put("cell", values[index]);
            case VISITED_READ -> data.put("visited", (details[index] & HunterPerceptionReads.VISITED_FLAG) != 0);
            default -> {
                int previous = (details[index] & HunterPerceptionReads.PREVIOUS_MASK) - 1;
                data.put("era", values[index]); data.put("oldEra", previous < 0 ? null : ERAS[previous]);
                data.put("visited", (details[index] & HunterPerceptionReads.VISITED_FLAG) != 0); data.put("source", "TRAIL_READ");
            }
        }
        var time = times[index];
        return new HunterPerceptionEvent(new HunterPerceptionEvent.Time(time.tick(), time.nowMs(), time.epochMs(), sequences[index]),
            kinds[index], dimensions[index], data);
    }
}
