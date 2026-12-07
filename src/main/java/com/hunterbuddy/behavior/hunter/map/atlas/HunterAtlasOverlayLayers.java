package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class HunterAtlasOverlayLayers {
    private static final int PLAN_ALPHA = 0x26000000;
    private static final int RETURN_MARKER_RADIUS = 1;
    private static final int REGION_CHUNKS = 32;
    private static final int VIEW_MARGIN_CHUNKS = 16;

    static final HunterAtlasData.Bounds EVERYWHERE = new HunterAtlasData.Bounds(Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);

    private final HunterAtlas owner;
    private final long revision;
    private final HunterAtlasPlan plan;
    private final Map<Long, long[]> flown;
    private final Map<Layer, List<HunterAtlasTerrainTile.Rect>> unbounded = new EnumMap<>(Layer.class);
    private final Map<Layer, Window> windows = new EnumMap<>(Layer.class);

    private record Window(HunterAtlasData.Bounds zone, List<HunterAtlasTerrainTile.Rect> source, List<HunterAtlasTerrainTile.Rect> rects) {}

    HunterAtlasOverlayLayers(HunterAtlas owner, long revision, HunterAtlasPlan plan, Map<Long, long[]> flown) {
        this.owner = owner;
        this.revision = revision;
        this.plan = plan;
        this.flown = flown;
    }

    HunterAtlas owner() { return owner; }

    long revision() { return revision; }

    List<HunterAtlasTerrainTile.Rect> visible(Layer layer, HunterAtlasData.Bounds bounds) {
        List<HunterAtlasTerrainTile.Rect> source = layer == Layer.FLOWN ? null : sourceOf(layer);
        Window window = windows.get(layer);
        if (window == null || window.source() != source || !covers(window.zone(), bounds)) {
            HunterAtlasData.Bounds zone = widened(bounds);
            window = new Window(zone, source, source == null ? within(layer, zone) : overlapping(source, zone));
            windows.put(layer, window);
        }
        return window.rects();
    }

    private List<HunterAtlasTerrainTile.Rect> sourceOf(Layer layer) {
        return layer == Layer.VEIL && owner.veilSize() > 0 ? owner.veilRects() : unbounded.computeIfAbsent(layer, this::unboundedRects);
    }

    private static boolean covers(HunterAtlasData.Bounds zone, HunterAtlasData.Bounds bounds) {
        return zone.minX() <= bounds.minX() && zone.minZ() <= bounds.minZ() && zone.maxX() >= bounds.maxX() && zone.maxZ() >= bounds.maxZ();
    }

    private static HunterAtlasData.Bounds widened(HunterAtlasData.Bounds bounds) {
        return new HunterAtlasData.Bounds(bounds.minX() - VIEW_MARGIN_CHUNKS, bounds.minZ() - VIEW_MARGIN_CHUNKS, bounds.maxX() + VIEW_MARGIN_CHUNKS, bounds.maxZ() + VIEW_MARGIN_CHUNKS);
    }

    private static List<HunterAtlasTerrainTile.Rect> overlapping(List<HunterAtlasTerrainTile.Rect> rects, HunterAtlasData.Bounds bounds) {
        return rects.stream()
            .filter(rect -> rect.x() + rect.width() >= bounds.minX() && rect.x() <= bounds.maxX() && rect.z() + rect.height() >= bounds.minZ() && rect.z() <= bounds.maxZ()).toList();
    }

    private List<HunterAtlasTerrainTile.Rect> unboundedRects(Layer layer) {
        return layer == Layer.VEIL ? tinted(previewBlocks(EVERYWHERE), Layer.VEIL) : within(layer, EVERYWHERE);
    }

    private List<HunterAtlasTerrainTile.Rect> previewBlocks(HunterAtlasData.Bounds bounds) {
        return HunterAtlasScene.planBlocks(plan, HunterAtlasPlan.Observation.PREVIEW, bounds);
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
            case VEIL -> owner.veilSize() == 0 ? previewBlocks(bounds) : HunterVeilRects.of(owner.veilCells(), bounds);
            case UNREACHED -> HunterAtlasScene.planBlocks(plan, HunterAtlasPlan.Observation.REMAINING, bounds);
            case REACHED -> HunterAtlasScene.planBlocks(plan, HunterAtlasPlan.Observation.OBSERVED, bounds);
            case RETURN -> plan.returnCell() == null ? List.of() : List.of(new HunterAtlasTerrainTile.Rect(HunterCell.x(plan.returnCell()) - RETURN_MARKER_RADIUS,
                HunterCell.z(plan.returnCell()) - RETURN_MARKER_RADIUS, 2 * RETURN_MARKER_RADIUS + 1, 2 * RETURN_MARKER_RADIUS + 1, 0, HunterAtlasCellKind.DECORATION));
        };
        return tinted(found, layer);
    }

    static List<HunterAtlasTerrainTile.Rect> tinted(List<HunterAtlasTerrainTile.Rect> found, Layer layer) {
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
