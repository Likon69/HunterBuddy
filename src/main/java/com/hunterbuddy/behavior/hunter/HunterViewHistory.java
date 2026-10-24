package com.hunterbuddy.behavior.hunter;

public record HunterViewHistory(Long oldest, boolean crossing) {
    public static final HunterViewHistory NONE = new HunterViewHistory(null, false);
}
