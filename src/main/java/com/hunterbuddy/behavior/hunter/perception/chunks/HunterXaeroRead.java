package com.hunterbuddy.behavior.hunter.perception.chunks;

public record HunterXaeroRead(long millis, int cells, int segments) {
    public String line() { return "GROUP_XAERO_READ ms=" + millis + " cells=" + cells + " segments=" + segments; }
}
