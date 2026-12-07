package com.hunterbuddy.behavior.hunter.map.atlas;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;

public final class HunterAtlasTerrainTexture implements AutoCloseable {
    private static final long REBUILD_NANOS = 2_000_000_000L;
    private static final int UPLOADS_PER_FRAME = 8;
    private static final AtomicInteger SERIAL = new AtomicInteger();
    private final HunterTerrainTileStats stats = new HunterTerrainTileStats();
    private final HunterTerrainTileCache cache = new HunterTerrainTileCache("atlas_terrain/" + SERIAL.incrementAndGet(), stats);
    private HunterTerrainTileBuilder builder = new HunterTerrainTileBuilder(stats);
    private Set<HunterTerrainTileGrid.Key> keep = Set.of();
    private int wanted;
    private List<HunterAtlasTerrainTexture> overlays = List.of();
    private final boolean overlay;

    public HunterAtlasTerrainTexture() { this(false); }

    private HunterAtlasTerrainTexture(boolean overlay) { this.overlay = overlay; }

    record Layer(Object owner, long revision, HunterTerrainTileBuilder.Source source) {}

    public void draw(DrawContext context, HunterAtlasCanvas.View view, HunterAtlasTerrain terrain) {
        draw(context, view, new Layer(terrain, terrain.revision(), HunterTerrainTileBuilder.terrain(terrain.tiles())));
    }

    public void drawOverlays(DrawContext context, HunterAtlasCanvas.View view, HunterAtlasOverlayLayers layers) {
        if (overlays.isEmpty()) {
            overlays = new ArrayList<>();
            for (int index = 0; index < HunterAtlasOverlayLayers.Layer.values().length; index++) overlays.add(new HunterAtlasTerrainTexture(true));
        }
        for (HunterAtlasOverlayLayers.Layer layer : HunterAtlasOverlayLayers.Layer.values()) {
            if (layer == HunterAtlasOverlayLayers.Layer.FLOWN && !view.history()) continue;
            overlays.get(layer.ordinal()).draw(context, view, new Layer(layers.owner(), layers.revision(), layers.source(layer)));
        }
    }

    private void draw(DrawContext context, HunterAtlasCanvas.View view, Layer layer) {
        adopt();
        int level = HunterTerrainTileGrid.levelFor(view.scale());
        double reachX = view.screen().maxX() - view.screen().minX(), reachZ = view.screen().maxZ() - view.screen().minZ();
        if (view.rotation() != 0) reachX = reachZ = Math.hypot(reachX, reachZ);
        reachX = reachX / 2 / view.scale();
        reachZ = reachZ / 2 / view.scale();
        List<HunterTerrainTileGrid.Key> visible = HunterTerrainTileGrid.visible(view.center().x(), view.center().z(), reachX, reachZ, level);
        double ring = HunterTerrainTileGrid.extent(level);
        Set<HunterTerrainTileGrid.Key> wantedKeys = new LinkedHashSet<>(visible);
        wantedKeys.addAll(HunterTerrainTileGrid.visible(view.center().x(), view.center().z(), reachX + ring, reachZ + ring, level));
        Set<HunterTerrainTileGrid.Key> protectedKeys = new HashSet<>(wantedKeys);
        for (HunterTerrainTileGrid.Key key : wantedKeys) protectedKeys.add(key.parent());
        keep = protectedKeys;
        wanted = wantedKeys.size();
        builder.wanting(protectedKeys);
        HunterTerrainTileBuilder.Stamp stamp = new HunterTerrainTileBuilder.Stamp(layer.owner(), layer.revision());
        long now = System.nanoTime();
        for (HunterTerrainTileGrid.Key key : wantedKeys) {
            HunterTerrainTileCache.Tile tile = cache.get(key);
            if (tile == null) builder.request(key, layer.source(), stamp, Long.MIN_VALUE);
            else if (!tile.stamp().sameAs(stamp) && (overlay || now - tile.builtAt() >= REBUILD_NANOS)) builder.request(key, layer.source(), stamp, tile.signature());
        }
        for (HunterTerrainTileGrid.Key key : visible) {
            HunterTerrainTileCache.Tile tile = cache.get(key);
            if (tile == null) drawNeighbour(context, view, key);
            else if (!tile.blank()) drawTile(context, view, key, tile, 0, 0, HunterTerrainTileGrid.TEXELS, HunterTerrainTileGrid.TEXELS);
        }
        stats.report(now, cache.size(), wanted, HunterTerrainTileCache.capacityFor(wanted));
    }

