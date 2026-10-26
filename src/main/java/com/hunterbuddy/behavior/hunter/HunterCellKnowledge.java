package com.hunterbuddy.behavior.hunter;

public record HunterCellKnowledge(State state, Source source, ChunkEra era) {
    public enum State { TRAIL, OUTSIDE, UNKNOWN, PENDING }
    public enum Source { XAERO_OLD, XAERO_STORED, XAERO_FRESH, PALETTE, LOADED, UNOBSERVED }
    public boolean trail() { return state == State.TRAIL; }
    public boolean open() { return state == State.UNKNOWN || state == State.PENDING; }
}
