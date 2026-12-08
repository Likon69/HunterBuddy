package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import meteordevelopment.meteorclient.settings.Setting;

public final class HunterMapLayers {
    public enum Layer {
        PORTALS("Portals (grouped)", HunterAtlasData.Marker.BOT_PORTAL, HunterAtlasData.Marker.USER_PORTAL, HunterAtlasData.Marker.PORTAL, HunterAtlasData.Marker.USED_PORTAL,
            HunterAtlasData.Marker.REFUSED_BOT_PORTAL, HunterAtlasData.Marker.REFUSED_USER_PORTAL, HunterAtlasData.Marker.REFUSED_PORTAL, HunterAtlasData.Marker.REFUSED_USED_PORTAL),
        CANDIDATES("Interest points", HunterAtlasData.Marker.CANDIDATE),
        JUNCTIONS("Junctions", HunterAtlasData.Marker.JUNCTION),
        FRONTIERS("Frontiers", HunterAtlasData.Marker.FRONTIER),
        HISTORY("Show route history");

        public final String label;
        private final Set<HunterAtlasData.Marker> markers = EnumSet.noneOf(HunterAtlasData.Marker.class);

        Layer(String label, HunterAtlasData.Marker... markers) {
            this.label = label;
            this.markers.addAll(java.util.List.of(markers));
        }

        public String settingName() { return "hunter-map-layer-" + name().toLowerCase(Locale.ROOT); }

        public boolean defaultShown() { return DEFAULTS.contains(this); }
    }

    private static final Set<Layer> DEFAULTS = Set.of(Layer.PORTALS, Layer.CANDIDATES, Layer.FRONTIERS);
    private static final Set<Layer> shown = EnumSet.copyOf(DEFAULTS);
    private static volatile Map<Layer, Setting<Boolean>> preferences = Map.of();

    public static void bind(Map<Layer, Setting<Boolean>> settings) { preferences = Map.copyOf(settings); }

    static boolean shown(Layer layer) {
        Setting<Boolean> setting = preferences.get(layer);
        return setting == null ? shown.contains(layer) : setting.get();
    }

    void toggle(Layer layer) {
        Setting<Boolean> setting = preferences.get(layer);
        if (setting != null) setting.set(!setting.get());
        else if (!shown.remove(layer)) shown.add(layer);
    }

    public static boolean history() { return shown(Layer.HISTORY); }

    public int hiddenMarkers() {
        int hidden = 0;
        for (Layer layer : Layer.values()) if (!shown(layer)) for (HunterAtlasData.Marker marker : layer.markers) hidden |= 1 << marker.ordinal();
        return hidden;
    }

    public boolean shows(HunterAtlasData.Marker marker) { return (hiddenMarkers() >> marker.ordinal() & 1) == 0; }
}
