package com.hunterbuddy.behavior.hunter;

import java.util.EnumSet;
import java.util.Set;

final class HunterMapLayers {
    enum Layer {
        PORTALS("Portals", HunterAtlasData.Marker.BOT_PORTAL, HunterAtlasData.Marker.USER_PORTAL, HunterAtlasData.Marker.PORTAL, HunterAtlasData.Marker.USED_PORTAL),
        ATTEMPTS("Portal attempts", HunterAtlasData.Marker.CHECK),
        CANDIDATES("Base candidates", HunterAtlasData.Marker.CANDIDATE),
        JUNCTIONS("Junctions", HunterAtlasData.Marker.JUNCTION),
        FRONTIERS("Frontiers", HunterAtlasData.Marker.FRONTIER),
        HISTORY("Show route history");

        final String label;
        private final Set<HunterAtlasData.Marker> markers = EnumSet.noneOf(HunterAtlasData.Marker.class);

        Layer(String label, HunterAtlasData.Marker... markers) {
            this.label = label;
            this.markers.addAll(java.util.List.of(markers));
        }
    }

    private static final Set<Layer> shown = EnumSet.of(Layer.PORTALS, Layer.ATTEMPTS, Layer.CANDIDATES, Layer.JUNCTIONS, Layer.FRONTIERS);
    private int hiddenMarkers;

    HunterMapLayers() { refresh(); }

    boolean shown(Layer layer) { return shown.contains(layer); }

    void toggle(Layer layer) {
        if (!shown.remove(layer)) shown.add(layer);
        refresh();
    }

    boolean history() { return shown.contains(Layer.HISTORY); }

    int hiddenMarkers() { return hiddenMarkers; }

    boolean shows(HunterAtlasData.Marker marker) { return (hiddenMarkers >> marker.ordinal() & 1) == 0; }

    private void refresh() {
        hiddenMarkers = 0;
        for (Layer layer : Layer.values()) if (!shown.contains(layer)) for (HunterAtlasData.Marker marker : layer.markers) hiddenMarkers |= 1 << marker.ordinal();
    }
}
