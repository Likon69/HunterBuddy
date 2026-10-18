package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.world.World;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.WaypointPurpose;
import xaero.hud.minimap.waypoint.set.WaypointSet;
import xaero.hud.minimap.world.MinimapWorld;
import xaeroplus.feature.waypoint.WaypointAPI;

public final class HunterWaypoints {
    private final Consumer<String> log;
    private final java.util.Set<HunterDimension> initialized = java.util.EnumSet.noneOf(HunterDimension.class);
    private String lastError = "";
    private final Map<String, HunterCheckPoint> marks = new HashMap<>();

    public HunterWaypoints(Consumer<String> log) { this.log = log; }

    public void hit(String id, HunterCheckPoint point) { marks.put("PORTAL_HIT " + id, point); }

    public void seen(String id, HunterCheckPoint point) { marks.put("PORTAL_SEEN " + id, point); }

    public void sync(HunterDimension dimension, HunterGrid grid) {
        if (initialized.contains(dimension) && grid.waypointChanges.isEmpty() && grid.waypointRemoved.isEmpty()
            && (dimension != HunterDimension.OVERWORLD || marks.isEmpty())) return;
        try {
            MinimapWorld world = WaypointAPI.getMinimapWorld(dimension == HunterDimension.OVERWORLD ? World.OVERWORLD : World.NETHER);
            if (world == null) return;
            WaypointSet set = world.getCurrentWaypointSet();
            MinimapSession session = (MinimapSession) BuiltInHudModules.MINIMAP.getCurrentSession();
            if (set == null || session == null) return;
            Map<String, Waypoint> existing = new HashMap<>();
            var obsolete = new ArrayList<Waypoint>();
            for (Waypoint waypoint : set.getWaypoints()) {
                if (!waypoint.getName().startsWith("HunterBot ")) continue;
                String id = waypoint.getName().substring(10);
                if (id.startsWith("PORTAL_HIT ") || id.startsWith("PORTAL_SEEN ")) existing.put(id, waypoint);
                else if (!id.startsWith("SQUARE:") && !id.startsWith("END:")) obsolete.add(waypoint);
                else existing.put(id, waypoint);
            }
            boolean changed = !obsolete.isEmpty();
            if (dimension == HunterDimension.OVERWORLD) for (var entry : marks.entrySet()) {
                String id = entry.getKey();
                if (existing.containsKey(id)) continue;
                var point = entry.getValue().block();
                Waypoint waypoint = new Waypoint(point.getX(), point.getY(), point.getZ(), "HunterBot " + id,
                    id.startsWith("PORTAL_HIT ") ? "PH" : "PS", WaypointColor.BLUE, WaypointPurpose.NORMAL, false);
                waypoint.setYIncluded(true);
                set.add(waypoint); changed = true;
            }
            obsolete.forEach(set::remove);
            for (String id : grid.waypointRemoved) {
                Waypoint old = existing.remove(id);
                if (old != null) { set.remove(old); changed = true; }
            }
            for (String id : grid.waypointChanges) {
                HunterNode node = grid.nodes.get(id);
                if (node == null || node.kind != HunterNode.Kind.SQUARE && node.kind != HunterNode.Kind.END || existing.containsKey(id)) continue;
                Waypoint waypoint = new Waypoint((int) node.x(), 64, (int) node.z(), "HunterBot " + id,
                    node.kind == HunterNode.Kind.SQUARE ? "SQ" : "E", WaypointColor.BLUE, WaypointPurpose.NORMAL, false);
                waypoint.setYIncluded(false);
                set.add(waypoint);
                changed = true;
            }
            if (changed) session.getWorldManagerIO().saveWorld(world);
            if (dimension == HunterDimension.OVERWORLD) marks.clear();
            grid.waypointChanges.clear();
            grid.waypointRemoved.clear();
            initialized.add(dimension);
            lastError = "";
        } catch (Exception | LinkageError ex) {
            String message = "HunterBot Xaero nodes unavailable: " + ex.getMessage();
            if (!message.equals(lastError)) log.accept(message);
            lastError = message;
        }
    }
}
