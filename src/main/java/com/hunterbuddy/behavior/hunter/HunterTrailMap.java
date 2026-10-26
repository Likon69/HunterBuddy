package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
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

public final class HunterTrailMap {
    private static final int LOCAL_WINDOW = 4;
    private static final int SMALL_ASSIGNMENT = 32;
    private static final int LOCAL_TANGENT_CELLS = 5;
    private static final double CURSOR_ASSIGNMENT_WEIGHT = 1000000;
    private static final int REGION_CHUNKS = 32;
    private static final double OPEN_CONTINUATION_ANGLE = Math.PI / 4;
    private final Map<String, Branch> branches = new LinkedHashMap<>();
    private final Map<String, Junction> junctions = new LinkedHashMap<>();
    private final Map<String, Set<String>> covered = new HashMap<>();
    private final Map<String, Double> cursors = new HashMap<>();
    private final Map<String, Integer> directions = new HashMap<>();
    private final Map<String, Tip> tips = new HashMap<>();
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
    private final Set<Long> dirtyRegions = new HashSet<>();
    final HunterRouteTrace trace = new HunterRouteTrace(residentRegions::contains, dirtyRegions::add);
    private Consumer<String> log = line -> {};

    void residentRegions(Set<Long> regions) { residentRegions.clear(); residentRegions.addAll(regions); }
    long revision() { return revision; }
    Branch branch(String id) { return id == null ? null : branches.get(id); }
    void logger(Consumer<String> sink) { log = sink; }
    Set<Long> dirtyRegions() { Set<Long> result = Set.copyOf(dirtyRegions); dirtyRegions.clear(); return result; }

    void enqueue(HunterFrontier frontier) {
        String key = frontier.segment().isEmpty() ? frontier.id() : frontier.segment();
        frontierOrder.computeIfAbsent(key, id -> ++nextFrontier);
        Branch branch = branches.get(key);
        frontierRegions.put(key, branch == null ? HunterRegion.key(HunterCell.x(frontier.target()), HunterCell.z(frontier.target())) : branch.owner());
    }

    long order(String id) { return frontierOrder.getOrDefault(id, Long.MAX_VALUE); }
    private String engaged;

