package com.hunterbuddy.behavior.hunter;

record HunterXaeroRead(long millis, int cells, int segments) {
    String line() { return "GROUP_XAERO_READ ms=" + millis + " cells=" + cells + " segments=" + segments; }
}
