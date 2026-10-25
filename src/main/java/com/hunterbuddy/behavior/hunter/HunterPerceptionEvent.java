package com.hunterbuddy.behavior.hunter;

public final class HunterPerceptionEvent implements Iterable<HunterPerceptionEvent> {
    public enum Kind { PERCEPTION_START, KNOWN_READ, CHUNK_IN, CHUNK_OUT, ERA, ASYNC, PLAYER, VISITED, CELL_READ, VISITED_READ, SETTING, PERCEPTION_GAP }
    public record Time(long tick, long nowMs, long epochMs, long sequence) {}
    private final long tick;
    private final long nowMs;
    private final long epochMs;
    private final long sequence;
    private final Kind kind;
    private final HunterDimension dimension;
    private final Object data;

    HunterPerceptionEvent(Time time, Kind kind, HunterDimension dimension, Object data) {
        tick = time.tick();
        nowMs = time.nowMs();
        epochMs = time.epochMs();
        sequence = time.sequence();
        this.kind = kind;
        this.dimension = dimension;
        this.data = data;
    }
    public int entries() { return data instanceof HunterPerceptionBatch batch ? batch.size() : 1; }

    @Override
    public java.util.Iterator<HunterPerceptionEvent> iterator() {
        return data instanceof HunterPerceptionBatch batch ? batch.iterator() : java.util.Collections.singleton(this).iterator();
    }
}
