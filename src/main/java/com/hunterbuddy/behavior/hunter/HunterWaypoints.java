package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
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
    private static final String PREFIX = "HunterBot ";
    private static final List<String> MANAGED = List.of("PORTAL_HIT ", "PORTAL_SEEN ", "SQUARE:", "END:", "STOP:", "SOURCE ", "ARRIVAL ", "FALLBACK_SOURCE ", "FOUND_STASH ", "FOUND_BASE ");
    private final Consumer<String> log;
    private final java.util.Set<HunterDimension> initialized = java.util.EnumSet.noneOf(HunterDimension.class);
    private String lastError = "";
    private final Map<String, HunterCheckPoint> marks = new HashMap<>();
    private final Map<String, HunterNodeWaypoints.Pin> pins = new HashMap<>();
    private final HunterNodeWaypoints nodePins = new HunterNodeWaypoints();

    public HunterWaypoints(Consumer<String> log) { this.log = log; }

    public void hit(String id, HunterCheckPoint point) { marks.put("PORTAL_HIT " + id, point); }

    public void seen(String id, HunterCheckPoint point) { marks.put("PORTAL_SEEN " + id, point); }

    public void pin(String name, HunterDimension dimension, int x, int z) {
        pins.put(name, new HunterNodeWaypoints.Pin(dimension, name, x, z, "FS"));
    }

    public void sync(HunterDimension dimension, HunterGrid grid) {
        if (initialized.contains(dimension) && grid.waypointChanges.isEmpty() && grid.waypointRemoved.isEmpty() && pins.isEmpty()
            && (dimension != HunterDimension.OVERWORLD || marks.isEmpty())) return;
        try {
            MinimapSession session = (MinimapSession) BuiltInHudModules.MINIMAP.getCurrentSession();
            Map<HunterDimension, Book> books = new EnumMap<>(HunterDimension.class);
            Book current = book(books, dimension);
            if (current == null || session == null) return;
            current.dropObsolete();
            if (dimension == HunterDimension.OVERWORLD) marks.forEach(current::mark);
            for (String id : grid.waypointRemoved) {
                current.remove(id);
                current.remove("ARRIVAL " + id);
                Book other = book(books, dimension.opposite());
                if (other != null) other.remove("SOURCE " + id);
            }
            java.util.Set<String> unplaced = new java.util.HashSet<>();
            for (String id : grid.waypointChanges) {
                HunterNode node = grid.nodes.get(id);
                if (node == null) continue;
                boolean placed = true;
                for (HunterNodeWaypoints.Pin pin : nodePins.pins(node)) placed &= put(books, pin);
                if (!placed) unplaced.add(id);
            }
            pins.values().removeIf(pin -> put(books, pin));
            for (Book book : books.values()) if (book != null && book.changed) session.getWorldManagerIO().saveWorld(book.world);
            if (dimension == HunterDimension.OVERWORLD) marks.clear();
            grid.waypointChanges.clear();
            grid.waypointChanges.addAll(unplaced);
            grid.waypointRemoved.clear();
            initialized.add(dimension);
            lastError = "";
        } catch (Exception | LinkageError ex) {
            String message = "HunterBot Xaero nodes unavailable: " + ex.getMessage();
            if (!message.equals(lastError)) log.accept(message);
            lastError = message;
        }
    }

    private boolean put(Map<HunterDimension, Book> books, HunterNodeWaypoints.Pin pin) {
        Book book = book(books, pin.dimension());
        if (book == null) return false;
        book.put(pin);
        return true;
    }

    private Book book(Map<HunterDimension, Book> books, HunterDimension dimension) {
        if (!books.containsKey(dimension)) books.put(dimension, Book.open(dimension));
        return books.get(dimension);
    }

    private static final class Book {
        private final MinimapWorld world;
        private final WaypointSet set;
        private final Map<String, Waypoint> managed = new HashMap<>();
        private final List<Waypoint> obsolete = new ArrayList<>();
        private boolean changed;

        private Book(MinimapWorld world, WaypointSet set) {
            this.world = world;
            this.set = set;
            for (Waypoint waypoint : set.getWaypoints()) {
                if (!waypoint.getName().startsWith(PREFIX)) continue;
                String id = waypoint.getName().substring(PREFIX.length());
                if (MANAGED.stream().anyMatch(id::startsWith)) managed.put(id, waypoint);
                else obsolete.add(waypoint);
            }
        }

        private static Book open(HunterDimension dimension) {
            MinimapWorld world = WaypointAPI.getMinimapWorld(dimension == HunterDimension.OVERWORLD ? World.OVERWORLD : World.NETHER);
            WaypointSet set = world == null ? null : world.getCurrentWaypointSet();
            return set == null ? null : new Book(world, set);
        }

        private void dropObsolete() {
            obsolete.forEach(set::remove);
            changed |= !obsolete.isEmpty();
            obsolete.clear();
        }

        private void mark(String id, HunterCheckPoint point) {
            if (managed.containsKey(id)) return;
            var block = point.block();
            Waypoint waypoint = new Waypoint(block.getX(), block.getY(), block.getZ(), PREFIX + id,
                id.startsWith("PORTAL_HIT ") ? "PH" : "PS", WaypointColor.BLUE, WaypointPurpose.NORMAL, false);
            waypoint.setYIncluded(true);
            set.add(waypoint);
            managed.put(id, waypoint);
            changed = true;
        }

        private void put(HunterNodeWaypoints.Pin pin) {
            Waypoint known = managed.get(pin.name());
            if (known == null) {
                Waypoint waypoint = new Waypoint(pin.x(), 64, pin.z(), PREFIX + pin.name(), pin.symbol(),
                    WaypointColor.BLUE, WaypointPurpose.NORMAL, false);
                waypoint.setYIncluded(false);
                set.add(waypoint);
                managed.put(pin.name(), waypoint);
            } else if (known.getX() != pin.x() || known.getZ() != pin.z()) {
                known.setX(pin.x());
                known.setZ(pin.z());
            } else return;
            changed = true;
        }

        private void remove(String id) {
            Waypoint old = managed.remove(id);
            if (old == null) return;
            set.remove(old);
            changed = true;
        }
    }
}
