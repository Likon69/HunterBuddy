package com.hunterbuddy.modules.highwaynav.xaero;

import java.util.Comparator;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.minimap.waypoint.set.WaypointSet;
import xaero.hud.minimap.world.MinimapWorld;

public final class XaeroWaypoints {
    private final MinecraftClient mc = MinecraftClient.getInstance();

    public List<TempWaypoint> temporary() {
        WaypointSet set = currentSet();
        if (set == null) return List.of();
        return waypoints(set).stream().filter(Waypoint::isTemporary).map(XaeroWaypoints::wrap).toList();
    }

    public TempWaypoint oldest() {
        return temporary().stream().min(Comparator.comparingLong(TempWaypoint::createdAt)).orElse(null);
    }

    public boolean delete(TempWaypoint target) {
        WaypointSet set = currentSet();
        if (set == null) return false;
        Waypoint found = waypoints(set).stream()
            .filter(waypoint -> waypoint.getX() == target.x() && waypoint.getZ() == target.z() && waypoint.getCreatedAt() == target.createdAt())
            .findFirst().orElse(null);
        if (found == null) return false;
        set.remove(found);
        refresh();
        return true;
    }

    @SuppressWarnings("unchecked")
    private static List<Waypoint> waypoints(WaypointSet set) {
        return (List<Waypoint>) set.getWaypoints();
    }

    private static TempWaypoint wrap(Waypoint waypoint) {
        return new TempWaypoint(waypoint.getX(), waypoint.getY(), waypoint.getZ(), waypoint.getName(), waypoint.getCreatedAt());
    }

    private WaypointSet currentSet() {
        MinimapSession session = BuiltInHudModules.MINIMAP.getCurrentSession();
        if (session == null) return null;
        MinimapWorld world = session.getWorldManager().getCurrentWorld();
        return world == null ? null : world.getCurrentWaypointSet();
    }

    private void refresh() {
        if (mc.player == null || mc.world == null || !XaeroMods.worldMapLoaded()) return;
        xaero.map.mods.SupportMods.xaeroMinimap.requestWaypointsRefresh();
    }
}
