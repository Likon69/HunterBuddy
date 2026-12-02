package com.hunterbuddy.behavior.hunter.map.atlas;

public final class HunterAtlasGroupLabel {
    public record Badge(String label, int color) {}

    private enum Family {
        BASES("B", "Bases", HunterAtlasData.Marker.BASE.color),
        STASHES("S", "Stashes", HunterAtlasData.Mark.STASH_COLOR),
        CANDIDATES("I", "Candidates", HunterAtlasData.Marker.CANDIDATE.color),
        PORTALS("P", "Portals", HunterAtlasData.Marker.PORTAL.color),
        FRONTIERS("F", "Frontiers", HunterAtlasData.Marker.FRONTIER.color),
        JUNCTIONS("J", "Junctions", HunterAtlasData.Marker.JUNCTION.color),
        CLOSED("C", "Closed ends", HunterAtlasData.Marker.CLOSED.color);

        private final String tag;
        private final String label;
        private final int color;

        Family(String tag, String label, int color) { this.tag = tag; this.label = label; this.color = color; }
    }

    private HunterAtlasGroupLabel() {}

    public static Badge badge(HunterAtlasScene.Group group) {
        var composition = group.composition();
        Family family = composition.bases() > 0 ? Family.BASES
            : composition.stashes() > 0 ? Family.STASHES : family(group.principal());
        int count = count(composition, family);
        String tag = family == Family.PORTALS && group.uniform() ? group.principal().tag : family.tag;
        String label = tag + Math.min(99, count) + (count > 99 || count < composition.total() ? "+" : "");
        int color = family == Family.PORTALS ? group.principal().color : family.color;
        return new Badge(label, color);
    }

    public static String of(HunterAtlasScene.Group group) {
        var composition = group.composition();
        StringBuilder label = new StringBuilder("Total: ").append(composition.total());
        for (Family family : Family.values()) {
            int count = count(composition, family);
            if (count > 0) label.append('\n').append(family.label).append(": ").append(count);
        }
        return label.toString();
    }

    private static int count(HunterAtlasScene.Composition composition, Family family) {
        return switch (family) {
            case BASES -> composition.bases();
            case STASHES -> composition.stashes();
            case CANDIDATES -> composition.count(HunterAtlasData.Marker.CANDIDATE);
            case PORTALS -> composition.portals();
            case FRONTIERS -> composition.count(HunterAtlasData.Marker.FRONTIER);
            case JUNCTIONS -> composition.count(HunterAtlasData.Marker.JUNCTION);
            case CLOSED -> composition.count(HunterAtlasData.Marker.CLOSED);
        };
    }

    private static Family family(HunterAtlasData.Marker marker) {
        return switch (marker) {
            case BASE -> Family.BASES;
            case CANDIDATE -> Family.CANDIDATES;
            case FRONTIER -> Family.FRONTIERS;
            case JUNCTION -> Family.JUNCTIONS;
            case CLOSED -> Family.CLOSED;
            case BOT_PORTAL, USER_PORTAL, PORTAL, USED_PORTAL, REFUSED_BOT_PORTAL, REFUSED_USER_PORTAL, REFUSED_PORTAL, REFUSED_USED_PORTAL -> Family.PORTALS;
        };
    }
}
