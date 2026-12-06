package com.hunterbuddy.behavior.hunter.trail.map;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterDiagnostics;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterAssignment;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.following.HunterRouteTrace;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap.Branch;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap.Junction;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap.Port;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTopologyLink;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTopologyResult;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongPredicate;

final class HunterTrailGraph {
    private static final int SMALL_ASSIGNMENT = 32;

    private static final double CURSOR_ASSIGNMENT_WEIGHT = 1000000;

    private static final int MATCH_CHUNKS = 1;

    private final Map<String, Branch> branches = new LinkedHashMap<>();

    private final HunterTrailBits bits = new HunterTrailBits();

    private final Map<String, Junction> junctions = new LinkedHashMap<>();

    private long revision;

    private final Set<Long> residentRegions = new HashSet<>();

    private final HunterMapIndex index = new HunterMapIndex();

    private final HunterMapGraph graph = new HunterMapGraph();

    private final Map<Long, Set<String>> junctionRegions = new HashMap<>();

    private final Map<String, Set<String>> branchJunctions = new HashMap<>();

    private final Set<Long> dirtyRegions = new HashSet<>();

    private final HunterRouteTrace trace = new HunterRouteTrace(residentRegions::contains, dirtyRegions::add);

    private Consumer<String> log = line -> {};

    private long logTick;

    private long keepBitsNanos;

    void residentRegions(Set<Long> regions) { residentRegions.clear(); residentRegions.addAll(regions); }

    long revision() { return revision; }

    Branch branch(String id) { return id == null ? null : branches.get(id); }

    void logger(Consumer<String> sink, long tick) { log = sink; logTick = tick; }

    Set<Long> dirtyRegions() { Set<Long> result = Set.copyOf(dirtyRegions); dirtyRegions.clear(); return result; }

    Map<String, String> consolidate(HunterTopologyResult result, Consumer<String> sink) {
        log = sink;
        List<HunterSegment> incoming = result.segments().stream().filter(segment -> segment.centerline().size() >= 2)
            .filter(segment -> {
                long anchor = segment.centerline().get(segment.centerline().size() / 2);
                return residentRegions.contains(HunterRegion.key(HunterCell.x(anchor), HunterCell.z(anchor)));
            }).toList();
        List<Branch> old = index.window(result.centerX(), result.centerZ(), result.radius()).stream()
            .map(branches::get).filter(java.util.Objects::nonNull).sorted(Comparator.comparing(Branch::id)).toList();
        double[][] weights = weights(incoming, old);
        int[] assignment = incoming.size() <= SMALL_ASSIGNMENT && old.size() <= SMALL_ASSIGNMENT
            ? HunterAssignment.maximum(weights) : greedy(weights);
        List<Integer> order = java.util.stream.IntStream.range(0, incoming.size()).boxed().sorted(Comparator
            .comparingDouble((Integer i) -> assignment[i] < 0 ? 0 : weights[i][assignment[i]]).reversed()).toList();
        Map<Long, Integer> reserved = new HashMap<>();
        for (int i : order) for (long cell : incoming.get(i).centerline()) reserved.putIfAbsent(cell, i);
        Set<String> affected = new HashSet<>();
        for (Branch branch : old) if (incoming.stream().anyMatch(segment -> overlap(segment.centerline(), branch.line()) > 0)) affected.add(branch.id());
        Set<String> changedJunctions = new HashSet<>();
        for (String id : affected) changedJunctions.addAll(branchJunctions.getOrDefault(id, Set.of()));
        for (String id : changedJunctions) {
            Junction junction = junctions.get(id);
            if (junction != null && Math.abs(HunterCell.x(junction.cell()) - result.centerX()) <= result.radius()
                && Math.abs(HunterCell.z(junction.cell()) - result.centerZ()) <= result.radius()) removeJunction(id);
        }
        for (String id : affected) removeGeometry(id);
        Map<String, String> aliases = new HashMap<>();
        for (int i : order) {
            HunterSegment segment = incoming.get(i);
            Branch previous = assignment[i] < 0 ? null : old.get(assignment[i]);
            Branch parent = previous != null ? previous : old.stream().filter(branch -> overlap(segment.centerline(), branch.line()) > 0)
                .max(Comparator.comparingDouble(branch -> overlap(segment.centerline(), branch.line()))).orElse(null);
            String id = previous == null ? UUID.randomUUID().toString() : previous.id();
            List<Long> proposed = previous == null ? segment.centerline() : extend(previous.line(), segment.centerline());
            long preferred = previous != null && context.hasCursor(id) ? context.cursorCell(previous) : segment.centerline().get(segment.centerline().size() / 2);
            if (id.equals(context.engaged())) for (long cell : proposed) reserved.put(cell, i);
            List<Long> line = availableRun(proposed, cell -> !reserved.containsKey(cell) || reserved.get(cell) == i, preferred);
            if (line.size() < 2) {
                String owner = segment.centerline().stream().map(index::owner).filter(java.util.Objects::nonNull).findFirst().orElse(null);
                if (owner != null) aliases.put(segment.id(), owner);
                continue;
            }
            Branch branch = new Branch(id, previous == null ? parent == null ? null : parent.id() : previous.parent(), line, segment.width());
            context.remapCursor(previous, branch);
            if (parent != null && previous == null) context.inheritCoverage(id, parent.id());
            putBranch(branch);
            aliases.put(segment.id(), id);
            if (previous == null || !previous.line().equals(line)) log.accept("MAP_BRANCH id=" + id + " parent=" + branch.parent()
                + " cells=" + line.size() + " length=" + HunterPolyline.length(line) + " width=" + branch.width());
        }
        for (String id : affected) if (!branches.containsKey(id)) forgetBranch(id);
        keepBits(result);
        consolidateJunctions(result, aliases);
        reconnect(result);
        return aliases;
    }

