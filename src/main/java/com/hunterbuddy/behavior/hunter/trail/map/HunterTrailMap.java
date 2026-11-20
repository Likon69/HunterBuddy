package com.hunterbuddy.behavior.hunter.trail.map;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathResult;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterAssignment;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterCellKnowledge;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.trail.following.HunterBranchProgress;
import com.hunterbuddy.behavior.hunter.trail.following.HunterRouteTrace;
import com.hunterbuddy.behavior.hunter.trail.following.HunterViewEnd;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailExclusions;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTopologyResult;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongPredicate;

public final class HunterTrailMap {
    private static final int LOCAL_WINDOW = 4;
    public static final int REENGAGE_TICKS = 40;
    private static final int SMALL_ASSIGNMENT = 32;
    private static final int LOCAL_TANGENT_CELLS = 5;
    private static final double CURSOR_ASSIGNMENT_WEIGHT = 1000000;
    private static final int REGION_CHUNKS = 32;
    private static final int MATCH_CHUNKS = 1;
    private static final int FRONT_SCAN_CHUNKS = 12;
    private static final int TIP_FRONT_LOG_TICKS = 20;
    private final Map<String, Branch> branches = new LinkedHashMap<>();
    private final HunterTrailBits bits = new HunterTrailBits();
    private final Map<String, Junction> junctions = new LinkedHashMap<>();
    private final Map<String, Set<String>> covered = new HashMap<>();
    private final Map<String, Double> cursors = new HashMap<>();
    private final Map<String, Integer> directions = new HashMap<>();
    private final Map<String, Tip> tips = new HashMap<>();
    private final Map<String, HunterTipSearch.Result> searches = new HashMap<>();
    private HunterGroundPoint player;
    private final Map<String, HunterViewEnd> predictions = new HashMap<>();
    private final Map<String, Long> frontierOrder = new LinkedHashMap<>();
    private long nextFrontier;
    private long revision;
    private final Set<Long> residentRegions = new HashSet<>();
    private final HunterMapIndex index = new HunterMapIndex();
    private final HunterMapGraph graph = new HunterMapGraph();
    private final Map<Long, Set<String>> junctionRegions = new HashMap<>();
    private final Map<String, Set<String>> branchJunctions = new HashMap<>();
    private final Map<String, Long> frontierRegions = new HashMap<>();
    private HunterGroundPoint previousPlayer;
    private double traveledSinceProjection;
    private boolean offBranch;
    private double crossingAngle = Math.PI / 2;
    private String refusedPair = "";
    private final Set<Long> dirtyRegions = new HashSet<>();
    private final HunterRouteTrace trace = new HunterRouteTrace(residentRegions::contains, dirtyRegions::add);
    private Consumer<String> log = line -> {};
    private long logTick;
    private long keepBitsNanos;
    private long tipFrontLoggedAt = -TIP_FRONT_LOG_TICKS;

    public void residentRegions(Set<Long> regions) { residentRegions.clear(); residentRegions.addAll(regions); }
    public long revision() { return revision; }
    public Branch branch(String id) { return id == null ? null : branches.get(id); }
    public void logger(Consumer<String> sink, long tick) { log = sink; logTick = tick; }
    public void crossingAngle(double degrees) { crossingAngle = Math.toRadians(degrees); }
    public Set<Long> dirtyRegions() { Set<Long> result = Set.copyOf(dirtyRegions); dirtyRegions.clear(); return result; }

    public void enqueue(HunterFrontier frontier) {
        String key = frontier.segment().isEmpty() ? frontier.id() : frontier.segment();
        frontierOrder.computeIfAbsent(key, id -> ++nextFrontier);
        Branch branch = branches.get(key);
        frontierRegions.put(key, branch == null ? HunterRegion.key(HunterCell.x(frontier.target()), HunterCell.z(frontier.target())) : branch.owner());
    }

    public long order(String id) { return frontierOrder.getOrDefault(id, Long.MAX_VALUE); }
    private String engaged;

    public record Branch(String id, String parent, List<Long> line, double width) {
        public Branch { line = List.copyOf(line); }
        public long owner() { long cell = line.get(line.size() / 2); return HunterRegion.key(HunterCell.x(cell), HunterCell.z(cell)); }
    }
    public record Port(String branch, long cell) {}
    public record Junction(String id, long cell, List<Port> ports) {
        public Junction { ports = List.copyOf(ports); }
    }
    public record Saved(List<Branch> branches, Map<String, Set<String>> covered, Map<String, Double> cursors,
                        Map<String, Integer> directions, Map<String, Long> frontierOrder, List<Junction> junctions,
                        List<HunterRouteTrace.Piece> traces, List<HunterLineBit> bits) {}
    public record Ray(long last, List<Long> cells, HunterCellKnowledge.State termination, double direction) {
        boolean open() { return termination == HunterCellKnowledge.State.UNKNOWN || termination == HunterCellKnowledge.State.PENDING; }
    }
    public record Tip(long cell, double tangent, List<Ray> rays, boolean closed) {}
    record View(HunterGrid grid, HunterDimension dimension, HunterNavigation navigation, HunterTrailExclusions exclusions) {
        HunterCellKnowledge knowledge(long cell) { return navigation.knowledge(grid, dimension, cell); }
    }

