package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.util.math.BlockPos;

public final class HunterPortalReadings {
    private static final long FRAME_REFRESH_MILLIS = 5_000;
    private final Map<String, Long> readAt = new HashMap<>();
    private final Map<Long, String> aliases = new HashMap<>();
    private final Map<String, HunterPortalShape> shapes = new HashMap<>();
    private final Map<String, HunterPortalShape> announced = new HashMap<>();
    private final Set<String> ownLogged = new HashSet<>();
    private final Set<String> floatingLogged = new HashSet<>();

    HunterPortal known(HunterGrid grid, BlockPos point) {
        String id = aliases.get(point.asLong());
        if (id == null) {
            id = shapes.entrySet().stream().filter(entry -> entry.getValue().contains(point)).map(Map.Entry::getKey).findFirst().orElse(null);
            if (id != null) aliases.put(point.asLong(), id);
        }
        return grid.portals().get(id == null ? "seen:" + (point.getX() >> 4) + ":" + (point.getZ() >> 4) : id);
    }

    HunterPortal cached(HunterGrid grid, BlockPos point, long clock) {
        HunterPortal portal = known(grid, point);
        Long previous = portal == null ? null : readAt.get(portal.id());
        return previous != null && clock - previous < FRAME_REFRESH_MILLIS ? portal : null;
    }

    void read(HunterPortal portal, BlockPos point, HunterPortalShape shape, long clock) {
        readAt.put(portal.id(), clock);
        aliases.put(point.asLong(), portal.id());
        aliases.put(HunterPortalGeometry.portalPoint(portal).asLong(), portal.id());
        if (shape == null) shapes.remove(portal.id());
        else shapes.put(portal.id(), shape);
    }

    public HunterPortalShape shape(String id) { return shapes.get(id); }
    boolean noteOwn(String id) { return ownLogged.add(id); }
    boolean noteFloating(String id) { return floatingLogged.add(id); }
    void rememberSeen(String id, HunterPortalShape shape) { announced.putIfAbsent(id, shape); }
    boolean noteSeen(String id, HunterPortalShape shape) { return !shape.equals(announced.put(id, shape)); }
}
