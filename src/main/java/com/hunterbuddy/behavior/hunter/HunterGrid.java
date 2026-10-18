package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class HunterGrid {
    public final Map<Long, HunterRegion> regions = new LinkedHashMap<>();
    public final Map<String, HunterNode> nodes = new HashMap<>();
    public final Map<String, HunterSegment> segments = new HashMap<>();
    public final Set<String> traversed = new HashSet<>();
    public final Map<String, HunterFrontier> frontier = new HashMap<>();
    public final Map<String, HunterPortal> portals = new HashMap<>();
    public final HunterSpatialIndex<HunterNode> nodeIndex = new HunterSpatialIndex<>();
    public final HunterSpatialIndex<HunterSegment> segmentIndex = new HunterSpatialIndex<>();
    public final HunterSpatialIndex<HunterPortal> portalIndex = new HunterSpatialIndex<>();
    public final Set<String> changedNodes = new HashSet<>();
    public final Set<String> waypointChanges = new HashSet<>();
    public final Set<String> waypointRemoved = new HashSet<>();
    public final Map<Integer, Long> squareCounts = new HashMap<>();
    public final HunterMeasurements measurements = new HunterMeasurements();
    public int measuredVd;
    public int measuredWidthSamples;

    public HunterCell cell(int x, int z) {
        HunterRegion region = regions.get(HunterRegion.key(x, z));
        return region == null ? null : region.cell(x, z);
    }

    public HunterRegion region(int x, int z) {
        return regions.computeIfAbsent(HunterRegion.key(x, z), key -> new HunterRegion(Math.floorDiv(x, 32), Math.floorDiv(z, 32)));
    }

    public void put(HunterCell cell) {
        region(cell.x(), cell.z()).put(cell);
    }

    public boolean visited(long key) {
        HunterRegion region = regions.get(HunterRegion.key(HunterCell.x(key), HunterCell.z(key)));
        if (region == null) return false;
        int index = Math.floorMod(HunterCell.z(key), 32) * 32 + Math.floorMod(HunterCell.x(key), 32);
        return ((region.states[index] & 0xffff) >> 8 & HunterCell.VISITED) != 0;
    }

    public void visit(long key) {
        region(HunterCell.x(key), HunterCell.z(key)).visit(HunterCell.x(key), HunterCell.z(key));
    }

    public void putNode(HunterNode node) {
        nodes.put(node.id, node);
        region(node.chunkX, node.chunkZ).nodes.add(node.id);
        nodeIndex.put(node.id, node.chunkX, node.chunkZ, node.chunkX, node.chunkZ, node);
        changedNodes.add(node.id);
        if (node.kind == HunterNode.Kind.SQUARE || node.kind == HunterNode.Kind.END) waypointChanges.add(node.id);
        touch(node.chunkX, node.chunkZ);
    }

    public void removeNode(String id, boolean invalid) {
        HunterNode node = nodes.remove(id);
        if (node == null) return;
        nodeIndex.remove(id);
        HunterRegion region = regions.get(HunterRegion.key(node.chunkX, node.chunkZ));
        if (region != null) region.nodes.remove(id);
        changedNodes.remove(id);
        waypointChanges.remove(id);
        if (invalid && (node.kind == HunterNode.Kind.SQUARE || node.kind == HunterNode.Kind.END)) waypointRemoved.add(id);
        if (invalid) touch(node.chunkX, node.chunkZ);
    }

    public void putSegment(HunterSegment segment) {
        HunterSegment previous = segments.put(segment.id(), segment);
        if (previous != null) {
            long previousAnchor = previous.centerline().get(previous.centerline().size() / 2);
            HunterRegion previousRegion = regions.get(HunterRegion.key(HunterCell.x(previousAnchor), HunterCell.z(previousAnchor)));
            if (previousRegion != null) { previousRegion.segments.remove(segment.id()); previousRegion.revision++; }
        }
        long anchor = segment.centerline().get(segment.centerline().size() / 2);
        region(HunterCell.x(anchor), HunterCell.z(anchor)).segments.add(segment.id());
        int minX = segment.centerline().stream().mapToInt(HunterCell::x).min().orElseThrow();
        int minZ = segment.centerline().stream().mapToInt(HunterCell::z).min().orElseThrow();
        int maxX = segment.centerline().stream().mapToInt(HunterCell::x).max().orElseThrow();
        int maxZ = segment.centerline().stream().mapToInt(HunterCell::z).max().orElseThrow();
        segmentIndex.put(segment.id(), minX, minZ, maxX, maxZ, segment);
        touch(HunterCell.x(anchor), HunterCell.z(anchor));
    }

    public void removeSegment(String id) {
        HunterSegment segment = segments.remove(id);
        if (segment == null) return;
        segmentIndex.remove(id);
        long anchor = segment.centerline().get(segment.centerline().size() / 2);
        HunterRegion region = regions.get(HunterRegion.key(HunterCell.x(anchor), HunterCell.z(anchor)));
        if (region != null) { region.segments.remove(id); region.revision++; }
        traversed.remove(id);
        removeFrontier(id + ":A");
        removeFrontier(id + ":B");
    }

    public void putFrontier(HunterFrontier branch) {
        removeFrontier(branch.id());
        frontier.put(branch.id(), branch);
        region(HunterCell.x(branch.target()), HunterCell.z(branch.target())).frontier.add(branch.id());
        touch(HunterCell.x(branch.target()), HunterCell.z(branch.target()));
    }

    public void removeFrontier(String id) {
        HunterFrontier branch = frontier.remove(id);
        if (branch == null) return;
        HunterRegion region = regions.get(HunterRegion.key(HunterCell.x(branch.target()), HunterCell.z(branch.target())));
        if (region != null) {
            region.frontier.remove(id);
            region.revision++;
        }
    }

    public void putPortal(HunterPortal portal) {
        removePortal(portal.id());
        portals.put(portal.id(), portal);
        int x = (int) Math.floor(portal.x() / 16);
        int z = (int) Math.floor(portal.z() / 16);
        region(x, z).portals.add(portal.id());
        portalIndex.put(portal.id(), x, z, x, z, portal);
        touch(x, z);
    }

    public void removePortal(String id) {
        HunterPortal portal = portals.remove(id);
        if (portal == null) return;
        portalIndex.remove(id);
        int x = (int) Math.floor(portal.x() / 16);
        int z = (int) Math.floor(portal.z() / 16);
        HunterRegion region = regions.get(HunterRegion.key(x, z));
        if (region != null) region.portals.remove(id);
        touch(x, z);
    }

    public void touch(int x, int z) {
        HunterRegion region = regions.get(HunterRegion.key(x, z));
        if (region != null) region.revision++;
    }

    public Map<Long, HunterCell> cells(int x, int z, int radius) {
        Map<Long, HunterCell> selected = new HashMap<>();
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            HunterCell cell = cell(x + dx, z + dz);
            if (cell != null) selected.put(HunterCell.key(cell.x(), cell.z()), cell);
        }
        return selected;
    }

    public HunterRegionSnapshot snapshot(long key) {
        HunterRegion region = regions.get(key);
        List<HunterSegment> localSegments = region.segments.stream().map(segments::get).filter(value -> value != null).toList();
        Set<String> localTraversed = new HashSet<>(region.segments);
        localTraversed.retainAll(traversed);
        return new HunterRegionSnapshot(region.x, region.z,
            region.frontier.stream().map(frontier::get).filter(value -> value != null).toList(),
            region.nodes.stream().map(nodes::get).filter(value -> value != null).map(HunterNode::snapshot).toList(),
            localSegments, Set.copyOf(localTraversed), region.portals.stream().map(portals::get).filter(value -> value != null).toList(),
            region.states.clone(), region.firstSeen.clone(), region.lastSeen.clone(), region.arrivalMs.clone(), region.widths.clone());
    }

    public void install(HunterRegionSnapshot snapshot) {
        long key = HunterCell.key(snapshot.x(), snapshot.z());
        if (regions.containsKey(key)) return;
        HunterRegion region = snapshot.region();
        regions.put(key, region);
        snapshot.nodes().forEach(this::putNode);
        snapshot.segments().forEach(this::putSegment);
        snapshot.frontier().forEach(this::putFrontier);
        snapshot.portals().forEach(this::putPortal);
        traversed.addAll(snapshot.traversed());
        region.savedRevision = region.revision;
    }

    public void evict(long key) {
        HunterRegion region = regions.get(key);
        if (region == null) return;
        for (String id : new ArrayList<>(region.nodes)) removeNode(id, false);
        for (String id : new ArrayList<>(region.segments)) {
            segments.remove(id);
            segmentIndex.remove(id);
            traversed.remove(id);
        }
        for (String id : region.frontier) frontier.remove(id);
        for (String id : new ArrayList<>(region.portals)) {
            portals.remove(id);
            portalIndex.remove(id);
        }
        regions.remove(key);
    }
}