    public Map<String, String> consolidate(HunterTopologyResult result, Consumer<String> sink) {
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
            long preferred = previous != null && cursors.containsKey(id) ? cursorCell(previous) : segment.centerline().get(segment.centerline().size() / 2);
            if (id.equals(engaged)) for (long cell : proposed) reserved.put(cell, i);
            List<Long> line = availableRun(proposed, cell -> !reserved.containsKey(cell) || reserved.get(cell) == i, preferred);
            if (line.size() < 2) {
                String owner = segment.centerline().stream().map(index::owner).filter(java.util.Objects::nonNull).findFirst().orElse(null);
                if (owner != null) aliases.put(segment.id(), owner);
                continue;
            }
            Branch branch = new Branch(id, previous == null ? parent == null ? null : parent.id() : previous.parent(), line, segment.width());
            remapCursor(previous, branch);
            if (parent != null && previous == null) covered.put(id, new HashSet<>(covered.getOrDefault(parent.id(), Set.of())));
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
            long cursor = cursorCell(previous);
            int keeper = -1;
            if (cursors.containsKey(previous.id())) for (int i = 0; i < incoming.size(); i++) {
                if (incoming.get(i).centerline().stream().anyMatch(cell -> HunterPolyline.distance(cell, cursor) <= MATCH_CHUNKS)) { keeper = i; break; }
            }
            for (int i = 0; i < incoming.size(); i++) {
                double shared = overlap(incoming.get(i).centerline(), previous.line());
                weights[i][j] = keeper >= 0 ? keeper == i ? CURSOR_ASSIGNMENT_WEIGHT + shared : 0 : shared;
            }
        }
        return weights;
    }

    private long cursorCell(Branch branch) {
        int index = Math.clamp((int) Math.round(cursors.getOrDefault(branch.id(), 0.0)), 0, branch.line().size() - 1);
        return branch.line().get(index);
    }

    private void remapCursor(Branch previous, Branch branch) {
        if (previous == null || !cursors.containsKey(previous.id())) return;
        double prior = cursors.get(previous.id());
        HunterGroundPoint anchor = HunterPolyline.at(previous.line(), prior);
        double baseline = boundedProjection(branch, anchor, prior, traveledSinceProjection + 2);
        double projected = boundedProjection(branch, branch.id().equals(engaged) && player != null ? player : anchor,
            baseline, traveledSinceProjection + 2);
        int direction = directions.getOrDefault(branch.id(), 1);
        double cursor = direction > 0 ? Math.max(baseline, projected) : Math.min(baseline, projected);
        cursors.put(branch.id(), Math.clamp(cursor, 0, branch.line().size() - 1));
    }

    private double boundedProjection(Branch branch, HunterGroundPoint point, double cursor, double reach) {
        int direction = directions.getOrDefault(branch.id(), 1);
        int low = direction > 0 ? Math.max(0, (int) Math.floor(cursor)) : Math.max(0, (int) Math.floor(cursor - reach));
        int high = direction > 0 ? Math.min(branch.line().size() - 2, (int) Math.ceil(cursor + reach))
            : Math.min(branch.line().size() - 2, (int) Math.ceil(cursor));
        double best = Double.POSITIVE_INFINITY, result = cursor;
        for (int i = low; i <= high; i++) {
            long a = branch.line().get(i), b = branch.line().get(i + 1);
            double dx = HunterCell.x(b) - HunterCell.x(a), dz = HunterCell.z(b) - HunterCell.z(a);
            double square = dx * dx + dz * dz;
            double t = square == 0 ? 0 : Math.clamp(((point.x() - HunterCell.x(a) - .5) * dx
                + (point.z() - HunterCell.z(a) - .5) * dz) / square, 0, 1);
            double distance = Math.hypot(point.x() - HunterCell.x(a) - .5 - t * dx,
                point.z() - HunterCell.z(a) - .5 - t * dz);
            double at = i + t;
            if (direction > 0 && (at < cursor || at > cursor + reach) || direction < 0 && (at > cursor || at < cursor - reach)) continue;
            if (distance < best) { best = distance; result = at; }
        }
        return result;
    }

    private List<Long> availableRun(List<Long> line, LongPredicate allowed, long preferred) {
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
            log.accept("MAP_BIT branch=" + bit.branch() + " cells=" + bit.path().size() + " blocks=" + Math.round(bit.blocks()) + " outside=" + bit.outside());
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

    public long keepBitsNanos() { return keepBitsNanos; }

    public List<HunterLineBit> bits(String id) { return bits.of(id); }

    private void putBranch(Branch branch) {
        Branch previous = branches.put(branch.id(), branch);
        if (previous != null) { index.remove(previous); dirtyRegions.add(previous.owner()); }
        index.put(branch);
        dirtyRegions.add(branch.owner());
        predictions.remove(branch.id());
        revision++;
    }

    private void removeGeometry(String id) {
        Branch branch = branches.remove(id);
        if (branch == null) return;
        index.remove(branch);
        dirtyRegions.add(branch.owner());
        tips.remove(id);
        searches.remove(id);
        predictions.remove(id);
        revision++;
    }

    private void setEngaged(String id) {
        engaged = id;
        refusedPair = "";
        for (String stale : outsideResidentRegions()) {
            long owner = branches.get(stale).owner();
            removeGeometry(stale);
            forgetBranch(stale);
            dirtyRegions.remove(owner);
        }
    }

    private List<String> outsideResidentRegions() {
        return branches.values().stream().filter(branch -> !residentRegions.contains(branch.owner()) && !branch.id().equals(engaged))
            .map(Branch::id).toList();
    }

    private void forgetBranch(String id) {
        covered.remove(id);
        bits.forget(id);
        extended.remove(id);
        cursors.remove(id);
        directions.remove(id);
        tips.remove(id);
        searches.remove(id);
        predictions.remove(id);
        frontierOrder.remove(id);
        frontierRegions.remove(id);
        for (String junction : Set.copyOf(branchJunctions.getOrDefault(id, Set.of()))) removeJunction(junction);
        if (id.equals(engaged)) engaged = null;
    }

    private void putJunction(Junction junction) {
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

    private void removeJunction(String id) {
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
                .filter(java.util.Objects::nonNull).map(branch -> new Port(branch.id(), oriented(branch, center).getFirst())).toList();
            if (ports.size() < 2) continue;
            Set<String> ids = ports.stream().map(Port::branch).collect(java.util.stream.Collectors.toSet());
            Junction previous = ports.stream().flatMap(port -> branchJunctions.getOrDefault(port.branch(), Set.of()).stream()).distinct()
                .map(junctions::get).filter(junction -> junction.ports().stream().map(Port::branch).filter(ids::contains).count() >= 2).findFirst().orElse(null);
            putJunction(new Junction(previous == null ? UUID.randomUUID().toString() : previous.id(), center, ports));
        }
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

    Branch engage(HunterGroundPoint player, double heading) {
        this.player = player;
        if (engaged != null && cursors.containsKey(engaged) && directions.containsKey(engaged)) return branches.get(engaged);
        Branch branch = engaged != null ? branches.get(engaged) : nearest(player);
        if (branch == null) return null;
        setEngaged(branch.id());
        int index = closest(branch.line(), player);
        cursors.putIfAbsent(engaged, (double) index);
        double tangent = localTangent(branch, index);
        if (directions.putIfAbsent(engaged, Math.cos(tangent - heading) >= 0 ? 1 : -1) == null) predictions.remove(engaged);
        return branch;
    }

    public boolean covers(HunterGroundPoint player) { return nearest(player) != null; }

    public boolean under(HunterGroundPoint player) {
        Branch branch = nearest(player);
        return branch != null && HunterPolyline.project(branch.line(), player).distance() <= branch.width() / 2;
    }

    public Long nearestCell(HunterGroundPoint point) {
        Branch branch = nearest(point);
        return branch == null ? null : branch.line().get(closest(branch.line(), point));
    }

    private Branch nearest(HunterGroundPoint player) {
        return index.window((int) player.x(), (int) player.z(), LOCAL_WINDOW).stream()
            .map(branches::get).filter(java.util.Objects::nonNull)
            .filter(candidate -> candidate.line().stream().anyMatch(cell -> distance(player, cell) <= LOCAL_WINDOW))
            .min(Comparator.comparingDouble(candidate -> candidate.line().stream().mapToDouble(cell -> distance(player, cell)).min().orElseThrow())).orElse(null);
    }

    public Branch nearest(HunterGroundPoint point, int radius) {
        return branches.values().stream()
            .filter(candidate -> HunterPolyline.project(candidate.line(), point).distance() <= radius)
            .min(Comparator.comparingDouble((Branch candidate) -> HunterPolyline.project(candidate.line(), point).distance())
                .thenComparing(Branch::id)).orElse(null);
    }

    public Branch seed(List<Long> line, double width, HunterGroundPoint player) {
        List<Long> run = availableRun(line, cell -> true, line.get(closest(line, player)));
        if (run.size() < 2) return null;
        Branch branch = new Branch(UUID.randomUUID().toString(), null, run, width);
        if (!residentRegions.contains(branch.owner())) return null;
        putBranch(branch);
        setEngaged(branch.id());
        cursors.put(engaged, (double) closest(run, player));
        directions.put(engaged, 1);
        return branch;
    }

    private static int closest(List<Long> line, HunterGroundPoint player) {
        int index = 0;
        for (int i = 1; i < line.size(); i++) if (distance(player, line.get(i)) < distance(player, line.get(index))) index = i;
        return index;
    }

    private static double localTangent(Branch branch, int index) {
        int first = Math.max(0, index - LOCAL_WINDOW);
        int last = Math.min(branch.line().size(), index + LOCAL_WINDOW + 1);
        return HunterPolyline.tangent(branch.line().subList(first, last));
    }

    public void select(String id, long entrance, double heading) {
        if (id == null || !branches.containsKey(id)) return;
        enter(branches.get(id), entrance, heading);
    }
    public void release() { setEngaged(null); previousPlayer = null; traveledSinceProjection = 0; offBranch = false; }
    public String engaged() { return engaged; }

    public List<Long> courseLine() {
        Branch branch = branches.get(engaged);
        if (branch == null) return List.of();
        return directions.getOrDefault(engaged, 1) > 0 ? branch.line() : branch.line().reversed();
    }
    public String owner(long cell) { return index.owner(cell); }
    public double travelHeading() { return trace.heading(); }
    public double settledHeading() { return trace.settledHeading(); }
    public List<Branch> branches() { return List.copyOf(branches.values()); }
    public List<Branch> around(int x, int z, int radius) { return index.window(x, z, radius).stream().map(branches::get).filter(java.util.Objects::nonNull).toList(); }
    public List<Junction> junctions() { return List.copyOf(junctions.values()); }
    public Tip tip(String id) { return tips.get(id); }
    HunterViewEnd prediction() {
        Branch branch = branches.get(engaged);
        if (branch == null || !directions.containsKey(engaged)) return null;
        return predictions.computeIfAbsent(engaged, id -> {
            List<Long> line = directions.getOrDefault(id, 1) > 0 ? branch.line() : branch.line().reversed();
            return new HunterViewEnd(line.getLast(), HunterPolyline.tangent(line));
        });
    }

    public double width() { Branch branch = branches.get(engaged); return branch == null ? 1 : branch.width(); }
    public boolean followed(long cell, double width) { return trace.followed(cell, width / 2); }
    public double cursor() { Branch branch = branches.get(engaged); return branch == null ? 0 : abscissa(branch, cursors.getOrDefault(engaged, 0.0)); }
    public double tangent() {
        Branch branch = branches.get(engaged);
        return branch == null ? Double.NaN : localTangent(branch, (int) Math.round(cursors.getOrDefault(engaged, 0.0)))
            + (directions.getOrDefault(engaged, 1) < 0 ? Math.PI : 0);
    }

    public HunterBranchProgress progression() {
        Branch branch = branches.get(engaged);
        if (branch == null || branch.line().size() < 2 || !directions.containsKey(engaged)) return null;
        int sense = directions.get(engaged);
        double cursor = cursors.getOrDefault(engaged, 0.0);
        List<Long> oriented = sense > 0 ? branch.line() : branch.line().reversed();
        return new HunterBranchProgress(oriented, sense > 0 ? cursor : branch.line().size() - 1 - cursor, branch.width() / 2);
    }

    private static double abscissa(Branch branch, double cursor) {
        double length = 0;
        int last = Math.min(branch.line().size() - 1, (int) cursor);
        for (int i = 1; i <= last; i++) length += HunterPolyline.distance(branch.line().get(i - 1), branch.line().get(i));
        if (last + 1 < branch.line().size()) length += (cursor - last) * HunterPolyline.distance(branch.line().get(last), branch.line().get(last + 1));
        return length * 16;
    }

    public double project(HunterGroundPoint player) {
        this.player = player;
        if (previousPlayer != null) traveledSinceProjection += previousPlayer.distanceTo(player);
        previousPlayer = player;
        Branch branch = branches.get(engaged);
        if (branch == null || branch.line().size() < 2) return 0;
        double old = cursors.getOrDefault(engaged, 0.0);
        double cursor = boundedProjection(branch, player, old, Math.max(2, traveledSinceProjection + 2));
        traveledSinceProjection = 0;
        offBranch = HunterPolyline.at(branch.line(), cursor).distanceTo(player) > branch.width() / 2 + 2;
        if (offBranch) return rejoin(branch, player, cursor);
        cursors.put(engaged, cursor);
        return gain(branch, old, cursor);
    }

    private double rejoin(Branch branch, HunterGroundPoint player, double cursor) {
        double ahead = boundedProjection(branch, player, cursor, branch.line().size());
        boolean inside = HunterPolyline.at(branch.line(), ahead).distanceTo(player) <= branch.width() / 2;
        cursors.put(engaged, inside ? ahead : cursor);
        offBranch = !inside;
        if (offBranch) handOff(player);
        return 0;
    }

    private void handOff(HunterGroundPoint player) {
        Branch under = nearest(player);
        if (under == null || under.id().equals(engaged)) return;
        if (HunterPolyline.project(under.line(), player).distance() > under.width() / 2) return;
        Branch from = branches.get(engaged);
        long entrance = under.line().get(closest(under.line(), player));
        if (crossesFollowed(from, under, entrance)) return;
        if (cursors.containsKey(under.id()) && directions.containsKey(under.id())) resume(under.id(), entrance, trace.heading());
        else enter(under, entrance, trace.heading());
        offBranch = false;
        refusedPair = "";
        logHandOff(from, under, entrance);
    }

    public Double establishedTangent() {
        Branch branch = branches.get(engaged);
        Set<Long> added = extended.get(engaged);
        if (branch == null || added == null || offBranch) return null;
        int at = (int) Math.round(cursors.getOrDefault(engaged, 0.0));
        if (at - LOCAL_WINDOW < 0 || at + LOCAL_WINDOW >= branch.line().size()) return null;
        for (int index = at - LOCAL_WINDOW; index <= at + LOCAL_WINDOW; index++) if (!added.contains(branch.line().get(index))) return null;
        double tangent = tangent();
        return Double.isFinite(tangent) ? tangent : null;
    }

    public Double followedHeading() {
        double heading = trace.settledHeading();
        return Double.isFinite(heading) ? heading : null;
    }

    private boolean crossesFollowed(Branch from, Branch under, long entrance) {
        Double heading = followedHeading();
        if (from == null || heading == null || !trailAhead()) return false;
        double tangent = localTangent(under, closest(under.line(), HunterPolyline.point(entrance)));
        boolean joined = junctions.values().stream().anyMatch(junction -> touches(junction, from.id()) && touches(junction, under.id()));
        double angle = Math.abs(Math.IEEEremainder(tangent - heading, Math.PI));
        boolean refused = !joined && angle >= crossingAngle;
        if (refused && !refusedPair.equals(from.id() + ">" + under.id())) {
            refusedPair = from.id() + ">" + under.id();
            log.accept("HANDOFF_REFUSED from=" + from.id() + " to=" + under.id() + " angle=" + Math.round(Math.toDegrees(angle)));
        }
        return refused;
    }

    private void logHandOff(Branch from, Branch to, long entrance) {
        Set<Long> common = new HashSet<>(from.line());
        common.retainAll(to.line());
        String junction = junctions.values().stream().filter(candidate -> touches(candidate, from.id()) && touches(candidate, to.id()))
            .map(Junction::id).findFirst().orElse("none");
        log.accept("MAP_HANDOFF from=" + from.id() + " to=" + to.id() + " entrance=" + HunterCell.x(entrance) + "," + HunterCell.z(entrance)
            + " fromParent=" + from.parent() + " toParent=" + to.parent() + " shared=" + common.size() + " junction=" + junction);
    }

    private static boolean touches(Junction junction, String branch) {
        return junction.ports().stream().anyMatch(port -> port.branch().equals(branch));
    }

    private double gain(Branch branch, double old, double cursor) {
        Set<String> intervals = covered.computeIfAbsent(engaged, key -> new HashSet<>());
        double gain = 0;
        int from = (int) Math.ceil(Math.min(old, cursor) * 16);
        int to = (int) Math.floor(Math.max(old, cursor) * 16);
        for (int i = from; i < to; i++) if (intervals.add(interval(branch, i))) gain += (abscissa(branch, (i + 1) / 16.0) - abscissa(branch, i / 16.0));
        return gain;
    }

    public boolean offBranch() { return offBranch; }

    private static String interval(Branch branch, int interval) {
        int edge = interval / 16;
        long a = branch.line().get(edge);
        long b = branch.line().get(edge + 1);
        int fraction = interval % 16;
        return Math.min(a, b) + ":" + Math.max(a, b) + ":" + (a <= b ? fraction : 15 - fraction);
    }

    private int cursorAt(Branch branch) { return Math.clamp((int) Math.round(cursors.getOrDefault(engaged, 0.0)), 0, branch.line().size() - 1); }

    public long cursorCell() { Branch branch = branches.get(engaged); return branch == null ? 0 : branch.line().get(cursorAt(branch)); }

    public List<Long> cellsBetween(Long previous) {
        Branch branch = branches.get(engaged);
        if (branch == null) return List.of();
        int current = cursorAt(branch);
        int from = previous == null ? -1 : branch.line().indexOf(previous);
        if (from < 0) from = current;
        return branch.line().subList(Math.min(from, current), Math.max(from, current) + 1);
    }

    public double tangentAt(String id, long cell) {
        Branch branch = branches.get(id);
        return branch == null ? Double.NaN : localTangent(branch, closest(branch.line(), HunterPolyline.point(cell)));
    }

    public void orient(String id, long end) {
        Branch branch = branches.get(id);
        if (branch == null || player == null) return;
        if (!id.equals(engaged) || !directions.containsKey(id)) enter(branch, branch.line().get(closest(branch.line(), player)), 0);
        boolean forward = HunterFrontPath.cellsApart(end, branch.line().getLast()) <= HunterFrontPath.cellsApart(end, branch.line().getFirst());
        directions.put(id, forward ? 1 : -1);
        predictions.remove(id);
    }

    public List<Long> onward(int chunks) {
        Branch branch = branches.get(engaged);
        if (branch == null || !directions.containsKey(engaged)) return List.of();
        int step = directions.getOrDefault(engaged, 1);
        int index = Math.clamp((int) (step > 0 ? Math.ceil(cursors.getOrDefault(engaged, 0.0)) : Math.floor(cursors.getOrDefault(engaged, 0.0))), 0, branch.line().size() - 1);
        List<Long> line = new ArrayList<>();
        for (int i = index; i >= 0 && i < branch.line().size() && line.size() <= chunks; i += step) line.add(branch.line().get(i));
        return List.copyOf(line);
    }

    List<Long> behind(int chunks) {
        Branch branch = branches.get(engaged);
        if (branch == null) return List.of();
        int step = -directions.getOrDefault(engaged, 1);
        int at = Math.clamp((int) Math.round(cursors.getOrDefault(engaged, 0.0)), 0, branch.line().size() - 1);
        List<Long> line = new ArrayList<>();
        for (int i = at; i >= 0 && i < branch.line().size() && line.size() <= chunks; i += step) line.add(branch.line().get(i));
        return List.copyOf(line);
    }

    private final Map<String, List<Long>> lastExtension = new HashMap<>();
    private final Map<String, Set<Long>> extended = new HashMap<>();
    private final Map<Long, Long> revisionTried = new HashMap<>();

    Tip readTip(View view) {
        Branch branch = branches.get(engaged);
        if (branch == null) return null;
        List<Long> oriented = directions.getOrDefault(engaged, 1) > 0 ? branch.line() : branch.line().reversed();
        HunterTipReader reader = new HunterTipReader(view, oriented, branch.width());
        Tip tip = reader.read();
        long searchStarted = System.nanoTime();
        HunterTipSearch.Result search = reader.search();
        Tip revised = search.path().isEmpty() && !search.open() ? reviseHead(view, branch) : null;
        if (revised != null) return revised;
        view.grid().measurements.tipSearch(System.nanoTime() - searchStarted);
        searches.put(engaged, search);
        if (!search.exits().isEmpty() && search.split() == oriented.getLast()) publishSearchExits(branch, search);
        if (search.open() && tip.closed()) tip = new Tip(tip.cell(), tip.tangent(), tip.rays(), false);
        List<Long> supported = search.path();
        List<Long> extension = new ArrayList<>();
        for (long cell : supported) {
            if (index.owner(cell) != null) break;
            if (followed(cell, branch.width())) continue;
            extension.add(cell);
        }
        logFront(view, oriented, extension.size());
        if (!extension.isEmpty() && (search.exits().isEmpty() || extension.size() > HunterTipReader.lobeReach(branch.width()))) {
            int direction = directions.getOrDefault(engaged, 1);
            List<Long> line = new ArrayList<>(direction > 0 ? branch.line() : branch.line().reversed());
            line.addAll(extension);
            if (direction < 0) {
                line = new ArrayList<>(line.reversed());
            }
            Branch grown = new Branch(branch.id(), branch.parent(), line, branch.width());
            if (!residentRegions.contains(grown.owner())) { tips.put(engaged, tip); return tip; }
            lastExtension.put(engaged, List.copyOf(extension));
            extended.computeIfAbsent(engaged, id -> new HashSet<>()).addAll(extension);
            if (direction < 0) cursors.computeIfPresent(engaged, (id, cursor) -> cursor + extension.size());
            putBranch(grown);
            branch = grown;
            log.accept("MAP_BRANCH_EXTENDED id=" + grown.id() + " cells=" + extension.size() + " tip=" + extension.getLast());
            if (!search.exits().isEmpty()) publishSearchExits(grown, search);
            tip = read(view, grown);
        }
        if (tip.closed()) publishObservedFrontiers(view, branch, tip);
        tips.put(engaged, tip);
        return tip;
    }

    private Tip reviseHead(View view, Branch branch) {
        List<Long> added = lastExtension.get(engaged);
        int direction = directions.getOrDefault(engaged, 1);
        List<Long> oriented = direction > 0 ? branch.line() : branch.line().reversed();
        if (added == null || oriented.size() <= added.size() || oriented.getLast() != added.getLast()) return null;
        List<Long> kept = new ArrayList<>(oriented.subList(0, oriented.size() - added.size()));
        List<Long> cut = new ArrayList<>(oriented.subList(kept.size(), oriented.size()));
        long revision = view.grid().perceptionRevision();
        Long tried = revisionTried.put(kept.getLast(), revision);
        if (tried != null && tried == revision) return null;
        List<Long> other = otherContinuation(view, branch, kept, cut);
        if (other.isEmpty()) return null;
        double cursor = cursors.getOrDefault(engaged, 0.0);
        lastExtension.remove(engaged);
        if (direction < 0) cursors.put(engaged, Math.max(0, cursor - added.size()));
        else cursors.put(engaged, Math.min(cursor, kept.size() - 1.0));
        putBranch(new Branch(branch.id(), branch.parent(), direction > 0 ? kept : kept.reversed(), branch.width()));
        try {
            Tip tip = readTip(view);
            List<Long> adopted = direction > 0 ? branches.get(engaged).line() : branches.get(engaged).line().reversed();
            if (adopted.size() != kept.size() + other.size() || !adopted.subList(kept.size(), adopted.size()).equals(other)) throw mismatch(kept, other, adopted, cut);
            log.accept("MAP_HEAD_REVISION id=" + branch.id() + " removed=" + added.size() + " cells=" + branches.get(engaged).line().size());
            reanchor(branches.get(engaged));
            return tip;
        } catch (RuntimeException failure) {
            putBranch(branch);
            cursors.put(engaged, cursor);
            lastExtension.put(engaged, added);
            throw failure;
        }
    }

    private IllegalStateException mismatch(List<Long> kept, List<Long> other, List<Long> adopted, List<Long> cut) {
        List<Long> tail = adopted.size() >= kept.size() ? adopted.subList(kept.size(), adopted.size()) : List.of();
        Optional<Long> diverge = divergence(other, tail);
        Optional<Long> stop = other.stream().filter(cell -> !adopted.contains(cell)).findFirst();
        log.accept("MAP_HEAD_MISMATCH branch=" + engaged + " kept=" + HunterExitRegistry.text(kept.getLast()) + " other=" + other.size() + " adopted=" + tail.size()
            + " diverge=" + cellText(diverge) + " divergeOwner=" + ownerText(diverge) + " divergeAdded=" + diverge.map(cut::contains).orElse(false)
            + " stop=" + cellText(stop) + " stopOwner=" + ownerText(stop));
        return new IllegalStateException("adopted head differs from the probed continuation");
    }

    private static Optional<Long> divergence(List<Long> other, List<Long> tail) {
        for (int at = 0; at < other.size(); at++) if (at >= tail.size() || !tail.get(at).equals(other.get(at))) return Optional.of(other.get(at));
        return tail.size() > other.size() ? Optional.of(tail.get(other.size())) : Optional.empty();
    }

    private static String cellText(Optional<Long> cell) { return cell.map(HunterExitRegistry::text).orElse("none"); }

    private String ownerText(Optional<Long> cell) { return cell.map(index::owner).orElse("none"); }

    private record Probe(List<Long> other, boolean stopped, String stop, boolean first, boolean lobe) {
        boolean admitted() { return !other.isEmpty() && !first && !lobe; }

        String reason(boolean resident) {
            if (first) return "first-is-added";
            if (lobe) return "lobe";
            if (admitted() && !resident) return "resident";
            return stopped ? "owner" : "end";
        }
    }

    private List<Long> otherContinuation(View view, Branch branch, List<Long> kept, List<Long> cut) {
        HunterTipReader reader = new HunterTipReader(view, kept, branch.width());
        reader.read();
        HunterTipSearch.Result found = reader.search();
        Probe probe = scan(found, branch, cut);
        boolean resident = !probe.admitted() || residentLine(branch, kept, probe.other());
        noteProbe(kept, found, probe, resident);
        return probe.admitted() && resident ? probe.other() : List.of();
    }

    private Probe scan(HunterTipSearch.Result found, Branch branch, List<Long> cut) {
        Set<Long> released = new HashSet<>(cut);
        List<Long> other = new ArrayList<>();
        Optional<Long> stop = Optional.empty();
        for (long cell : found.path()) {
            if (index.owner(cell) != null && !released.contains(cell)) { stop = Optional.of(cell); break; }
            if (!followed(cell, branch.width())) other.add(cell);
        }
        boolean first = !other.isEmpty() && found.path().getFirst().equals(cut.getFirst());
        boolean lobe = !other.isEmpty() && !found.exits().isEmpty() && other.size() <= HunterTipReader.lobeReach(branch.width());
        String where = stop.map(cell -> "stop=" + HunterExitRegistry.text(cell) + " stopOwner=" + index.owner(cell) + " stopReleased=" + released.contains(cell)
            + " stopFollowed=" + followed(cell, branch.width())).orElse("stop=end stopOwner=none stopReleased=none stopFollowed=none");
        return new Probe(other, stop.isPresent(), where, first, lobe);
    }

    private boolean residentLine(Branch branch, List<Long> kept, List<Long> other) {
        List<Long> line = new ArrayList<>(kept);
        line.addAll(other);
        return residentRegions.contains(new Branch(branch.id(), branch.parent(), line, branch.width()).owner());
    }

    private void noteProbe(List<Long> kept, HunterTipSearch.Result found, Probe probe, boolean resident) {
        log.accept("MAP_PROBE kept=" + HunterExitRegistry.text(kept.getLast()) + " path=" + found.path().size() + " taken=" + probe.other().size()
            + " " + probe.stop() + " admitted=" + probe.admitted() + " reason=" + probe.reason(resident));
    }

    private void reanchor(Branch branch) {
        if (player == null) return;
        double old = cursors.getOrDefault(engaged, 0.0);
        double cursor = boundedProjection(branch, player, old, branch.line().size());
        if (HunterPolyline.at(branch.line(), cursor).distanceTo(player) > branch.width() / 2 + 2) return;
        gain(branch, old, cursor);
        cursors.put(engaged, cursor);
    }

    private void publishObservedFrontiers(View view, Branch branch, Tip tip) {
        List<Long> line = directions.getOrDefault(engaged, 1) > 0 ? branch.line() : branch.line().reversed();
        int reach = Math.min(64, HunterTipReader.lobeReach(branch.width()) + 1);
        HunterEntryBand entry = new HunterEntryBand(view, line, branch.width());
        Set<Long> pending = new HashSet<>();
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            if (Math.hypot(dx, dz) > reach) continue;
            long cell = HunterCell.key(HunterCell.x(tip.cell()) + dx, HunterCell.z(tip.cell()) + dz);
            if (index.owner(cell) != null || followed(cell, branch.width()) || !view.knowledge(cell).trail()
                || view.exclusions().forbidden(cell) || entry.contains(cell)) continue;
            pending.add(cell);
        }
        while (!pending.isEmpty()) {
            long anchor = pending.stream().mapToLong(Long::longValue).min().orElseThrow();
            Set<Long> component = HunterTrailSeed.component(anchor, new HunterTrailSeed.Reach(tip.cell(), reach), pending::contains);
            pending.removeAll(component);
            if (view.grid().frontier().values().stream().anyMatch(frontier -> component.contains(frontier.target()))) continue;
            long target = component.stream().max(Comparator.comparingDouble((Long cell) -> HunterPolyline.distance(tip.cell(), cell))
                .thenComparingLong(Long::longValue)).orElseThrow();
            double heading = Math.atan2(HunterCell.z(target) - HunterCell.z(tip.cell()), HunterCell.x(target) - HunterCell.x(tip.cell()));
            HunterTrailSeed.Fit fit = HunterTrailSeed.fit(component, heading);
            view.grid().putFrontier(new HunterFrontier("observed-trail:" + anchor, "", "", target,
                fit == null ? heading : fit.direction().sense(), 1, System.currentTimeMillis()));
        }
    }

    private void logFront(View view, List<Long> line, int grown) {
        long cap = line.getLast();
        double tangent = HunterPolyline.tangent(line);
        if (!Double.isFinite(tangent)) return;
        int trail = 0, pending = 0, unknown = 0, other = 0, farthest = 0;
        for (int dx = -FRONT_SCAN_CHUNKS; dx <= FRONT_SCAN_CHUNKS; dx++) for (int dz = -FRONT_SCAN_CHUNKS; dz <= FRONT_SCAN_CHUNKS; dz++) {
            double along = dx * Math.cos(tangent) + dz * Math.sin(tangent);
            if (along <= 0) continue;
            switch (view.knowledge(HunterCell.key(HunterCell.x(cap) + dx, HunterCell.z(cap) + dz)).state()) {
                case TRAIL -> { trail++; farthest = Math.max(farthest, (int) Math.round(along)); }
                case PENDING -> pending++;
                case UNKNOWN -> unknown++;
                default -> other++;
            }
        }
        if (logTick - tipFrontLoggedAt >= TIP_FRONT_LOG_TICKS) {
            tipFrontLoggedAt = logTick;
            log.accept("TIP_FRONT grown=" + grown + " trailAhead=" + trail + " farthestTrail=" + farthest
                + " pending=" + pending + " unknown=" + unknown + " other=" + other);
        }
    }

    private void publishSearchExits(Branch parent, HunterTipSearch.Result search) {
        if (!parent.line().contains(search.split())) return;
        List<Port> ports = new ArrayList<>();
        ports.add(new Port(parent.id(), search.split()));
        int number = 0;
        for (List<Long> path : search.exits()) {
            List<Long> cells = new ArrayList<>(path);
            if (cells.size() < 2 || cells.getFirst() != search.split()) continue;
            if (cells.stream().skip(1).allMatch(cell -> followed(cell, parent.width()))) continue;
            String id = parent.id() + ":fork:" + search.split() + ":" + number++;
            Branch exit = new Branch(id, parent.id(), cells, parent.width());
            if (!residentRegions.contains(exit.owner())) continue;
            if (!branches.containsKey(exit.id())) putBranch(exit);
            ports.add(new Port(exit.id(), search.split()));
        }
        if (ports.size() > 1) putJunction(new Junction("junction:" + search.split(), search.split(), ports));
    }

    private Tip read(View view, Branch branch) {
        List<Long> line = directions.getOrDefault(engaged, 1) > 0 ? branch.line() : branch.line().reversed();
        return new HunterTipReader(view, line, branch.width()).read();
    }

    public List<Long> oriented(Branch branch, long entrance) {
        return HunterPolyline.distance(branch.line().getFirst(), entrance) <= HunterPolyline.distance(branch.line().getLast(), entrance)
            ? branch.line() : branch.line().reversed();
    }

    List<Branch> exits(Tip tip, HunterTrailExclusions exclusions) {
        if (tip == null) return List.of();
        Set<String> connected = branchJunctions.getOrDefault(engaged, Set.of()).stream().map(junctions::get)
            .filter(junction -> junction.ports().stream().anyMatch(port -> port.branch().equals(engaged) && port.cell() == tip.cell()))
            .flatMap(junction -> junction.ports().stream()).map(Port::branch).collect(java.util.stream.Collectors.toSet());
        return connected.stream().filter(id -> !id.equals(engaged)).map(branches::get).filter(java.util.Objects::nonNull)
            .filter(branch -> {
                List<Long> line = oriented(branch, tip.cell());
                return line.size() > 1 && exclusions.allowedStep(tip.cell(), line.getFirst())
                    && exclusions.allowedStep(line.getFirst(), line.get(1)) && !exclusions.towardHighway(line)
                    && line.stream().skip(1).anyMatch(cell -> !followed(cell, branch.width()));
            }).toList();
    }

    Branch continuation(Tip tip, HunterTrailExclusions exclusions, double preferredHeading) {
        if (tip.rays().getFirst().open() && tip.rays().getFirst().cells().isEmpty()) return null;
        List<Branch> exits = exits(tip, exclusions);
        if (exits.isEmpty()) return null;
        double best = exits.stream().mapToDouble(branch -> deviation(tip, branch)).min().orElseThrow();
        return exits.stream().filter(branch -> deviation(tip, branch) <= best + Math.toRadians(2))
            .min(Comparator.comparingDouble(branch -> headingDeviation(branch, tip.cell(), preferredHeading))).orElseThrow();
    }

    private double headingDeviation(Branch branch, long entrance, double heading) {
        List<Long> line = oriented(branch, entrance);
        double tangent = HunterPolyline.tangent(line.subList(0, Math.min(LOCAL_TANGENT_CELLS, line.size())));
        return Math.abs(Math.IEEEremainder(tangent - heading, 2 * Math.PI));
    }

    private double deviation(Tip tip, Branch branch) {
        List<Long> line = oriented(branch, tip.cell());
        double tangent = HunterPolyline.tangent(line.subList(0, Math.min(LOCAL_TANGENT_CELLS, line.size())));
        return Math.abs(Math.IEEEremainder(tangent - tip.tangent(), 2 * Math.PI));
    }

    public void enter(Branch branch, long entrance, double heading) {
        if (branch == null) return;
        if (branch.id().equals(engaged) && directions.containsKey(engaged)) return;
        setEngaged(branch.id());
        int at = closest(branch.line(), HunterPolyline.point(entrance));
        directions.put(engaged, Math.cos(localTangent(branch, at) - heading) >= 0 ? 1 : -1);
        predictions.remove(engaged);
        cursors.put(engaged, (double) at);
    }

    public void resume(String id, long entrance, double heading) {
        Branch branch = branch(id);
        if (branch == null) return;
        Double cursor = cursors.get(id);
        Integer direction = directions.get(id);
        enter(branch, entrance, heading);
        if (direction != null) directions.put(id, direction);
        if (cursor != null) cursors.put(id, Math.clamp(cursor, 0, branch.line().size() - 1));
    }

    public void resumeEnd(String id, double heading) {
        Branch branch = branch(id);
        if (branch == null) return;
        setEngaged(id);
        int at = branch.line().size() - 1;
        int direction = directions.computeIfAbsent(id, key -> Math.cos(localTangent(branch, at) - heading) >= 0 ? 1 : -1);
        cursors.put(id, direction > 0 ? (double) branch.line().size() - 1 : 0.0);
        predictions.remove(id);
    }

    boolean trailAhead() {
        HunterTipSearch.Result result = searches.get(engaged);
        return result == null || result.trailAhead();
    }

    public boolean contains(long cell) { graph.refresh(this); return graph.contains(cell); }
    public HunterPathResult<List<Long>> path(long from, long to, LongPredicate forbidden) {
        graph.refresh(this);
        return graph.path(from, to, forbidden);
    }

    private static double distance(HunterGroundPoint point, long cell) { return Math.hypot(point.x() - HunterCell.x(cell) - .5, point.z() - HunterCell.z(cell) - .5); }

    public Saved snapshot(long region) {
        List<Branch> local = index.window(HunterCell.x(region) * REGION_CHUNKS, HunterCell.z(region) * REGION_CHUNKS, REGION_CHUNKS).stream()
            .map(branches::get).filter(branch -> branch != null && branch.owner() == region).toList();
        Map<String, Set<String>> intervals = new HashMap<>();
        Map<String, Double> positions = new HashMap<>();
        Map<String, Integer> orientation = new HashMap<>();
        for (Branch branch : local) {
            intervals.put(branch.id(), Set.copyOf(covered.getOrDefault(branch.id(), Set.of())));
            positions.put(branch.id(), cursors.getOrDefault(branch.id(), 0.0));
            orientation.put(branch.id(), directions.getOrDefault(branch.id(), 1));
        }
        Map<String, Long> queue = new LinkedHashMap<>();
        frontierOrder.forEach((id, ticket) -> {
            Branch branch = branches.get(id);
            if (branch != null && branch.owner() == region || frontierRegions.getOrDefault(id, Long.MIN_VALUE) == region) queue.put(id, ticket);
        });
        List<Junction> localJunctions = junctionRegions.getOrDefault(region, Set.of()).stream().map(junctions::get).toList();
        return new Saved(local, Map.copyOf(intervals), Map.copyOf(positions), Map.copyOf(orientation), Map.copyOf(queue), localJunctions,
            trace.snapshot(region), bits.of(local.stream().map(Branch::id).collect(java.util.stream.Collectors.toSet())));
    }

    public void install(Saved saved, long region) {
        residentRegions.add(region);
        if (saved == null) return;
        for (Branch branch : saved.branches()) if (branch.owner() == region && !branches.containsKey(branch.id())) {
            List<Long> line = availableRun(branch.line(), cell -> true, branch.line().getFirst());
            if (line.size() >= 2) putBranch(new Branch(branch.id(), branch.parent(), line, branch.width()));
        }
        saved.covered().forEach((id, intervals) -> { if (branches.containsKey(id)) covered.computeIfAbsent(id, key -> new HashSet<>()).addAll(intervals); });
        saved.cursors().forEach((id, cursor) -> {
            Branch branch = branches.get(id);
            if (branch != null) cursors.putIfAbsent(id, Math.clamp(cursor, 0, branch.line().size() - 1));
        });
        saved.directions().forEach((id, direction) -> { if (branches.containsKey(id)) directions.putIfAbsent(id, direction); });
        if (saved.frontierOrder() != null) saved.frontierOrder().forEach((id, ticket) -> {
            frontierOrder.putIfAbsent(id, ticket);
            frontierRegions.putIfAbsent(id, region);
        });
        nextFrontier = frontierOrder.values().stream().mapToLong(Long::longValue).max().orElse(nextFrontier);
        if (saved.junctions() != null) saved.junctions().forEach(this::putJunction);
        if (saved.bits() != null) saved.bits().forEach(bit -> { if (bit.path().size() >= 2 && branches.containsKey(bit.branch())) bits.put(bit); });
        trace.install(saved.traces(), region);
    }
    public void evict(long region) {
        Set<String> local = index.window(HunterCell.x(region) * REGION_CHUNKS, HunterCell.z(region) * REGION_CHUNKS, REGION_CHUNKS);
        for (String id : local) {
            Branch branch = branches.get(id);
            if (branch != null && branch.owner() == region && !id.equals(engaged)) { removeGeometry(id); forgetBranch(id); }
        }
        for (String id : Set.copyOf(junctionRegions.getOrDefault(region, Set.of()))) removeJunction(id);
        for (String id : frontierRegions.entrySet().stream().filter(entry -> entry.getValue() == region).map(Map.Entry::getKey).toList()) {
            frontierRegions.remove(id);
            frontierOrder.remove(id);
        }
        trace.evict(region);
        dirtyRegions.remove(region);
        residentRegions.remove(region);
        graph.clear();
    }


    public HunterRouteTrace trace() { return trace; }
}
