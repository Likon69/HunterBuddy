package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.List;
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
    private String lastError = "";

    public HunterWaypoints(Consumer<String> log) {
        this.log = log;
    }

    public void sync(HunterDimension dimension, HunterGrid grid) {
        try {
            MinimapWorld world = WaypointAPI.getMinimapWorld(dimension == HunterDimension.OVERWORLD ? World.OVERWORLD : World.NETHER);
            if (world == null) return;
            WaypointSet set = world.getCurrentWaypointSet();
            MinimapSession session = (MinimapSession) BuiltInHudModules.MINIMAP.getCurrentSession();
            if (set == null || session == null) return;
            boolean changed = false;
            List<Waypoint> obsolete = new ArrayList<>();
            for (Waypoint waypoint : set.getWaypoints()) {
                if (waypoint.getName().startsWith("HunterBot ") && !grid.nodes.containsKey(waypoint.getName().substring(10))) obsolete.add(waypoint);
            }
            for (Waypoint waypoint : obsolete) {
                set.remove(waypoint);
                changed = true;
            }
            for (HunterNode node : grid.nodes.values()) {
                String name = "HunterBot " + node.id;
                boolean exists = false;
                for (Waypoint waypoint : set.getWaypoints()) if (waypoint.getName().equals(name)) exists = true;
                if (!exists) {
                    Waypoint waypoint = new Waypoint((int) node.x(), 64, (int) node.z(), name,
                        node.kind == HunterNode.Kind.SQUARE ? "SQ" : node.kind.name().substring(0, 1),
                        WaypointColor.BLUE, WaypointPurpose.NORMAL, false);
                    waypoint.setYIncluded(false);
                    set.add(waypoint);
                    changed = true;
                }
            }
            if (changed) session.getWorldManagerIO().saveWorld(world);
            lastError = "";
        } catch (Exception | LinkageError ex) {
            String message = "HunterBot Xaero nodes unavailable: " + ex.getMessage();
            if (!message.equals(lastError)) log.accept(message);
            lastError = message;
        }
    }
}