    private double[][] weights(List<HunterSegment> incoming, List<Branch> old) {
        double[][] weights = new double[incoming.size()][old.size()];
        for (int j = 0; j < old.size(); j++) {
            Branch previous = old.get(j);
            long cursor = context.cursorCell(previous);
            int keeper = -1;
            if (context.hasCursor(previous.id())) for (int i = 0; i < incoming.size(); i++) {
                if (incoming.get(i).centerline().stream().anyMatch(cell -> HunterPolyline.distance(cell, cursor) <= MATCH_CHUNKS)) { keeper = i; break; }
            }
            for (int i = 0; i < incoming.size(); i++) {
                double shared = overlap(incoming.get(i).centerline(), previous.line());
                weights[i][j] = keeper >= 0 ? keeper == i ? CURSOR_ASSIGNMENT_WEIGHT + shared : 0 : shared;
            }
        }
        return weights;
    }

    List<Long> availableRun(List<Long> line, LongPredicate allowed, long preferred) {
        List<Long> best = List.of();
        List<Long> run = new ArrayList<>();
        double bestDistance = Double.POSITIVE_INFINITY;
        for (int i = 0; i <= line.size(); i++) {
            if (i < line.size() && index.owner(line.get(i)) == null && allowed.test(line.get(i))) {
                run.add(line.get(i));
                continue;
            }
            if (!run.isEmpty()) {
                double distance = run.stream().mapToDouble(cell -> HunterPolyline.distance(cell, preferred)).min().orElseThrow();
                if (distance < bestDistance || distance == bestDistance && run.size() > best.size()) { best = List.copyOf(run); bestDistance = distance; }
                run.clear();
            }
        }
        return best;
    }

    private void keepBits(HunterTopologyResult result) {
        long started = System.nanoTime();
        List<List<Long>> refused = result.refused() == null ? List.of() : result.refused();
        for (HunterLineBit bit : HunterBitAttach.of(refused, branches, index, MATCH_CHUNKS, result.centerX(), result.centerZ(), result.radius())) {
            if (!bits.put(bit)) continue;
            dirtyRegions.add(branches.get(bit.branch()).owner());
            if (HunterDiagnostics.on()) log.accept("MAP_BIT branch=" + bit.branch() + " cells=" + bit.path().size() + " blocks=" + Math.round(bit.blocks()) + " outside=" + bit.outside());
        }
        int widest = 1;
        Set<String> local = index.window(result.centerX(), result.centerZ(), result.radius());
        for (String id : local) { Branch branch = branches.get(id); if (branch != null) widest = Math.max(widest, (int) Math.ceil(branch.width() / 2 + 1)); }
        int reach = widest;
        for (HunterLineBit gone : bits.purge(local, bit -> HunterBitAttach.covered(bit.path().getLast(), branches, index, reach))) {
            Branch owner = branches.get(gone.branch());
            if (owner != null) dirtyRegions.add(owner.owner());
            log.accept("MAP_BIT_DROPPED branch=" + gone.branch() + " cells=" + gone.path().size());
        }
        keepBitsNanos = System.nanoTime() - started;
    }

