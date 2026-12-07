package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class HunterAtlasOverlayLayers {
    private static final int PLAN_ALPHA = 0x26000000;
    private static final int RETURN_MARKER_RADIUS = 1;
    private static final int REGION_CHUNKS = 32;

    private static final HunterAtlasData.Bounds EVERYWHERE = new HunterAtlasData.Bounds(Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);

    private final Object owner;
    private final long revision;
    private final Set<Long> veil;
    private final HunterAtlasPlan plan;
    private final Map<Long, long[]> flown;
    private final Map<Layer, List<HunterAtlasTerrainTile.Rect>> unbounded = new EnumMap<>(Layer.class);

    HunterAtlasOverlayLayers(Object owner, long revision, Set<Long> veil, HunterAtlasPlan plan, Map<Long, long[]> flown) {
        this.owner = owner;
        this.revision = revision;
        this.veil = veil;
        this.plan = plan;
        this.flown = flown;
    }

    Object owner() { return owner; }

    long revision() { return revision; }

    List<HunterAtlasTerrainTile.Rect> visible(Layer layer, HunterAtlasData.Bounds bounds) {
        if (layer == Layer.FLOWN) return within(layer, bounds);
        return unbounded.computeIfAbsent(layer, key -> within(key, EVERYWHERE)).stream()
            .filter(rect -> rect.x() + rect.width() >= bounds.minX() && rect.x() <= bounds.maxX() && rect.z() + rect.height() >= bounds.minZ() && rect.z() <= bounds.maxZ()).toList();
    }

    public enum Layer {
        FLOWN(HunterMapTheme.FLOWN_TRACE), VEIL(HunterMapTheme.SELECTED & 0xffffff | PLAN_ALPHA), UNREACHED(HunterMapTheme.PLAN_UNREACHED & 0xffffff | PLAN_ALPHA),
        REACHED(HunterMapTheme.PLAN_REACHED & 0xffffff | PLAN_ALPHA), RETURN(0xff4de1ff);

        final int color;

        Layer(int color) { this.color = color; }
    }

    HunterTerrainTileBuilder.Source source(Layer layer) {
        return new HunterTerrainTileBuilder.Source() {
            @Override public long signature(HunterTerrainRects.Region region) {
                List<HunterAtlasTerrainTile.Rect> rects = layerRects(layer, region);
                return 31L * rects.size() + rects.hashCode();
            }

            @Override public List<HunterAtlasTerrainTile.Rect> rects(HunterTerrainRects.Region region, int level) { return layerRects(layer, region); }
        };
    }

    private List<HunterAtlasTerrainTile.Rect> layerRects(Layer layer, HunterTerrainRects.Region region) {
        return within(layer, new HunterAtlasData.Bounds(region.minX() * REGION_CHUNKS, region.minZ() * REGION_CHUNKS,
            (region.maxX() + 1) * REGION_CHUNKS, (region.maxZ() + 1) * REGION_CHUNKS));
    }

    List<HunterAtlasTerrainTile.Rect> within(Layer layer, HunterAtlasData.Bounds bounds) {
        List<HunterAtlasTerrainTile.Rect> found = switch (layer) {
            case FLOWN -> flownRects(bounds);
            case VEIL -> veil.isEmpty() ? HunterAtlasScene.planBlocks(plan, HunterAtlasPlan.Observation.PREVIEW, bounds) : HunterVeilRects.of(veil, bounds);
            case UNREACHED -> HunterAtlasScene.planBlocks(plan, HunterAtlasPlan.Observation.REMAINING, bounds);
            case REACHED -> HunterAtlasScene.planBlocks(plan, HunterAtlasPlan.Observation.OBSERVED, bounds);
            case RETURN -> plan.returnCell() == null ? List.of() : List.of(new HunterAtlasTerrainTile.Rect(HunterCell.x(plan.returnCell()) - RETURN_MARKER_RADIUS,
                HunterCell.z(plan.returnCell()) - RETURN_MARKER_RADIUS, 2 * RETURN_MARKER_RADIUS + 1, 2 * RETURN_MARKER_RADIUS + 1, 0, HunterAtlasCellKind.DECORATION));
        };
        return found.stream().map(rect -> new HunterAtlasTerrainTile.Rect(rect.x(), rect.z(), rect.width(), rect.height(), layer.color, rect.kind())).toList();
    }

    private List<HunterAtlasTerrainTile.Rect> flownRects(HunterAtlasData.Bounds bounds) {
        List<HunterAtlasTerrainTile.Rect> rects = new ArrayList<>();
        for (Map.Entry<Long, long[]> region : flown.entrySet()) {
            int minX = HunterCell.x(region.getKey()) * REGION_CHUNKS, minZ = HunterCell.z(region.getKey()) * REGION_CHUNKS;
            if (minX + REGION_CHUNKS < bounds.minX() || minX > bounds.maxX() || minZ + REGION_CHUNKS < bounds.minZ() || minZ > bounds.maxZ()) continue;
            for (int row = 0; row < REGION_CHUNKS; row++) addRuns(rects, region.getValue(), minX, minZ + row, row);
        }
        return rects;
    }

    private static void addRuns(List<HunterAtlasTerrainTile.Rect> rects, long[] words, int minX, int z, int row) {
        int start = -1;
        for (int column = 0; column <= REGION_CHUNKS; column++) {
            int bit = row * REGION_CHUNKS + column;
            boolean on = column < REGION_CHUNKS && (words[bit / Long.SIZE] & 1L << bit % Long.SIZE) != 0;
            if (on && start < 0) start = column;
            else if (!on && start >= 0) {
                rects.add(new HunterAtlasTerrainTile.Rect(minX + start, z, column - start, 1, 0, HunterAtlasCellKind.DECORATION));
                start = -1;
            }
        }
    }
}
