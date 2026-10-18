package com.hunterbuddy.behavior.hunter;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public record HunterSignal(Kind kind, int x, int y, int z, long seenAt, ChunkEra era, long count, Set<UUID> entities) {
    public HunterSignal {
        entities = entities == null ? Set.of() : Set.copyOf(entities);
        count = Math.max(Math.max(1, count), entities.size());
    }

    public HunterSignal(Kind kind, int x, int y, int z, long seenAt, ChunkEra era) {
        this(kind, x, y, z, seenAt, era, 1, Set.of());
    }

    public enum Kind {
        ROOF_HOLE(3, false), ROOF_BLOCK(3, false), CHEST(3, false), SHULKER(3, false),
        BED(3, false), SIGN(3, false), OBSIDIAN(2, false), PLAYER_BLOCK(1, false),
        FIRE(2, false), OVERWORLD_FIRE(0, false), ITEM(3, false), XP(3, false), ARROW(2, false),
        BOAT(3, false), MINECART(3, false), FRAME(3, false), ARMOR_STAND(3, false),
        TAMED(3, false), PIGLIN(2, false), CONTAINER_OPEN(5, true);

        public final int defaultWeight;
        public final boolean live;
        Kind(int defaultWeight, boolean live) { this.defaultWeight = defaultWeight; this.live = live; }
    }

    public record Key(Kind kind, int chunkX, int chunkZ) {}
    public Key key() { return new Key(kind, chunkX(), chunkZ()); }
    public int chunkX() { return Math.floorDiv(x, 16); }
    public int chunkZ() { return Math.floorDiv(z, 16); }
    public boolean active(long now, HunterSignalPolicy policy) {
        return !kind.live || now >= seenAt && now - seenAt <= policy.liveMs();
    }
    public HunterSignal withEra(ChunkEra value) { return new HunterSignal(kind, x, y, z, seenAt, value, count, entities); }

    public HunterSignal merge(HunterSignal other) {
        Set<UUID> ids = new HashSet<>(entities);
        ids.addAll(other.entities);
        long total = Math.max(Math.max(count, other.count), ids.size());
        return new HunterSignal(kind, x, y, z, Math.max(seenAt, other.seenAt), era == ChunkEra.UNSEEN ? other.era : era, total, ids);
    }

    public HunterSignal combine(HunterSignal other) {
        HunterSignal merged = merge(other);
        long total = entities.isEmpty() && other.entities.isEmpty() ? count + other.count : merged.count;
        return new HunterSignal(kind, x, y, z, merged.seenAt, merged.era, total, merged.entities);
    }
}