    long keepBitsNanos() { return keepBitsNanos; }

    void putBranch(Branch branch) {
        Branch previous = branches.put(branch.id(), branch);
        if (previous != null) { index.remove(previous); dirtyRegions.add(previous.owner()); }
        index.put(branch);
        dirtyRegions.add(branch.owner());
        context.invalidatePrediction(branch.id());
        revision++;
    }

    void removeGeometry(String id) {
        Branch branch = branches.remove(id);
        if (branch == null) return;
        index.remove(branch);
        dirtyRegions.add(branch.owner());
        context.clearTipObservation(id);
        revision++;
    }

    List<String> outsideResidentRegions() {
        return branches.values().stream().filter(branch -> !residentRegions.contains(branch.owner()) && !branch.id().equals(context.engaged()))
            .map(Branch::id).toList();
    }

    void forgetBranch(String id) {
        context.forgetCoverage(id);
        bits.forget(id);
        context.forgetExtended(id);
        context.forgetCursor(id);
        context.clearTipObservation(id);
        context.forgetFrontier(id);
        for (String junction : Set.copyOf(branchJunctions.getOrDefault(id, Set.of()))) removeJunction(junction);
        context.forgetEngagement(id);
    }

    void putJunction(Junction junction) {
        if (!residentRegions.contains(HunterRegion.key(HunterCell.x(junction.cell()), HunterCell.z(junction.cell())))) return;
        Junction previous = junctions.get(junction.id());
        if (junction.equals(previous)) return;
        if (previous != null) removeJunction(previous.id());
        junctions.put(junction.id(), junction);
        long region = HunterRegion.key(HunterCell.x(junction.cell()), HunterCell.z(junction.cell()));
        junctionRegions.computeIfAbsent(region, key -> new HashSet<>()).add(junction.id());
        for (Port port : junction.ports()) branchJunctions.computeIfAbsent(port.branch(), key -> new HashSet<>()).add(junction.id());
        dirtyRegions.add(region);
        revision++;
        log.accept("MAP_JUNCTION id=" + junction.id() + " ports=" + junction.ports());
    }

    void removeJunction(String id) {
        Junction junction = junctions.remove(id);
        if (junction == null) return;
        long region = HunterRegion.key(HunterCell.x(junction.cell()), HunterCell.z(junction.cell()));
        Set<String> local = junctionRegions.get(region);
        if (local != null && local.remove(id) && local.isEmpty()) junctionRegions.remove(region);
        for (Port port : junction.ports()) {
            Set<String> connected = branchJunctions.get(port.branch());
            if (connected != null && connected.remove(id) && connected.isEmpty()) branchJunctions.remove(port.branch());
        }
        dirtyRegions.add(region);
        revision++;
    }

    private void consolidateJunctions(HunterTopologyResult result, Map<String, String> aliases) {
        for (HunterNode node : result.nodes()) {
            long center = HunterCell.key(node.chunkX(), node.chunkZ());
            List<Port> ports = node.segments().stream().map(aliases::get).filter(java.util.Objects::nonNull).distinct().map(branches::get)
                .filter(java.util.Objects::nonNull).map(branch -> new Port(branch.id(), context.oriented(branch, center).getFirst())).toList();
            if (ports.size() < 2) continue;
            connect(center, ports);
        }
        for (HunterTopologyLink link : result.links()) {
            String first = aliases.get(link.from());
            String second = aliases.get(link.to());
            if (first == null || second == null || first.equals(second) || branches.get(first) == null || branches.get(second) == null) continue;
            connect(link.cell(), List.of(new Port(first, context.oriented(branches.get(first), link.cell()).getFirst()),
                new Port(second, context.oriented(branches.get(second), link.cell()).getFirst())));
        }
    }

    private void connect(long center, List<Port> ports) {
        Set<String> ids = ports.stream().map(Port::branch).collect(java.util.stream.Collectors.toSet());
        Junction previous = ports.stream().flatMap(port -> branchJunctions.getOrDefault(port.branch(), Set.of()).stream()).distinct()
            .map(junctions::get).filter(junction -> junction.ports().stream().map(Port::branch).filter(ids::contains).count() >= 2).findFirst().orElse(null);
        putJunction(new Junction(previous == null ? UUID.randomUUID().toString() : previous.id(), center, ports));
    }

