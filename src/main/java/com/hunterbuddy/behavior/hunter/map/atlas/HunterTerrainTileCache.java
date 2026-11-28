package com.hunterbuddy.behavior.hunter.map.atlas;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

final class HunterTerrainTileCache implements AutoCloseable {
    static final int MIN_CAPACITY = 16;
    static final int WANTED_MULTIPLE = 2;

    record Tile(Identifier id, NativeImageBackedTexture texture, HunterTerrainTileBuilder.Stamp stamp, long signature, long builtAt) {
        boolean blank() { return id == null; }
    }

    private final Map<HunterTerrainTileGrid.Key, Tile> tiles = new LinkedHashMap<>(16, 0.75f, true);
    private final String prefix;
    private final HunterTerrainTileStats stats;
    private int serial;

    HunterTerrainTileCache(String prefix, HunterTerrainTileStats stats) {
        this.prefix = prefix;
        this.stats = stats;
    }

    Tile get(HunterTerrainTileGrid.Key key) { return tiles.get(key); }

    Tile peek(HunterTerrainTileGrid.Key key) {
        Tile tile = null;
        for (Map.Entry<HunterTerrainTileGrid.Key, Tile> entry : tiles.entrySet()) if (entry.getKey().equals(key)) tile = entry.getValue();
        return tile;
    }

    int size() { return tiles.size(); }

    static int capacityFor(int wanted) { return Math.max(MIN_CAPACITY, wanted * WANTED_MULTIPLE); }

    void adopt(HunterTerrainTileBuilder.Built built, long now, Set<HunterTerrainTileGrid.Key> keep, int wanted) {
        Tile old = tiles.get(built.key());
        if (built.outcome() == HunterTerrainTileBuilder.Outcome.UNCHANGED) {
            if (old != null) tiles.put(built.key(), new Tile(old.id(), old.texture(), built.stamp(), built.signature(), now));
            return;
        }
        if (built.outcome() == HunterTerrainTileBuilder.Outcome.BLANK) {
            if (old != null && !old.blank()) MinecraftClient.getInstance().getTextureManager().destroyTexture(old.id());
            tiles.put(built.key(), new Tile(null, null, built.stamp(), built.signature(), now));
            trim(keep, wanted);
            return;
        }
        if (old != null && !old.blank()) {
            old.texture().setImage(built.image());
            old.texture().upload();
            tiles.put(built.key(), new Tile(old.id(), old.texture(), built.stamp(), built.signature(), now));
            return;
        }
        Identifier id = Identifier.of("hunterbuddy", prefix + "/" + serial++);
        NativeImageBackedTexture texture = new NativeImageBackedTexture(() -> id.toString(), built.image());
        MinecraftClient.getInstance().getTextureManager().registerTexture(id, texture);
        tiles.put(built.key(), new Tile(id, texture, built.stamp(), built.signature(), now));
        trim(keep, wanted);
    }

    void trim(Set<HunterTerrainTileGrid.Key> keep, int wanted) {
        int limit = capacityFor(wanted);
        Iterator<Map.Entry<HunterTerrainTileGrid.Key, Tile>> eldest = tiles.entrySet().iterator();
        while (tiles.size() > limit && eldest.hasNext()) {
            Map.Entry<HunterTerrainTileGrid.Key, Tile> entry = eldest.next();
            if (keep.contains(entry.getKey())) continue;
            if (!entry.getValue().blank()) MinecraftClient.getInstance().getTextureManager().destroyTexture(entry.getValue().id());
            eldest.remove();
            stats.evicted();
        }
    }

    @Override
    public void close() {
        for (Tile tile : tiles.values()) if (!tile.blank()) MinecraftClient.getInstance().getTextureManager().destroyTexture(tile.id());
        tiles.clear();
    }
}
