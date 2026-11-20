package com.hunterbuddy.behavior.hunter.perception.entities;

import java.util.ArrayDeque;
import java.util.Deque;

public final class HunterBotTrack {
    private static final long RETENTION_MARGIN_MS = 2000;
    private final Deque<Sample> samples = new ArrayDeque<>();
    private final long retentionMs;

    private record Sample(long at, double x, double z) {}

    public HunterBotTrack(long retentionMs) { this.retentionMs = retentionMs + RETENTION_MARGIN_MS; }

    public void note(long at, double x, double z) {
        samples.addLast(new Sample(at, x, z));
        while (!samples.isEmpty() && at - samples.peekFirst().at() > retentionMs) samples.removeFirst();
    }

    public boolean presentFor(HunterSighting sighting, double radius, long millis) {
        if (samples.isEmpty() || sighting.now() - samples.peekFirst().at() < millis) return false;
        return samples.stream().filter(sample -> sighting.now() - sample.at() <= millis).allMatch(sample -> within(sample, sighting, radius));
    }

    public void clear() { samples.clear(); }

    private static boolean within(Sample sample, HunterSighting sighting, double radius) {
        return Math.hypot(sample.x() - sighting.x(), sample.z() - sighting.z()) <= radius;
    }
}
