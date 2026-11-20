package com.hunterbuddy.behavior.hunter.perception.entities;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class HunterEndermanWatch {
    private static final int TRACKED_LIMIT = 2048;
    private static final double BLOCKS_PER_CHUNK = 16;
    private final HunterBotTrack track;
    private final double radiusBlocks;
    private final long pickupMs;
    private final Map<UUID, Presence> known = new HashMap<>();

    public enum Presence {
        NOT_CARRYING, PRIOR, SEEN_EMPTY_HANDED, BOT_PRESENT;

        public boolean excludes() { return this == SEEN_EMPTY_HANDED || this == BOT_PRESENT; }
    }

    public HunterEndermanWatch(HunterBotTrack track, int simulationChunks, int pickupSeconds) {
        this.track = track;
        radiusBlocks = simulationChunks * BLOCKS_PER_CHUNK;
        pickupMs = pickupSeconds * 1000L;
    }

    public Presence seenEmptyHanded(HunterSighting sighting) {
        remember(sighting.id(), Presence.NOT_CARRYING);
        return Presence.NOT_CARRYING;
    }

    public Presence seenCarrying(HunterSighting sighting) {
        Presence earlier = known.get(sighting.id());
        Presence verdict = earlier == null ? firstCarry(sighting) : earlier == Presence.NOT_CARRYING ? Presence.SEEN_EMPTY_HANDED : earlier;
        remember(sighting.id(), verdict);
        return verdict;
    }

    public void clear() { known.clear(); }

    private Presence firstCarry(HunterSighting sighting) {
        return track.presentFor(sighting, radiusBlocks, pickupMs) ? Presence.BOT_PRESENT : Presence.PRIOR;
    }

    private void remember(UUID id, Presence presence) {
        if (known.size() >= TRACKED_LIMIT) known.clear();
        known.put(id, presence);
    }
}
