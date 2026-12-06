package com.hunterbuddy.behavior.hunter.map.atlas;

import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.texture.NativeImage;

final class HunterTerrainTileBuilder {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "hunter-atlas-terrain-image");
        thread.setDaemon(true);
        return thread;
    });

    record Stamp(Object owner, long revision) {
        boolean sameAs(Stamp other) { return owner == other.owner && revision == other.revision; }
    }

    interface Source {
        long signature(HunterTerrainRects.Region region);

        List<HunterAtlasTerrainTile.Rect> rects(HunterTerrainRects.Region region, int level);
    }

    static Source terrain(Map<Long, HunterAtlasTerrainTile> tiles) {
        return new Source() {
            @Override public long signature(HunterTerrainRects.Region region) { return HunterTerrainRects.signature(tiles, region); }

            @Override public List<HunterAtlasTerrainTile.Rect> rects(HunterTerrainRects.Region region, int level) { return HunterTerrainRects.of(tiles, region, level); }
        };
    }

    enum Outcome { PAINTED, BLANK, UNCHANGED }

    record Built(HunterTerrainTileGrid.Key key, NativeImage image, Stamp stamp, long signature, Outcome outcome) {}

    private final Queue<Built> ready = new ConcurrentLinkedQueue<>();
    private final Set<HunterTerrainTileGrid.Key> pending = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean closed = new AtomicBoolean();
    private volatile Set<HunterTerrainTileGrid.Key> wanted = Set.of();
    private final HunterTerrainTileStats stats;

    HunterTerrainTileBuilder(HunterTerrainTileStats stats) { this.stats = stats; }

    Built take() { return ready.poll(); }

    void wanting(Set<HunterTerrainTileGrid.Key> keys) { wanted = keys; }

    void release(HunterTerrainTileGrid.Key key) { pending.remove(key); }

    void request(HunterTerrainTileGrid.Key key, Source source, Stamp stamp, long knownSignature) {
        if (closed.get() || !pending.add(key)) return;
        WORKER.execute(() -> {
            long started = System.nanoTime();
            try {
                if (closed.get() || !wanted.contains(key)) {
                    pending.remove(key);
                    return;
                }
                HunterTerrainRects.Region region = HunterTerrainRects.regionOf(key);
                long signature = source.signature(region);
                if (signature == knownSignature) {
                    ready.add(new Built(key, null, stamp, signature, Outcome.UNCHANGED));
                    stats.unchanged(System.nanoTime() - started);
                    return;
                }
                List<HunterAtlasTerrainTile.Rect> rects = source.rects(region, HunterTerrainRects.sceneLevel(key.level()));
                NativeImage image = rects.isEmpty() ? null : new NativeImage(HunterTerrainTileGrid.TEXELS, HunterTerrainTileGrid.TEXELS, true);
                int painted = image == null ? 0 : paint(image, key, rects);
                if (painted == 0 && image != null) image.close();
                if (closed.get()) {
                    if (painted > 0) image.close();
                    pending.remove(key);
                } else ready.add(new Built(key, painted == 0 ? null : image, stamp, signature, painted == 0 ? Outcome.BLANK : Outcome.PAINTED));
                stats.built(painted == 0, System.nanoTime() - started);
            } catch (RuntimeException ignored) {
                pending.remove(key);
            }
        });
    }

    static int paint(NativeImage image, HunterTerrainTileGrid.Key key, List<HunterAtlasTerrainTile.Rect> rects) {
        double scale = HunterTerrainTileGrid.texelScale(key.level()), originX = HunterTerrainTileGrid.originX(key), originZ = HunterTerrainTileGrid.originZ(key);
        int painted = 0, size = HunterTerrainTileGrid.TEXELS;
        for (HunterAtlasTerrainTile.Rect rect : rects) {
            int left = Math.max(0, (int) Math.round((rect.x() - originX) * scale)), top = Math.max(0, (int) Math.round((rect.z() - originZ) * scale));
            int right = Math.min(size, Math.max((int) Math.round((rect.x() - originX) * scale) + 1, (int) Math.round((rect.x() + rect.width() - originX) * scale)));
            int bottom = Math.min(size, Math.max((int) Math.round((rect.z() - originZ) * scale) + 1, (int) Math.round((rect.z() + rect.height() - originZ) * scale)));
            if (right <= left || bottom <= top) continue;
            image.fillRect(left, top, right - left, bottom - top, rect.color());
            painted++;
        }
        return painted;
    }

    void close() {
        closed.set(true);
        Built late;
        while ((late = ready.poll()) != null) if (late.image() != null) late.image().close();
    }
}
