package com.hunterbuddy.behavior.hunter;

public record HunterPortal(String id, double x, double y, double z, Source source, long seenAt) {
    public enum Source { OBSERVED, INFERRED, OWN }
}