    @Override
    public void close() {
        overlays.forEach(HunterAtlasTerrainTexture::close);
        overlays = List.of();
        builder.close();
        cache.close();
        builder = new HunterTerrainTileBuilder(stats);
    }

    private void adopt() {
        HunterTerrainTileBuilder.Built next;
        int uploaded = 0;
        while (uploaded < UPLOADS_PER_FRAME && (next = builder.take()) != null) {
            if (keep.contains(next.key())) {
                cache.adopt(next, System.nanoTime(), keep, wanted);
                if (next.outcome() == HunterTerrainTileBuilder.Outcome.PAINTED) uploaded++;
            } else if (next.image() != null) next.image().close();
            builder.release(next.key());
        }
    }
    private void drawNeighbour(DrawContext context, HunterAtlasCanvas.View view, HunterTerrainTileGrid.Key key) {
        HunterTerrainTileCache.Tile parent = cache.peek(key.parent());
        if (parent != null && parent.blank()) return;
        if (parent != null) {
            int half = HunterTerrainTileGrid.TEXELS / 2;
            int u = Math.floorMod(key.x(), 2) * half, v = Math.floorMod(key.z(), 2) * half;
            drawTile(context, view, key, parent, u, v, half, half);
            return;
        }
        int half = HunterTerrainTileGrid.TEXELS / 2;
        for (HunterTerrainTileGrid.Key child : key.children()) {
            HunterTerrainTileCache.Tile tile = cache.peek(child);
            if (tile != null && !tile.blank()) drawChild(context, view, key, child, tile, half);
        }
    }

    private void drawTile(DrawContext context, HunterAtlasCanvas.View view, HunterTerrainTileGrid.Key key, HunterTerrainTileCache.Tile tile, int u, int v, int regionWidth, int regionHeight) {
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        try {
            place(matrices, view, key);
            context.drawTexture(RenderPipelines.GUI_TEXTURED, tile.id(), 0, 0, (float) u, (float) v, HunterTerrainTileGrid.TEXELS, HunterTerrainTileGrid.TEXELS,
                regionWidth, regionHeight, HunterTerrainTileGrid.TEXELS, HunterTerrainTileGrid.TEXELS);
        } finally { matrices.popMatrix(); }
    }

    private void drawChild(DrawContext context, HunterAtlasCanvas.View view, HunterTerrainTileGrid.Key key, HunterTerrainTileGrid.Key child, HunterTerrainTileCache.Tile tile, int half) {
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        try {
            place(matrices, view, key);
            int x = (child.x() - key.x() * 2) * half, z = (child.z() - key.z() * 2) * half;
            context.drawTexture(RenderPipelines.GUI_TEXTURED, tile.id(), x, z, 0f, 0f, half, half, HunterTerrainTileGrid.TEXELS, HunterTerrainTileGrid.TEXELS,
                HunterTerrainTileGrid.TEXELS, HunterTerrainTileGrid.TEXELS);
        } finally { matrices.popMatrix(); }
    }

    private static void place(org.joml.Matrix3x2fStack matrices, HunterAtlasCanvas.View view, HunterTerrainTileGrid.Key key) {
        double middleX = (view.screen().minX() + view.screen().maxX()) / 2, middleZ = (view.screen().minZ() + view.screen().maxZ()) / 2;
        double dx = (HunterTerrainTileGrid.originX(key) - view.center().x()) * view.scale(), dz = (HunterTerrainTileGrid.originZ(key) - view.center().z()) * view.scale();
        double cos = Math.cos(view.rotation()), sin = Math.sin(view.rotation());
        float zoom = (float) (view.scale() / HunterTerrainTileGrid.texelScale(key.level()));
        matrices.translate((float) (middleX + dx * cos - dz * sin), (float) (middleZ + dx * sin + dz * cos));
        matrices.rotate((float) view.rotation());
        matrices.scale(zoom, zoom);
    }
}
