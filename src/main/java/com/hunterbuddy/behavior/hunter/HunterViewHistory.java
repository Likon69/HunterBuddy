package com.hunterbuddy.behavior.hunter;

public record HunterViewHistory(Long oldest, boolean crossing, HunterViewEnd lastEnd) {
    public HunterViewHistory(Long oldest, boolean crossing) { this(oldest, crossing, null); }
    HunterViewHistory withEnd(HunterViewEnd end) { return new HunterViewHistory(oldest, crossing, end); }
    public static final HunterViewHistory NONE = new HunterViewHistory(null, false);
}
