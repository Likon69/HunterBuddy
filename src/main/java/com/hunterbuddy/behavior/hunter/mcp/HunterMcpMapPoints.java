package com.hunterbuddy.behavior.hunter.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.mcp.hunter.McpIds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class HunterMcpMapPoints {
    private static final Set<HunterAtlasData.Marker> LISTED = EnumSet.of(HunterAtlasData.Marker.FRONTIER, HunterAtlasData.Marker.CLOSED,
        HunterAtlasData.Marker.CANDIDATE, HunterAtlasData.Marker.BASE, HunterAtlasData.Marker.BOT_PORTAL, HunterAtlasData.Marker.USER_PORTAL,
        HunterAtlasData.Marker.PORTAL, HunterAtlasData.Marker.USED_PORTAL);
    public static boolean listed(HunterAtlasData.Marker marker) { return LISTED.contains(marker); }

    private static final double TENTH = 10.0;
    private final HunterAtlas atlas;
    private final HunterGrid grid;
    private final HunterGroundPoint bot;
    private int more;

    record Point(int number, HunterAtlasData.Mark mark) {
        double x() { return HunterCell.x(mark.cell()) + .5; }

        double z() { return HunterCell.z(mark.cell()) + .5; }
    }

    HunterMcpMapPoints(HunterAtlas atlas, HunterGrid grid, HunterGroundPoint bot) {
        this.atlas = atlas;
        this.grid = grid;
        this.bot = bot;
    }

    int more() { return more; }

    List<Point> nearest(HunterAtlasData.Bounds covered, HunterGroundPoint center, int limit) {
        List<HunterAtlasData.Mark> inside = atlas.marks().stream().filter(mark -> LISTED.contains(mark.marker()))
            .filter(mark -> within(covered, mark.cell()))
            .sorted(Comparator.comparingDouble(mark -> Math.hypot(HunterCell.x(mark.cell()) + .5 - center.x(), HunterCell.z(mark.cell()) + .5 - center.z()))).toList();
        more = Math.max(0, inside.size() - limit);
        List<Point> points = new ArrayList<>();
        for (int index = 0; index < Math.min(limit, inside.size()); index++) points.add(new Point(index + 1, inside.get(index)));
        return points;
    }

    JsonArray json(List<Point> points, McpIds ids, String scope) {
        JsonArray array = new JsonArray();
        for (Point point : points) array.add(item(point, ids, scope));
        return array;
    }

    private JsonObject item(Point point, McpIds ids, String scope) {
        double dx = point.x() - bot.x(), dz = point.z() - bot.z();
        JsonObject item = new JsonObject();
        item.addProperty("n", point.number());
        item.addProperty("id", ids.encode(scope, point.mark().id()));
        item.addProperty("type", type(point.mark()));
        item.addProperty("dx", tenths(dx));
        item.addProperty("dz", tenths(dz));
        item.addProperty("distanceChunks", tenths(Math.hypot(dx, dz)));
        item.addProperty("era", era(point.mark().cell()));
        return item;
    }

    private String era(long cell) {
        HunterCell known = grid == null ? null : grid.cell(HunterCell.x(cell), HunterCell.z(cell));
        return known == null ? "unknown" : known.era().name();
    }

    private static String type(HunterAtlasData.Mark mark) {
        if (mark.id().startsWith(HunterAtlas.EXIT_PREFIX)) return "exit";
        String name = mark.marker().name().toLowerCase(Locale.ROOT);
        return name.contains("portal") ? "portal" : name;
    }

    private static boolean within(HunterAtlasData.Bounds area, long cell) {
        return HunterCell.x(cell) >= area.minX() && HunterCell.x(cell) <= area.maxX() && HunterCell.z(cell) >= area.minZ() && HunterCell.z(cell) <= area.maxZ();
    }

    private static double tenths(double value) { return Math.round(value * TENTH) / TENTH; }
}
