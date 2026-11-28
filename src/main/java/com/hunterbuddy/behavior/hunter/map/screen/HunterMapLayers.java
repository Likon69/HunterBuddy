package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import java.util.EnumSet;
import java.util.Set;

public final class HunterMapLayers {
    enum Layer {
        PORTALS("Portals (grouped)", HunterAtlasData.Marker.BOT_PORTAL, HunterAtlasData.Marker.USER_PORTAL, HunterAtlasData.Marker.PORTAL, HunterAtlasData.Marker.USED_PORTAL,
            HunterAtlasData.Marker.REFUSED_BOT_PORTAL, HunterAtlasData.Marker.REFUSED_USER_PORTAL, HunterAtlasData.Marker.REFUSED_PORTAL, HunterAtlasData.Marker.REFUSED_USED_PORTAL),
        ATTEMPTS("Portal attempts", HunterAtlasData.Marker.CHECK),
        CANDIDATES("Interest points", HunterAtlasData.Marker.CANDIDATE),
        JUNCTIONS("Junctions", HunterAtlasData.Marker.JUNCTION),
        FRONTIERS("Frontiers", HunterAtlasData.Marker.FRONTIER),
        TURN_BACKS("Turn-backs", HunterAtlasData.Marker.TURN_BACK),
        HISTORY("Show route history");

        final String label;
        private final Set<HunterAtlasData.Marker> markers = EnumSet.noneOf(HunterAtlasData.Marker.class);

        Layer(String label, HunterAtlasData.Marker... markers) {
            this.label = label;
            this.markers.addAll(java.util.List.of(markers));
        }
    }

    private static final Set<Layer> shown = EnumSet.of(Layer.PORTALS, Layer.ATTEMPTS, Layer.FRONTIERS, Layer.TURN_BACKS);
    private int hiddenMarkers;

    HunterMapLayers() { refresh(); }

    boolean shown(Layer layer) { return shown.contains(layer); }

    void toggle(Layer layer) {
        if (!shown.remove(layer)) shown.add(layer);
        refresh();
    }

    boolean history() { return shown.contains(Layer.HISTORY); }

    public int hiddenMarkers() { return hiddenMarkers; }

    public boolean shows(HunterAtlasData.Marker marker) { return (hiddenMarkers >> marker.ordinal() & 1) == 0; }

    private void refresh() {
        hiddenMarkers = 0;
        for (Layer layer : Layer.values()) if (!shown.contains(layer)) for (HunterAtlasData.Marker marker : layer.markers) hiddenMarkers |= 1 << marker.ordinal();
    }
}
