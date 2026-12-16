package com.hunterbuddy.behavior.hunter.memory.regions;

import java.util.function.LongPredicate;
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
    private final HunterChunkCoverage coverage = new HunterChunkCoverage();
    private long portalEpoch;

    public void loaded(long key) { coverage.loaded(key); }
    public boolean isLoaded(long key) { return coverage.isLoaded(key); }
    public boolean wasReceived(long key) { return coverage.wasReceived(key); }
    public boolean touchesUnreceived(long cell, LongPredicate counted) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            long neighbour = HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz);
            if (counted.test(neighbour) && !wasReceived(neighbour)) return true;
        }
        return false;
    }
    public boolean wasFlown(long key) { return coverage.wasFlown(key); }
    public int flownCount(Collection<Long> cells) { return (int) cells.stream().filter(coverage::wasFlown).count(); }
    public void noteFlown(long key) { coverage.noteFlown(key); }
    public long flownRevision() { return coverage.flownRevision(); }
    public Map<Long, long[]> flownBits() { return coverage.flownBits(); }
    public Optional<HunterGridBits> bits() { return coverage.bits(); }
    public void restoreBits(HunterGridBits bits) { coverage.restoreBits(bits); }
    public boolean forgotten(int x, int z) { return coverage.forgotten(x, z); }
    public long perceptionRevision() { return coverage.perceptionRevision(); }
    public long portalEpoch() { return portalEpoch; }
    public Set<Long> drainChangedRegions() { return coverage.drainChangedRegions(); }
    public void publishLoaded(Set<Long> keys) { coverage.publishLoaded(keys); }

    private final Map<Long, HunterRegion> regions = new LinkedHashMap<>();
    private final Map<String, HunterNode> nodes = new HashMap<>();
    private final Map<String, HunterSegment> segments = new HashMap<>();
    private final Set<String> traversed = new HashSet<>();
    private final Map<String, HunterFrontier> frontier = new LinkedHashMap<>();
    private final Map<String, HunterPortal> portals = new HashMap<>();
    private final Set<String> replacedPortals = new HashSet<>();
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
    private final HunterGridSignals signals = new HunterGridSignals(regions, signalCounts, census, this::noteNodesNear);
    private volatile List<HunterPassageZone> passageZones = List.of();
    private int measuredVd;
    private int measuredWidthSamples;

    public HunterCell cell(int x, int z) {
        HunterRegion region = regions.get(HunterRegion.key(x, z));
        return region == null ? null : region.cell(x, z);
    }

    public LongPredicate trailSnapshot(Collection<Long> regionKeys) {
        Map<Long, boolean[]> masks = new HashMap<>();
        for (long key : regionKeys) {
            HunterRegion region = regions.get(key);
            if (region != null) masks.put(key, region.trailMask());
        }
        return cell -> {
            boolean[] mask = masks.get(HunterRegion.key(HunterCell.x(cell), HunterCell.z(cell)));
            return mask != null && mask[HunterRegion.indexOf(HunterCell.x(cell), HunterCell.z(cell))];
        };
    }

    public boolean resident(int x, int z) { return regions.containsKey(HunterRegion.key(x, z)); }

    public HunterRegion region(int x, int z) {
        return regions.computeIfAbsent(HunterRegion.key(x, z), key -> new HunterRegion(Math.floorDiv(x, 32), Math.floorDiv(z, 32)));
    }

    public void put(HunterCell cell) {
        HunterRegion region = region(cell.x(), cell.z());
        HunterCell previous = region.cell(cell.x(), cell.z());
        if (previous == null || previous.era() != cell.era()) {
            coverage.noteCellChanged(cell);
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

    public boolean putSignal(HunterSignal signal, int limit) { return signals.put(signal, limit); }

    public List<HunterSignal> signals(double x, double z, int radius, long now, HunterSignalPolicy policy) { return signals.near(x, z, radius, now, policy); }

    private void noteNodesNear(int chunkX, int chunkZ) {
        for (HunterNode node : nodeIndex.query(chunkX - 8, chunkZ - 8, chunkX + 8, chunkZ + 8)) changedNodes.add(node.id());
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
        if (previous != null && previous.treatedAsOwn() && portal.source() == HunterPortal.Source.OBSERVED) portal = portal.withProvenance(previous.source(), previous.pair());
        else if (previous != null && portal.pair() == null && previous.pair() != null) portal = portal.withProvenance(portal.source(), previous.pair());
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

    public void replacePortal(String oldId, String newId) {
        removePortal(oldId);
        if (!oldId.equals(newId)) replacedPortals.add(oldId);
    }

    public List<String> takeReplacedPortals() {
        List<String> taken = List.copyOf(replacedPortals);
        replacedPortals.clear();
        return taken;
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
            List.copyOf(region.signals().values()), region.signalKindsSnapshot(),
                region.checks().stream().map(checks::get).filter(value -> value != null).toList(), trailMap.snapshot(key));
    }

    public void install(HunterRegionSnapshot snapshot) {
        long key = HunterCell.key(snapshot.x(), snapshot.z());
        if (regions.containsKey(key)) return;
        HunterRegion region = snapshot.region();
        regions.put(key, region);
        coverage.noteRegionChanged(key);
        trailMap.install(snapshot.trailMap(), key);
        snapshot.nodes().forEach(this::putNode);
        snapshot.segments().forEach(this::putSegment);
        snapshot.frontier().forEach(this::putFrontier);
        snapshot.portals().forEach(this::putPortal);
        snapshot.checks().forEach(this::putCheck);
        traversed.addAll(snapshot.traversed());
        signals.install(region, snapshot.signals());
        region.changes().noteSavedRevision(region.changes().revision());
    }

    public void evict(long key) {
        HunterRegion region = regions.get(key);
        if (region == null) return;
        coverage.noteRegionChanged(key);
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
        signals.evict(region);
        regions.remove(key);
    }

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