    public record Branch(String id, String parent, List<Long> line, double width) {
        public Branch { line = List.copyOf(line); }
        long owner() { long cell = line.get(line.size() / 2); return HunterRegion.key(HunterCell.x(cell), HunterCell.z(cell)); }
    }
    public record Port(String branch, long cell) {}
    public record Junction(String id, long cell, List<Port> ports) {
        public Junction { ports = List.copyOf(ports); }
    }
    public record Saved(List<Branch> branches, Map<String, Set<String>> covered, Map<String, Double> cursors,
                        Map<String, Integer> directions, Map<String, Long> frontierOrder, List<Junction> junctions,
                        List<HunterRouteTrace.Piece> traces) {}
    public record Ray(long last, List<Long> cells, HunterCellKnowledge.State termination, double direction) {
        boolean open() { return termination == HunterCellKnowledge.State.UNKNOWN || termination == HunterCellKnowledge.State.PENDING; }
    }
    public record Tip(long cell, double tangent, List<Ray> rays, boolean closed) {}
    record View(HunterGrid grid, HunterDimension dimension, HunterNavigation navigation, HunterTrailExclusions exclusions) {
        HunterCellKnowledge knowledge(long cell) { return navigation.knowledge(grid, dimension, cell); }
    }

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
            long preferred = previous != null && cursors.containsKey(id) ? cursorCell(previous) : segment.centerline().get(segment.centerline().size() / 2);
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
                if (incoming.get(i).centerline().contains(cursor)) { keeper = i; break; }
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
        int old = Math.clamp((int) prior, 0, previous.line().size() - 1);
        int next = branch.line().indexOf(previous.line().get(old));
        if (next >= 0) cursors.put(branch.id(), Math.min(branch.line().size() - 1, next + prior - old));
        else cursors.put(branch.id(), Math.clamp(prior, 0, branch.line().size() - 1));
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
        predictions.remove(id);
        revision++;
    }

    private void forgetBranch(String id) {
        covered.remove(id);
        cursors.remove(id);
        directions.remove(id);
        tips.remove(id);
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
            long center = HunterCell.key(node.chunkX, node.chunkZ);
            List<Port> ports = node.segments.stream().map(aliases::get).filter(java.util.Objects::nonNull).distinct().map(branches::get)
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
        Set<Long> common = new HashSet<>(a);
        common.retainAll(b);
        if (common.size() < 2) return 0;
        return 2.0 * common.size() / (a.size() + b.size());
    }

    private static List<Long> extend(List<Long> old, List<Long> incoming) {
        List<Long> common = incoming.stream().filter(old::contains).toList();
        if (common.size() < 2) return aligned(old, incoming);
        List<Long> oriented = old.indexOf(common.getFirst()) <= old.indexOf(common.getLast()) ? incoming : incoming.reversed();
        List<Long> shared = oriented.stream().filter(old::contains).toList();
        long first = shared.getFirst();
        long last = shared.getLast();
        int from = old.indexOf(first);
        int to = old.indexOf(last);
        List<Long> result = new ArrayList<>();
        if (oriented.indexOf(first) == 0) result.addAll(old.subList(0, from));
        result.addAll(oriented);
        if (oriented.indexOf(last) == oriented.size() - 1) result.addAll(old.subList(to + 1, old.size()));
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
        if (engaged != null && cursors.containsKey(engaged) && directions.containsKey(engaged)) return branches.get(engaged);
        Branch branch = engaged != null ? branches.get(engaged) : nearest(player);
        if (branch == null) return null;
        engaged = branch.id();
        int index = closest(branch.line(), player);
        cursors.putIfAbsent(engaged, (double) index);
        double tangent = localTangent(branch, index);
        if (directions.putIfAbsent(engaged, Math.cos(tangent - heading) >= 0 ? 1 : -1) == null) predictions.remove(engaged);
        return branch;
    }

    boolean covers(HunterGroundPoint player) { return nearest(player) != null; }

    private Branch nearest(HunterGroundPoint player) {
        return index.window((int) player.x(), (int) player.z(), LOCAL_WINDOW).stream()
            .map(branches::get).filter(java.util.Objects::nonNull)
            .filter(candidate -> candidate.line().stream().anyMatch(cell -> distance(player, cell) <= LOCAL_WINDOW))
            .min(Comparator.comparingDouble(candidate -> candidate.line().stream().mapToDouble(cell -> distance(player, cell)).min().orElseThrow())).orElse(null);
    }

    Branch seed(List<Long> line, double width, HunterGroundPoint player) {
        List<Long> run = availableRun(line, cell -> true, line.get(closest(line, player)));
        if (run.size() < 2) return null;
        Branch branch = new Branch(UUID.randomUUID().toString(), null, run, width);
        if (!residentRegions.contains(branch.owner())) return null;
        putBranch(branch);
        engaged = branch.id();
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

    void select(String id) {
        if (id == null || !branches.containsKey(id)) return;
        engaged = id;
        cursors.remove(id);
        directions.remove(id);
        predictions.remove(id);
    }
    void release() { engaged = null; }
    public String engaged() { return engaged; }
    public List<Branch> branches() { return List.copyOf(branches.values()); }
    List<Branch> around(int x, int z, int radius) { return index.window(x, z, radius).stream().map(branches::get).filter(java.util.Objects::nonNull).toList(); }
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

    double width() { Branch branch = branches.get(engaged); return branch == null ? 1 : branch.width(); }
    double cursor() { Branch branch = branches.get(engaged); return branch == null ? 0 : abscissa(branch, cursors.getOrDefault(engaged, 0.0)); }
    double tangent() {
        Branch branch = branches.get(engaged);
        return branch == null ? Double.NaN : localTangent(branch, (int) Math.round(cursors.getOrDefault(engaged, 0.0)))
            + (directions.getOrDefault(engaged, 1) < 0 ? Math.PI : 0);
    }

    private static double abscissa(Branch branch, double cursor) {
        double length = 0;
        int last = Math.min(branch.line().size() - 1, (int) cursor);
        for (int i = 1; i <= last; i++) length += HunterPolyline.distance(branch.line().get(i - 1), branch.line().get(i));
        if (last + 1 < branch.line().size()) length += (cursor - last) * HunterPolyline.distance(branch.line().get(last), branch.line().get(last + 1));
        return length * 16;
    }

    double project(HunterGroundPoint player) {
        Branch branch = branches.get(engaged);
        if (branch == null || branch.line().size() < 2) return 0;
        double old = cursors.getOrDefault(engaged, 0.0);
        double best = Double.POSITIVE_INFINITY;
        double cursor = old;
        int start = Math.max(0, (int) old - LOCAL_WINDOW);
        int end = Math.min(branch.line().size() - 2, (int) old + LOCAL_WINDOW);
        for (int i = start; i <= end; i++) {
            long a = branch.line().get(i);
            long b = branch.line().get(i + 1);
            double dx = HunterCell.x(b) - HunterCell.x(a);
            double dz = HunterCell.z(b) - HunterCell.z(a);
            double square = dx * dx + dz * dz;
            double t = square == 0 ? 0 : Math.clamp(((player.x() - HunterCell.x(a) - .5) * dx + (player.z() - HunterCell.z(a) - .5) * dz) / square, 0, 1);
            double distance = Math.hypot(player.x() - HunterCell.x(a) - .5 - t * dx, player.z() - HunterCell.z(a) - .5 - t * dz);
            if (distance < best) { best = distance; cursor = i + t; }
        }
        cursors.put(engaged, cursor);
        if (best > branch.width() / 2 + 1) return 0;
        Set<String> intervals = covered.computeIfAbsent(engaged, key -> new HashSet<>());
        double gain = 0;
        int from = (int) Math.ceil(Math.min(old, cursor) * 16);
        int to = (int) Math.floor(Math.max(old, cursor) * 16);
        for (int i = from; i < to; i++) if (intervals.add(interval(branch, i))) gain += (abscissa(branch, (i + 1) / 16.0) - abscissa(branch, i / 16.0));
        return gain;
    }

    private static String interval(Branch branch, int interval) {
        int edge = interval / 16;
        long a = branch.line().get(edge);
        long b = branch.line().get(edge + 1);
        int fraction = interval % 16;
        return Math.min(a, b) + ":" + Math.max(a, b) + ":" + (a <= b ? fraction : 15 - fraction);
    }

    List<Long> onward(int chunks) {
        Branch branch = branches.get(engaged);
        if (branch == null || !directions.containsKey(engaged)) return List.of();
        int step = directions.getOrDefault(engaged, 1);
        int index = Math.clamp((int) (step > 0 ? Math.ceil(cursors.getOrDefault(engaged, 0.0)) : Math.floor(cursors.getOrDefault(engaged, 0.0))), 0, branch.line().size() - 1);
        List<Long> line = new ArrayList<>();
        for (int i = index; i >= 0 && i < branch.line().size() && line.size() <= chunks; i += step) line.add(branch.line().get(i));
        return List.copyOf(line);
    }

    Tip readTip(View view) {
        Branch branch = branches.get(engaged);
        if (branch == null) return null;
        Tip tip = read(view, branch);
        Ray forward = tip.rays().getFirst();
        if (forward.open() && forward.cells().isEmpty()) { tips.put(engaged, tip); return tip; }
        Tip initial = tip;
        Ray supported = initial.rays().stream().filter(ray -> !ray.cells().isEmpty())
            .filter(ray -> Math.abs(Math.IEEEremainder(ray.direction() - initial.tangent(), 2 * Math.PI)) <= OPEN_CONTINUATION_ANGLE)
            .filter(ray -> HunterPolyline.distance(initial.cell(), ray.last()) > HunterTipReader.lobeReach(branch.width()))
            .min(Comparator.comparingDouble((Ray ray) -> Math.abs(Math.IEEEremainder(ray.direction() - initial.tangent(), 2 * Math.PI)))
                .thenComparing(Comparator.comparingInt((Ray ray) -> ray.cells().size()).reversed())).orElse(null);
        if (supported != null) {
            List<Long> extension = new ArrayList<>();
            for (long cell : supported.cells()) {
                if (index.owner(cell) != null) break;
                extension.add(cell);
            }
            if (!extension.isEmpty()) {
                int direction = directions.getOrDefault(engaged, 1);
                List<Long> line = new ArrayList<>(direction > 0 ? branch.line() : branch.line().reversed());
                line.addAll(extension);
                if (direction < 0) {
                    line = new ArrayList<>(line.reversed());
                }
                Branch grown = new Branch(branch.id(), branch.parent(), line, branch.width());
                if (!residentRegions.contains(grown.owner())) { tips.put(engaged, tip); return tip; }
                if (direction < 0) cursors.computeIfPresent(engaged, (id, cursor) -> cursor + extension.size());
                putBranch(grown);
                log.accept("MAP_BRANCH_EXTENDED id=" + grown.id() + " cells=" + extension.size() + " tip=" + supported.last());
                tip = read(view, grown);
            }
        }
        tips.put(engaged, tip);
        return tip;
    }

    private Tip read(View view, Branch branch) {
        List<Long> line = directions.getOrDefault(engaged, 1) > 0 ? branch.line() : branch.line().reversed();
        return new HunterTipReader(view, line, branch.width()).read();
    }

    List<Long> oriented(Branch branch, long entrance) {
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
                    && exclusions.allowedStep(line.getFirst(), line.get(1)) && !exclusions.towardHighway(line);
            }).toList();
    }

    Branch continuation(Tip tip, HunterTrailExclusions exclusions) {
        if (tip.rays().getFirst().open() && tip.rays().getFirst().cells().isEmpty()) return null;
        List<Branch> exits = exits(tip, exclusions);
        if (exits.isEmpty()) return null;
        Branch straight = exits.stream().min(Comparator.comparingDouble(branch -> deviation(tip, branch))).orElseThrow();
        if (tip.rays().getFirst().open() && deviation(tip, straight) > OPEN_CONTINUATION_ANGLE) return null;
        return straight;
    }

    private double deviation(Tip tip, Branch branch) {
        List<Long> line = oriented(branch, tip.cell());
        double tangent = HunterPolyline.tangent(line.subList(0, Math.min(LOCAL_TANGENT_CELLS, line.size())));
        return Math.abs(Math.IEEEremainder(tangent - tip.tangent(), 2 * Math.PI));
    }

    void enter(Branch branch, long entrance) {
        if (branch == null) return;
        engaged = branch.id();
        int direction = oriented(branch, entrance) == branch.line() ? 1 : -1;
        directions.put(engaged, direction);
        predictions.remove(engaged);
        cursors.put(engaged, direction > 0 ? 0.0 : (double) branch.line().size() - 1);
    }

    void resume(String id, long entrance) {
        Branch branch = branch(id);
        if (branch == null) return;
        Double cursor = cursors.get(id);
        Integer direction = directions.get(id);
        long port = direction != null && direction < 0 ? branch.line().getLast() : branch.line().getFirst();
        enter(branch, direction == null ? entrance : port);
        if (cursor != null) cursors.put(id, Math.clamp(cursor, 0, branch.line().size() - 1));
    }

    boolean contains(long cell) { graph.refresh(this); return graph.contains(cell); }
    HunterPathResult<List<Long>> path(long from, long to, LongPredicate forbidden) {
        graph.refresh(this);
        return graph.path(from, to, forbidden);
    }

    private static double distance(HunterGroundPoint point, long cell) { return Math.hypot(point.x() - HunterCell.x(cell) - .5, point.z() - HunterCell.z(cell) - .5); }

    Saved snapshot(long region) {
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
            trace.snapshot(region));
    }

    void install(Saved saved, long region) {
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
        trace.install(saved.traces(), region);
    }
    void evict(long region) {
        Set<String> local = index.window(HunterCell.x(region) * REGION_CHUNKS, HunterCell.z(region) * REGION_CHUNKS, REGION_CHUNKS);
        for (String id : local) {
            Branch branch = branches.get(id);
            if (branch != null && branch.owner() == region) { removeGeometry(id); forgetBranch(id); }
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

}
