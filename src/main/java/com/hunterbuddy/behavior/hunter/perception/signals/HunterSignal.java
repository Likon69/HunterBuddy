package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public record HunterSignal(Kind kind, int x, int y, int z, long seenAt, ChunkEra era, long count, Set<UUID> entities, String note, long[] blocks) {
    public static final int COUNTED_BLOCKS_LIMIT = 256;

    public HunterSignal {
        entities = entities == null ? Set.of() : Set.copyOf(entities);
        count = Math.max(Math.max(1, count), entities.size());
        note = note == null ? "" : note;
    }

    public HunterSignal(Kind kind, int x, int y, int z, long seenAt, ChunkEra era, long count, Set<UUID> entities, String note) {
        this(kind, x, y, z, seenAt, era, count, entities, note, null);
    }

    public HunterSignal(Kind kind, int x, int y, int z, long seenAt, ChunkEra era, long count, Set<UUID> entities) {
        this(kind, x, y, z, seenAt, era, count, entities, "");
    }

    public HunterSignal(Kind kind, int x, int y, int z, long seenAt, ChunkEra era) {
        this(kind, x, y, z, seenAt, era, 1, Set.of(), "");
    }

    public enum Kind {
        ROOF_HOLE(3, false), ROOF_BLOCK(3, false), CHEST(3, false), SHULKER(3, false),
        BED(3, false), SIGN(3, false), OBSIDIAN(2, false), PLAYER_BLOCK(1, false),
        FIRE(2, false), OVERWORLD_FIRE(0, false), ITEM(3, false), XP(3, false), ARROW(2, false),
        BOAT(3, false), MINECART(3, false), FRAME(3, false), ARMOR_STAND(3, false),
        TAMED(3, false), PIGLIN(2, false), CONTAINER_OPEN(5, true),
        LAVA_FLOW(1, true), MOB_MASS(2, true), MOB_EQUIPPED(1, true), MOB_GEAR(2, false), PERSISTENT_MOB(2, false),
        ENDERMAN_BLOCK(2, false), ENDERMAN_CARRY(1, false), MOB_OUT_OF_PLACE(2, false),
        ROTATED_BASALT(1, false), PARALLEL(1, false), LAVA_STOP(2, false);

        public final int defaultWeight;
        public final boolean live;
        Kind(int defaultWeight, boolean live) { this.defaultWeight = defaultWeight; this.live = live; }

        public String slug() { return name().toLowerCase(Locale.ROOT).replace('_', '-'); }

        public boolean lasting() {
            return switch (this) {
                case BED, SIGN, FRAME, ARMOR_STAND, TAMED, CHEST, SHULKER, CONTAINER_OPEN -> true;
                default -> false;
            };
        }
    }

    private static final Map<String, Kind> KINDS = Arrays.stream(Kind.values())
        .collect(Collectors.toUnmodifiableMap(Kind::name, kind -> kind));

    public static Optional<Kind> kindOf(String name) { return Optional.ofNullable(KINDS.get(name)); }

    public record Key(Kind kind, int chunkX, int chunkZ) {}
    public Key key() { return new Key(kind, chunkX(), chunkZ()); }
    public int chunkX() { return Math.floorDiv(x, 16); }
    public int chunkZ() { return Math.floorDiv(z, 16); }
    public boolean active(long now, HunterSignalPolicy policy) {
        return !kind.live || now >= seenAt && now - seenAt <= policy.liveMs();
    }
    public HunterSignal withEra(ChunkEra value) { return new HunterSignal(kind, x, y, z, seenAt, value, count, entities, note, blocks); }
    public HunterSignal withBlocks(long[] value) { return new HunterSignal(kind, x, y, z, seenAt, era, count, entities, note, value); }
    public HunterSignal withoutBlocks() { return blocks == null ? this : withBlocks(null); }

    public HunterSignal merge(HunterSignal other) {
        Set<UUID> ids = new HashSet<>(entities);
        ids.addAll(other.entities);
        long total = Math.max(Math.max(count, other.count), ids.size());
        return new HunterSignal(kind, x, y, z, Math.max(seenAt, other.seenAt), era == ChunkEra.UNSEEN ? other.era : era, total, ids, note.isEmpty() ? other.note : note);
    }

    public HunterSignal combine(HunterSignal other) {
        HunterSignal merged = merge(other);
        long total = entities.isEmpty() && other.entities.isEmpty() ? count + other.count : merged.count;
        return new HunterSignal(kind, x, y, z, merged.seenAt, merged.era, total, merged.entities, merged.note);
    }
}
