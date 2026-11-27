package com.hunterbuddy.behavior.hunter.map.atlas;

public final class HunterAtlasGroupLabel {
    private HunterAtlasGroupLabel() {}

    public static String of(HunterAtlasScene.Group group) {
        long portals = group.marks().stream().filter(mark -> mark.marker().portal()).count();
        long others = group.marks().size() - portals;
        if (portals == 0) return others + " markers";
        String label = portals + (portals == 1 ? " portal" : " portals");
        return others == 0 ? label : label + ", " + others + (others == 1 ? " other marker" : " other markers");
    }
}
