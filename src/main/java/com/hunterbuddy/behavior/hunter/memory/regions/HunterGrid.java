package com.hunterbuddy.behavior.hunter.memory.regions;

import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRecord;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZone;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalReadings;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterMeasurements;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignalCounts;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignalPolicy;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTrailCensus;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class HunterGrid {
    private final HunterTrailMap trailMap = new HunterTrailMap();
    private final Set<Long> loadedChunks = new HashSet<>();
    private final HunterChunkBits received = new HunterChunkBits();
    private final HunterChunkBits flown = new HunterChunkBits();
    private boolean restored;
    private volatile HunterGridBits.Rect[] zones = new HunterGridBits.Rect[0];
    private boolean zonesChanged;
    private long perceptionRevision;
    private long portalEpoch;
    private final Set<Long> changedRegions = new HashSet<>();
    public void loaded(long key) {
        received.add(key);
        if (loadedChunks.add(key)) {
            perceptionRevision++;
            changedRegions.add(HunterRegion.key(HunterCell.x(key), HunterCell.z(key)));
        }
    }
    public boolean isLoaded(long key) { return loadedChunks.contains(key); }
    public boolean wasReceived(long key) { return received.has(key); }
    public boolean wasFlown(long key) { return flown.has(key); }
    public void noteFlown(long key) { flown.add(key); }
    public Optional<HunterGridBits> bits() {
        if (!restored || !received.changed() && !flown.changed() && !zonesChanged) return Optional.empty();
        zonesChanged = false;
        return Optional.of(HunterGridBits.of(received.snapshot(), flown.snapshot(), List.of(zones)));
    }
    public void restoreBits(HunterGridBits bits) {
        bits.regions().forEach(entry -> {
            changedRegions.add(entry.key());
            received.merge(entry.key(), entry.received());
            flown.merge(entry.key(), entry.flown());
        });
        zones = bits.forgotten().stream().filter(zone -> !received(zone)).toArray(HunterGridBits.Rect[]::new);
        zonesChanged = zones.length != bits.forgotten().size();
        restored = true;
    }

    public boolean forgotten(int x, int z) {
        for (HunterGridBits.Rect zone : zones) if (zone.contains(x, z)) return true;
        return false;
    }

    private boolean received(HunterGridBits.Rect zone) {
        for (int x = zone.minX(); x <= zone.maxX(); x++) for (int z = zone.minZ(); z <= zone.maxZ(); z++) if (!wasReceived(HunterCell.key(x, z))) return false;
        return true;
    }
    public long perceptionRevision() { return perceptionRevision; }
    public long portalEpoch() { return portalEpoch; }
    public Set<Long> drainChangedRegions() {
        Set<Long> drained = Set.copyOf(changedRegions);
        changedRegions.clear();
        return drained;
    }
    public void publishLoaded(Set<Long> keys) {
        if (loadedChunks.equals(keys)) return;
        for (long key : loadedChunks) if (!keys.contains(key)) changedRegions.add(HunterRegion.key(HunterCell.x(key), HunterCell.z(key)));
        for (long key : keys) if (!loadedChunks.contains(key)) changedRegions.add(HunterRegion.key(HunterCell.x(key), HunterCell.z(key)));
        loadedChunks.clear();
        loadedChunks.addAll(keys);
        keys.forEach(received::add);
        perceptionRevision++;
    }
    private final Map<Long, HunterRegion> regions = new LinkedHashMap<>();
    private final Map<String, HunterNode> nodes = new HashMap<>();
    private final Map<String, HunterSegment> segments = new HashMap<>();
    private final Set<String> traversed = new HashSet<>();
    private final Map<String, HunterFrontier> frontier = new LinkedHashMap<>();
    private final Map<String, HunterPortal> portals = new HashMap<>();
    private final HunterPortalReadings portalReadings = new HunterPortalReadings();
    private final Map<String, HunterCheckRecord> checks = new HashMap<>();
    private final HunterSpatialIndex<HunterNode> nodeIndex = new HunterSpatialIndex<>();
    private final HunterSpatialIndex<HunterSegment> segmentIndex = new HunterSpatialIndex<>();
    private final HunterSpatialIndex<HunterPortal> portalIndex = new HunterSpatialIndex<>();
    private final Set<String> changedNodes = new HashSet<>();
    private final Set<String> waypointChanges = new HashSet<>();
    private final Set<String> waypointRemoved = new HashSet<>();
    private final Map<Integer, Long> squareCounts = new HashMap<>();
    private final HunterMeasurements measurements = new HunterMeasurements();
    private final HunterSignalCounts signalCounts = new HunterSignalCounts();
    private final HunterTrailCensus census = new HunterTrailCensus();
    private final Map<EntityKind, HunterSignal.Key> entitySignals = new HashMap<>();
    private volatile List<HunterPassageZone> passageZones = List.of();
    private int measuredVd;
    private int measuredWidthSamples;

    public HunterCell cell(int x, int z) {
        HunterRegion region = regions.get(HunterRegion.key(x, z));
        return region == null ? null : region.cell(x, z);
    }

    public HunterRegion region(int x, int z) {
        return regions.computeIfAbsent(HunterRegion.key(x, z), key -> new HunterRegion(Math.floorDiv(x, 32), Math.floorDiv(z, 32)));
    }

    public void put(HunterCell cell) {
        HunterRegion region = region(cell.x(), cell.z());
        HunterCell previous = region.cell(cell.x(), cell.z());
        if (previous == null || previous.era() != cell.era()) {
            perceptionRevision++;
            changedRegions.add(HunterRegion.key(cell.x(), cell.z()));
        }
        region.put(cell);
        for (HunterSignal signal : List.copyOf(region.signals().values())) {
            if (signal.chunkX() != cell.x() || signal.chunkZ() != cell.z() || signal.era() != ChunkEra.UNSEEN) continue;
            HunterSignal current = signal.withEra(cell.era());
            region.noteSignal(current.key(), current);
            signalCounts.reclassify(signal, current);
            census.noteSignal(current.kind(), current.era(), 0, current.count());
        }
    }

    public boolean putSignal(HunterSignal signal, int limit) {
        HunterRegion region = regions.get(HunterRegion.key(signal.chunkX(), signal.chunkZ()));
        if (region == null) throw new IllegalStateException("Signal region is not loaded");
        if (!signal.entities().isEmpty()) {
            Set<UUID> fresh = unseenEntities(signal);
            if (fresh.isEmpty()) return false;
            signal = new HunterSignal(signal.kind(), signal.x(), signal.y(), signal.z(), signal.seenAt(), signal.era(), fresh.size(), fresh, signal.note());
        }
        HunterSignal old = region.signals().get(signal.key());
        if (old != null) signal = old.merge(signal);
        if (old == null) {
            if (region.signals().size() >= limit) {
                region.signals().values().stream().filter(kept -> !kept.kind().lasting()).sorted(java.util.Comparator.comparingLong(HunterSignal::seenAt))
                    .limit(region.signals().size() - limit + 1).toList().forEach(oldest -> {
                        region.forgetSignal(oldest.key());
                        oldest.entities().forEach(id -> entitySignals.remove(new EntityKind(id, oldest.kind())));
                    });
            }
            signalCounts.add(signal);
        } else if (old.count() != signal.count() || old.era() != signal.era()) signalCounts.reclassify(old, signal);
        census.noteSignal(signal.kind(), signal.era(), old == null ? 0 : old.count(), signal.count());
        region.noteSignal(signal.key(), signal);
        HunterSignal.Key key = signal.key();
        HunterSignal.Kind kind = signal.kind();
        signal.entities().forEach(id -> entitySignals.put(new EntityKind(id, kind), key));
        region.changes().noteChanged();
        for (HunterNode node : nodeIndex.query(signal.chunkX() - 8, signal.chunkZ() - 8, signal.chunkX() + 8, signal.chunkZ() + 8)) changedNodes.add(node.id());
        return region.firstSignal(signal);
    }

    private Set<UUID> unseenEntities(HunterSignal signal) {
        Set<UUID> fresh = new HashSet<>(signal.entities());
        fresh.removeIf(id -> entitySignals.containsKey(new EntityKind(id, signal.kind())));
        return fresh;
    }

    public List<HunterSignal> signals(double x, double z, int radius, long now, HunterSignalPolicy policy) {
        List<HunterSignal> found = new ArrayList<>();
        int minX = Math.floorDiv((int) Math.floor(x - radius), 512);
        int maxX = Math.floorDiv((int) Math.floor(x + radius), 512);
        int minZ = Math.floorDiv((int) Math.floor(z - radius), 512);
        int maxZ = Math.floorDiv((int) Math.floor(z + radius), 512);
        for (int rx = minX; rx <= maxX; rx++) for (int rz = minZ; rz <= maxZ; rz++) {
            HunterRegion region = regions.get(HunterCell.key(rx, rz));
            if (region == null) continue;
            for (HunterSignal signal : region.signals().values()) {
                if (signal.active(now, policy) && Math.hypot(signal.x() + .5 - x, signal.z() + .5 - z) <= radius) found.add(signal);
            }
        }
        return found;
    }

    public boolean visited(long key) {
        HunterRegion region = regions.get(HunterRegion.key(HunterCell.x(key), HunterCell.z(key)));
        if (region == null) return false;
        int index = Math.floorMod(HunterCell.z(key), 32) * 32 + Math.floorMod(HunterCell.x(key), 32);
        return ((region.stateAt(index) & 0xffff) >> 8 & HunterCell.VISITED) != 0;
    }

    public void visit(long key) {
        region(HunterCell.x(key), HunterCell.z(key)).visit(HunterCell.x(key), HunterCell.z(key));
    }

    public void putNode(HunterNode node) {
        HunterNode previous = nodes.get(node.id());
        node.retainPersistentStatus(previous);
        nodes.put(node.id(), node);
        region(node.chunkX(), node.chunkZ()).retainNode(node.id());
        nodeIndex.put(node.id(), node.chunkX(), node.chunkZ(), node.chunkX(), node.chunkZ(), node);
        changedNodes.add(node.id());
        if (node.kind() == HunterNode.Kind.SQUARE || node.kind() == HunterNode.Kind.END || node.kind() == HunterNode.Kind.STOP) waypointChanges.add(node.id());
        touch(node.chunkX(), node.chunkZ());
    }

    public void removeNode(String id, boolean invalid) {
        HunterNode node = nodes.remove(id);
        if (node == null) return;
        nodeIndex.remove(id);
        HunterRegion region = regions.get(HunterRegion.key(node.chunkX(), node.chunkZ()));
        if (region != null) region.forgetNode(id);
        changedNodes.remove(id);
        waypointChanges.remove(id);
        if (invalid && (node.kind() == HunterNode.Kind.SQUARE || node.kind() == HunterNode.Kind.END || node.kind() == HunterNode.Kind.STOP)) waypointRemoved.add(id);
        if (invalid) touch(node.chunkX(), node.chunkZ());
    }

    public void putSegment(HunterSegment segment) {
        HunterSegment previous = segments.put(segment.id(), segment);
        if (previous != null) {
            long previousAnchor = previous.centerline().get(previous.centerline().size() / 2);
            HunterRegion previousRegion = regions.get(HunterRegion.key(HunterCell.x(previousAnchor), HunterCell.z(previousAnchor)));
            if (previousRegion != null) { previousRegion.removeSegment(segment.id()); }
        }
        long anchor = segment.centerline().get(segment.centerline().size() / 2);
        region(HunterCell.x(anchor), HunterCell.z(anchor)).retainSegment(segment.id());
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
        if (region != null) { region.removeSegment(id); }
        traversed.remove(id);
        removeFrontier(id + ":A");
        removeFrontier(id + ":B");
    }

    public void putFrontier(HunterFrontier branch) {
        removeFrontier(branch.id());
        frontier.put(branch.id(), branch);
        trailMap.enqueue(branch);
        region(HunterCell.x(branch.target()), HunterCell.z(branch.target())).retainFrontier(branch.id());
        touch(HunterCell.x(branch.target()), HunterCell.z(branch.target()));
    }

    public void removeFrontier(String id) {
        HunterFrontier branch = frontier.remove(id);
        if (branch == null) return;
        HunterRegion region = regions.get(HunterRegion.key(HunterCell.x(branch.target()), HunterCell.z(branch.target())));
        if (region != null) {
            region.removeFrontier(id);
        }
    }

    public void putPortal(HunterPortal portal) {
        HunterPortal previous = portals.get(portal.id());
        if (previous == null || !sameExclusionFields(previous, portal)) portalEpoch++;
        dropPortal(portal.id());
        portals.put(portal.id(), portal);
        int x = (int) Math.floor(portal.x() / 16);
        int z = (int) Math.floor(portal.z() / 16);
        region(x, z).retainPortal(portal.id());
        portalIndex.put(portal.id(), x, z, x, z, portal);
        touch(x, z);
    }

    public void removePortal(String id) {
        if (portals.containsKey(id)) portalEpoch++;
        dropPortal(id);
    }

    private static boolean sameExclusionFields(HunterPortal first, HunterPortal second) {
        return first.x() == second.x() && first.z() == second.z() && first.source() == second.source();
    }

    private void dropPortal(String id) {
        HunterPortal portal = portals.remove(id);
        if (portal == null) return;
        portalIndex.remove(id);
        int x = (int) Math.floor(portal.x() / 16);
        int z = (int) Math.floor(portal.z() / 16);
        HunterRegion region = regions.get(HunterRegion.key(x, z));
        if (region != null) region.forgetPortal(id);
        touch(x, z);
    }

    public void putCheck(HunterCheckRecord check) {
        int x = (int) Math.floor(check.nether().x() / 16);
        int z = (int) Math.floor(check.nether().z() / 16);
        HunterRegion region = regions.get(HunterRegion.key(x, z));
        if (region == null) throw new IllegalStateException("Check region is not loaded");
        checks.put(check.id(), check);
        region.retainCheck(check.id());
        touch(x, z);
    }

    public void touch(int x, int z) {
        HunterRegion region = regions.get(HunterRegion.key(x, z));
        if (region != null) region.changes().noteChanged();
    }

    public void saveMapChanges() {
        for (long key : trailMap.dirtyRegions()) {
            HunterRegion changed = regions.get(key);
            if (changed != null) changed.changes().noteChanged();
        }
    }

    public List<HunterFrontier> frontiersAround(int x, int z, int radius) {
        List<HunterFrontier> found = new ArrayList<>();
        for (int rx = Math.floorDiv(x - radius, 32); rx <= Math.floorDiv(x + radius, 32); rx++) {
            for (int rz = Math.floorDiv(z - radius, 32); rz <= Math.floorDiv(z + radius, 32); rz++) {
                HunterRegion region = regions.get(HunterCell.key(rx, rz));
                if (region != null) region.frontier().stream().map(frontier::get).filter(Objects::nonNull).forEach(found::add);
            }
        }
        return found;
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
        List<HunterSegment> localSegments = region.segments().stream().map(segments::get).filter(value -> value != null).toList();
        Set<String> localTraversed = new HashSet<>(region.segments());
        localTraversed.retainAll(traversed);
        return new HunterRegionSnapshot(region.x(), region.z(),
            region.frontier().stream().map(frontier::get).filter(value -> value != null).toList(),
            region.nodes().stream().map(nodes::get).filter(value -> value != null).map(HunterNode::snapshot).toList(),
            localSegments, Set.copyOf(localTraversed), region.portals().stream().map(portals::get).filter(value -> value != null).toList(),
            region.statesSnapshot(), region.firstSeenSnapshot(), region.lastSeenSnapshot(), region.arrivalMsSnapshot(), region.widthsSnapshot(),
            List.copyOf(region.signals().values()), region.signalKindsSnapshot(), region.checks().stream().map(checks::get).filter(value -> value != null).toList(), trailMap.snapshot(key));
    }

    public void install(HunterRegionSnapshot snapshot) {
        long key = HunterCell.key(snapshot.x(), snapshot.z());
        if (regions.containsKey(key)) return;
        HunterRegion region = snapshot.region();
        regions.put(key, region);
        changedRegions.add(key);
        trailMap.install(snapshot.trailMap(), key);
        snapshot.nodes().forEach(this::putNode);
        snapshot.segments().forEach(this::putSegment);
        snapshot.frontier().forEach(this::putFrontier);
        snapshot.portals().forEach(this::putPortal);
        snapshot.checks().forEach(this::putCheck);
        traversed.addAll(snapshot.traversed());
        for (HunterSignal signal : snapshot.signals()) {
            region.noteSignal(signal.key(), signal);
            region.firstSignal(signal);
            signal.entities().forEach(id -> entitySignals.putIfAbsent(new EntityKind(id, signal.kind()), signal.key()));
        }
        region.changes().noteSavedRevision(region.changes().revision());
    }

    public void evict(long key) {
        HunterRegion region = regions.get(key);
        if (region == null) return;
        changedRegions.add(key);
        trailMap.evict(key);
        for (String id : new ArrayList<>(region.nodes())) removeNode(id, false);
        for (String id : new ArrayList<>(region.segments())) {
            segments.remove(id);
            segmentIndex.remove(id);
            traversed.remove(id);
        }
        for (String id : region.frontier()) frontier.remove(id);
        for (String id : region.checks()) checks.remove(id);
        for (String id : new ArrayList<>(region.portals())) {
            portals.remove(id);
            portalIndex.remove(id);
        }
        region.signals().values().forEach(signal -> signal.entities().forEach(id -> entitySignals.remove(new EntityKind(id, signal.kind()), signal.key())));
        regions.remove(key);
    }

    private record EntityKind(UUID id, HunterSignal.Kind kind) {}

    public HunterPortalReadings portalReadings() { return portalReadings; }

    public HunterTrailMap trailMap() {
        return trailMap;
    }

    public HunterSpatialIndex<HunterNode> nodeIndex() {
        return nodeIndex;
    }

    public HunterSpatialIndex<HunterSegment> segmentIndex() {
        return segmentIndex;
    }

    public HunterSpatialIndex<HunterPortal> portalIndex() {
        return portalIndex;
    }

    public Map<Long, HunterRegion> regions() {
        return Collections.unmodifiableMap(regions);
    }

    public Map<String, HunterNode> nodes() {
        return Collections.unmodifiableMap(nodes);
    }

    public Map<String, HunterSegment> segments() {
        return Collections.unmodifiableMap(segments);
    }

    public Set<String> traversed() {
        return Collections.unmodifiableSet(traversed);
    }

    public Map<String, HunterFrontier> frontier() {
        return Collections.unmodifiableMap(frontier);
    }

    public Map<String, HunterPortal> portals() {
        return Collections.unmodifiableMap(portals);
    }

    public Map<String, HunterCheckRecord> checks() {
        return Collections.unmodifiableMap(checks);
    }

    public Set<String> changedNodes() {
        return Collections.unmodifiableSet(changedNodes);
    }

    public Set<String> waypointChanges() {
        return Collections.unmodifiableSet(waypointChanges);
    }

    public Set<String> waypointRemoved() {
        return Collections.unmodifiableSet(waypointRemoved);
    }

    public Map<Integer, Long> squareCounts() {
        return Collections.unmodifiableMap(squareCounts);
    }

    public HunterMeasurements measurements() {
        return measurements;
    }

    public HunterSignalCounts signalCounts() {
        return signalCounts;
    }

    public HunterTrailCensus census() {
        return census;
    }

    public List<HunterPassageZone> passageZones() {
        return Collections.unmodifiableList(passageZones);
    }

    public int measuredVd() {
        return measuredVd;
    }

    public int measuredWidthSamples() {
        return measuredWidthSamples;
    }

    public void publishPassageZones(List<HunterPassageZone> zones) {
        passageZones = zones;
    }

    public void recordViewMeasurement(Map.Entry<Integer, Integer> mode) {
        measuredVd = (mode.getKey() - 1) / 2;
        measuredWidthSamples = mode.getValue();
    }

    public void restoreSummary(HunterMemory.Summary summary) {
        measuredVd = summary.measuredVd();
        squareCounts.putAll(summary.squareCounts());
        measurements.restore(summary.measurements());
        signalCounts.restore(summary.signals());
        census.restore(summary.census());
    }

    public void keepUnplacedWaypoints(Set<String> unplaced) {
        waypointChanges.clear();
        waypointChanges.addAll(unplaced);
        waypointRemoved.clear();
    }

    public void clearWaypointUpdates() {
        waypointChanges.clear();
        waypointRemoved.clear();
    }

    public boolean requestWaypointUpdate(String id) {
        return waypointChanges.add(id);
    }

    public boolean noteNodeChanged(String id) {
        return changedNodes.add(id);
    }

    public boolean noteNodesChanged(Collection<? extends String> ids) {
        return changedNodes.addAll(ids);
    }

    public boolean acknowledgeNodeChange(Object id) {
        return changedNodes.remove(id);
    }

    public boolean noteSegmentTraversed(String id) {
        return traversed.add(id);
    }

    public Long forgetSquareMeasurement(Integer side) {
        return squareCounts.computeIfPresent(side, (key, count) -> Math.max(0, count - 1));
    }

    public Long noteSquareMeasurement(Integer side) {
        return squareCounts.merge(side, 1L, Long::sum);
    }
}