    private static int[] greedy(double[][] weights) {
        int[] result = new int[weights.length];
        java.util.Arrays.fill(result, -1);
        Set<Integer> used = new HashSet<>();
        for (int i = 0; i < weights.length; i++) {
            double best = 0;
            for (int j = 0; j < weights[i].length; j++) if (!used.contains(j) && weights[i][j] > best) { best = weights[i][j]; result[i] = j; }
            if (result[i] >= 0) used.add(result[i]);
        }
        return result;
    }

    private static double overlap(List<Long> a, List<Long> b) {
        Set<Long> near = new HashSet<>();
        for (long cell : b) for (int dx = -MATCH_CHUNKS; dx <= MATCH_CHUNKS; dx++) for (int dz = -MATCH_CHUNKS; dz <= MATCH_CHUNKS; dz++) {
            near.add(HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz));
        }
        long common = a.stream().filter(near::contains).count();
        return common < 2 ? 0 : 2.0 * common / (a.size() + b.size());
    }

    private static List<Long> extend(List<Long> old, List<Long> incoming) {
        List<Long> line = aligned(old, incoming);
        double first = HunterPolyline.project(old, HunterPolyline.point(line.getFirst())).cursor();
        double last = HunterPolyline.project(old, HunterPolyline.point(line.getLast())).cursor();
        if (first > last) return old;
        List<Long> result = new ArrayList<>();
        if (first > 0) result.addAll(old.subList(0, (int) Math.floor(first) + 1));
        for (long cell : line) if (result.isEmpty() || result.getLast() != cell) result.add(cell);
        if (last < old.size() - 1) for (long cell : old.subList((int) Math.ceil(last), old.size())) {
            if (result.getLast() != cell) result.add(cell);
        }
        return List.copyOf(result);
    }

    private static List<Long> aligned(List<Long> old, List<Long> incoming) {
        double straight = HunterPolyline.distance(old.getFirst(), incoming.getFirst()) + HunterPolyline.distance(old.getLast(), incoming.getLast());
        double crossed = HunterPolyline.distance(old.getFirst(), incoming.getLast()) + HunterPolyline.distance(old.getLast(), incoming.getFirst());
        return straight <= crossed ? incoming : incoming.reversed();
    }

    private void reconnect(HunterTopologyResult result) {
        for (String id : index.window(result.centerX(), result.centerZ(), result.radius())) {
            Branch branch = branches.get(id);
            if (branch == null) continue;
            for (long end : List.of(branch.line().getFirst(), branch.line().getLast())) {
                Map<String, Port> ports = new LinkedHashMap<>();
                ports.put(id, new Port(id, end));
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                    long cell = HunterCell.key(HunterCell.x(end) + dx, HunterCell.z(end) + dz);
                    String neighbor = index.owner(cell);
                    if (neighbor != null && !neighbor.equals(id)) ports.putIfAbsent(neighbor, new Port(neighbor, cell));
                }
                if (ports.size() >= 2) putJunction(new Junction("junction:" + end, end, List.copyOf(ports.values())));
            }
        }
    }

    String owner(long cell) { return index.owner(cell); }

    List<Branch> branches() { return List.copyOf(branches.values()); }

    List<Branch> around(int x, int z, int radius) { return index.window(x, z, radius).stream().map(branches::get).filter(java.util.Objects::nonNull).toList(); }

    List<Junction> junctions() { return List.copyOf(junctions.values()); }

    HunterRouteTrace trace() { return trace; }

    private final HunterTrailMap context;

    HunterTrailGraph(HunterTrailMap context) {
        this.context = context;
    }

    Map<String, Branch> branchTable() { return Collections.unmodifiableMap(branches); }
    Map<String, Junction> junctionTable() { return Collections.unmodifiableMap(junctions); }
    HunterMapIndex index() { return index; }
    HunterTrailBits bits() { return bits; }
    HunterMapGraph pathGraph() { return graph; }
    Consumer<String> log() { return log; }
    long logTick() { return logTick; }
    boolean isResident(long region) { return residentRegions.contains(region); }
    Set<String> junctionsAt(long region) { return Collections.unmodifiableSet(junctionRegions.getOrDefault(region, Set.of())); }
    Set<String> junctionsFor(String branch) { return Collections.unmodifiableSet(branchJunctions.getOrDefault(branch, Set.of())); }
    void installRegion(long region) { residentRegions.add(region); }
    void discardDirtyRegion(long region) { dirtyRegions.remove(region); }
    void finishEviction(long region) {
        trace.evict(region);
        dirtyRegions.remove(region);
        residentRegions.remove(region);
        graph.clear();
    }

}
