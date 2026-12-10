package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGridBits;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionPlan;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

final class HunterMapVisible {
    record Scope(HunterDimension dimension, HunterAtlasCanvas.View view, List<HunterAtlasData.Mark> points) {
        Scope { points = List.copyOf(points); }
    }
    private record SelectedKey(HunterDimension dimension, Set<String> ids, int loaded, long marks) {}

    private final String server;
    private final Supplier<HunterDimension> dimension;
    private final HunterMapViewport viewport;
    private final HunterMapLayers layers;
    private final HunterMapBranchSelection selection;
    private final Supplier<HunterAtlasCanvas.View> view;
    private SelectedKey selectedKey;
    private Set<String> idsKept = Set.of();
    private List<HunterAtlasData.Mark> selected = List.of();

    HunterMapVisible(String server, Supplier<HunterDimension> dimension, HunterMapViewport viewport, HunterMapLayers layers,
                     HunterMapBranchSelection selection, Supplier<HunterAtlasCanvas.View> view) {
        this.server = server;
        this.dimension = dimension;
        this.viewport = viewport;
        this.layers = layers;
        this.selection = selection;
        this.view = view;
    }

    Scope scope() { return new Scope(dimension.get(), view.get(), points()); }

    private List<HunterAtlasData.Mark> points() {
        HunterAtlasData.Bounds screen = view.get().screen();
        double halfX = (screen.maxX() - screen.minX()) / 2 / viewport.scale(), halfZ = (screen.maxZ() - screen.minZ()) / 2 / viewport.scale();
        return HunterMapForgottenPoints.visible(HunterAtlasMaps.atlas(server, dimension.get()), layers, viewport.center().x(), viewport.center().z(), halfX, halfZ);
    }

    List<HunterAtlasData.Mark> selectedPoints() {
        HunterDimension current = dimension.get();
        HunterAtlas atlas = HunterAtlasMaps.atlas(server, current);
        if (!selection.ids().equals(idsKept)) idsKept = new HashSet<>(selection.ids());
        SelectedKey key = new SelectedKey(current, idsKept, atlas.loaded(), atlas.marksRevision());
        if (!key.equals(selectedKey)) {
            long started = System.nanoTime();
            selected = HunterMapForgetting.selectedPoints(server, current, key.ids());
            selectedKey = key;
            HunterMapSlow.note("selectedPoints ids=" + key.ids().size(), started);
        }
        return selected;
    }

    void forgetPoints(HunterMapOrders.Kind kind, List<HunterAtlasData.Mark> marks, Predicate<HunterSelectionPlan.Step> planned) {
        HunterMapForgetting.forgetPoints(server, dimension.get(), kind, marks, planned);
    }

    boolean contains(HunterSelectionPlan.Step step) {
        if (step.start() == null) return false;
        HunterAtlasData.Bounds screen = view.get().screen();
        double halfX = (screen.maxX() - screen.minX()) / 2 / viewport.scale(), halfZ = (screen.maxZ() - screen.minZ()) / 2 / viewport.scale();
        return Math.abs(HunterCell.x(step.start()) + .5 - viewport.center().x()) <= halfX && Math.abs(HunterCell.z(step.start()) + .5 - viewport.center().z()) <= halfZ;
    }

    HunterGridBits.Rect zone() {
        HunterAtlasData.Bounds screen = view.get().screen();
        double halfX = (screen.maxX() - screen.minX()) / 2 / viewport.scale(), halfZ = (screen.maxZ() - screen.minZ()) / 2 / viewport.scale();
        return new HunterGridBits.Rect((int) Math.floor(viewport.center().x() - halfX), (int) Math.floor(viewport.center().x() + halfX),
            (int) Math.floor(viewport.center().z() - halfZ), (int) Math.floor(viewport.center().z() + halfZ));
    }

    int regions() { return HunterMapForgetting.regions(zone()); }
}
