package com.hunterbuddy.behavior.hunter.trail.exits;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IntSummaryStatistics;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongPredicate;
import java.util.stream.Stream;

public final class HunterExitRegistry {
    static final int CAPACITY = 256;
    private static final int STORED_CELLS = 512;
    private static final int CLOSED_HISTORY = 4096;
    private static final String USER = "user:";
    private final Map<String, HunterExit> exits = new LinkedHashMap<>();
    private final Consumer<String> log;
    private final LongPredicate explored;
    private int created;
    private int forgottenOldest;
    private java.util.function.BooleanSupplier planning = () -> false;
    private Runnable refusedNotice = () -> {};
    private boolean refusedNoted;

    record Candidate(long attach, long entry, List<Long> fragment, List<Long> backbone, List<Long> cells, String origin) {
        boolean beyondView() { return origin.equals(HunterFrontPath.BEYOND_VIEW); }
    }

    public HunterExitRegistry(Consumer<String> log, LongPredicate explored) {
        this.log = log;
        this.explored = explored;
    }

    public void planning(java.util.function.BooleanSupplier planning, Runnable refusedNotice) {
        this.planning = planning;
        this.refusedNotice = refusedNotice;
    }

    public int created() { return created; }
    public int forgottenOldest() { return forgottenOldest; }
    public int open() { return (int) openCount(); }

    public List<HunterExit> snapshot() { return List.copyOf(exits.values()); }

    public void restore(List<HunterExit> saved) {
        exits.clear();
        saved.forEach(exit -> exits.put(exit.id(), exit));
        if (openCount() > CAPACITY) log.accept("EXIT_REGISTRY_SATURATED capacity=" + CAPACITY + " restored=" + openCount() + " exploration-memory=incomplete");
    }

    private long openCount() { return exits.values().stream().filter(HunterExit::open).count(); }

    public Optional<HunterExit> byId(String id) { return Optional.ofNullable(exits.get(id)); }

    public List<HunterExit> open(HunterDimension dimension) {
        return exits.values().stream().filter(exit -> exit.dimension() == dimension && exit.open()).toList();
    }

    void register(HunterDimension dimension, Candidate candidate) {
        register(dimension, candidate, Set.of());
    }

    void register(HunterDimension dimension, Candidate candidate, Set<String> preserved) {
        closeReceived(dimension, preserved);
        if (exits.values().stream().anyMatch(exit -> exit.dimension() == dimension && exit.status() == HunterExit.Status.FORGOTTEN && exit.overlaps(candidate.cells()))) return;
        Optional<HunterExit> known = exits.values().stream().filter(exit -> !preserved.contains(exit.id())
            && exit.dimension() == dimension && exit.open() && exit.overlaps(candidate.cells())).findFirst();
        if (known.isPresent()) merge(known.get(), candidate);
        else absorbOrCreate(dimension, candidate, preserved);
    }

    private void closeReceived(HunterDimension dimension, Set<String> preserved) {
        for (HunterExit exit : List.copyOf(exits.values())) {
            if (exit.dimension() == dimension && exit.status() == HunterExit.Status.EXPLORE && !preserved.contains(exit.id())
                && !exit.cells().isEmpty() && exit.cells().stream().allMatch(explored::test)) close(exit.id(), "received");
        }
    }

    private void absorbOrCreate(HunterDimension dimension, Candidate candidate, Set<String> preserved) {
        List<HunterExit> touching = touching(dimension, candidate, preserved);
        if (!touching.isEmpty()) absorb(touching, candidate);
        else create(dimension, candidate);
    }

    private List<HunterExit> touching(HunterDimension dimension, Candidate candidate, Set<String> preserved) {
        Set<Long> reach = new HashSet<>();
        Stream.concat(candidate.cells().stream(), candidate.fragment().stream()).forEach(cell -> neighbourhood(cell, reach));
        return exits.values().stream().filter(exit -> !preserved.contains(exit.id()) && exit.dimension() == dimension && exit.open()
            && Stream.concat(exit.cells().stream(), exit.fragment().stream()).anyMatch(reach::contains)).toList();
    }

    private static void neighbourhood(long cell, Set<Long> into) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) into.add(HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz));
    }

    private void absorb(List<HunterExit> touching, Candidate observed) {
        HunterExit first = touching.getFirst();
        List<HunterExit> others = touching.stream().skip(1).toList();
        merge(first, joined(observed, others));
        others.forEach(exit -> close(exit.id(), "merged-into=" + first.id()));
    }

    private static Candidate joined(Candidate observed, List<HunterExit> others) {
        List<Long> fragment = new ArrayList<>(observed.fragment());
        List<Long> backbone = new ArrayList<>(observed.backbone());
        List<Long> cells = new ArrayList<>(observed.cells());
        others.forEach(exit -> { fragment.addAll(exit.fragment()); backbone.addAll(exit.backbone()); cells.addAll(exit.cells()); });
        return new Candidate(observed.attach(), observed.entry(), fragment, backbone, cells, observed.origin());
    }

    private void merge(HunterExit known, Candidate observed) {
        HunterExit exit = known.status() == HunterExit.Status.ENGAGED ? revisit(known) : known;
        List<Long> merged = Stream.concat(exit.cells().stream(), observed.cells().stream()).distinct().filter(cell -> !explored.test(cell)).toList();
        List<Long> backbone = memory(exit.backbone(), Stream.concat(observed.fragment().stream(), observed.backbone().stream()).toList());
        if (merged.isEmpty()) close(exit.id(), "received");
        else if (!merged.equals(exit.cells()) || !backbone.equals(exit.backbone())) store(exit, merged, backbone);
    }

    private static List<Long> memory(List<Long> known, List<Long> observed) {
        List<Long> all = Stream.concat(observed.stream(), known.stream()).distinct().toList();
        return all.subList(0, Math.min(STORED_CELLS, all.size()));
    }

    private void store(HunterExit exit, List<Long> merged, List<Long> backbone) {
        if (merged.size() > STORED_CELLS) log.accept("EXIT_CELLS_LIMIT id=" + exit.id() + " limit=" + STORED_CELLS + " observed=" + merged.size());
        List<Long> kept = merged.subList(0, Math.min(STORED_CELLS, merged.size()));
        long entry = entryAmong(kept, exit.entry());
        HunterExit stored = exit.withMemory(exit.fragment(), kept, backbone, entry);
        exits.put(exit.id(), stored);
        boolean moved = entry != exit.entry();
        if (moved) note(exit, label(exit), label(exit), "pruned entry=" + text(entry) + " cells=" + kept.size());
        if (moved) box(stored, "pruned");
        else if (!boxOf(kept).equals(boxOf(exit.cells()))) box(stored, "merge");
    }

    private static String boxOf(List<Long> cells) {
        IntSummaryStatistics xs = cells.stream().mapToInt(HunterCell::x).summaryStatistics();
        IntSummaryStatistics zs = cells.stream().mapToInt(HunterCell::z).summaryStatistics();
        return xs.getMin() + "," + zs.getMin() + ":" + xs.getMax() + "," + zs.getMax();
    }

    private void box(HunterExit exit, String event) {
        log.accept("EXIT_BOX id=" + exit.id() + " event=" + event + " cells=" + exit.cells().size() + " box=" + boxOf(exit.cells()));
    }

    private static long entryAmong(List<Long> kept, long wanted) {
        if (kept.contains(wanted)) return wanted;
        return kept.stream().min(Comparator.comparingInt((Long cell) -> HunterExitReturn.apart(cell, wanted)).thenComparingLong(Long::longValue)).orElseThrow();
    }

    public void keep(HunterExit exit, long cell) {
        note(exit, label(exit), label(exit), "kept open-by=" + text(cell));
    }

    private HunterExit revisit(HunterExit exit) {
        release(exit.id());
        return exits.get(exit.id());
    }

    private void create(HunterDimension dimension, Candidate candidate) {
        List<Long> stored = candidate.cells().stream().filter(cell -> !explored.test(cell)).limit(STORED_CELLS).toList();
        if (stored.isEmpty()) return;
        if (openCount() >= CAPACITY && planning.getAsBoolean()) {
            log.accept("EXIT_REFUSED reason=capacity attach=" + text(candidate.attach()) + " capacity=" + CAPACITY);
            if (!refusedNoted) refusedNotice.run();
            refusedNoted = true;
            return;
        }
        if (!planning.getAsBoolean()) refusedNoted = false;
        forgetOldestWhenFull();
        long minimum = stored.stream().mapToLong(Long::longValue).min().orElseThrow();
        String id = dimension + ":" + text(candidate.attach()) + ":" + text(minimum);
        HunterExit exit = new HunterExit(id, dimension, candidate.attach(), entryAmong(stored, candidate.entry()), candidate.fragment(), stored,
            candidate.backbone(), HunterExit.Status.EXPLORE);
        exits.put(id, exit);
        created++;
        note(exit, "new", "noted", candidate.origin() + " entry=" + text(exit.entry()) + " cells=" + candidate.cells().size() + " stored=" + stored.size()
            + " fragment=" + candidate.fragment().size() + " backbone=" + candidate.backbone().size());
        box(exit, "create");
    }

    private void note(HunterExit exit, String from, String to, String reason) {
        log.accept("EXIT_STATE id=" + exit.id() + " attach=" + text(exit.attach()) + " from=" + from + " to=" + to + " reason=" + reason);
    }

    private static String label(HunterExit exit) {
        return switch (exit.status()) {
            case EXPLORE -> "noted";
            case ENGAGED -> "taken";
            case CLOSED -> "closed";
            case FORGOTTEN -> "forgotten";
        };
    }

    public static boolean user(HunterExit exit) { return exit.id().startsWith(exit.dimension() + ":" + USER); }

    public String registerUser(HunterDimension dimension, long cell) {
        String id = dimension + ":" + USER + text(cell);
        HunterExit exit = new HunterExit(id, dimension, cell, cell, List.of(), List.of(cell), List.of(), HunterExit.Status.EXPLORE);
        exits.put(id, exit);
        note(exit, "new", "noted", "user entry=" + text(cell));
        return id;
    }

    public static java.util.OptionalLong userCell(String id) {
        int marker = id.indexOf(":" + USER);
        if (marker < 0) return java.util.OptionalLong.empty();
        String[] parts = id.substring(marker + 1 + USER.length()).split(",");
        if (parts.length != 2) return java.util.OptionalLong.empty();
        try {
            return java.util.OptionalLong.of(HunterCell.key(Integer.parseInt(parts[0]), Integer.parseInt(parts[1])));
        } catch (NumberFormatException ex) {
            return java.util.OptionalLong.empty();
        }
    }

    public static HunterDimension userDimension(String id) {
        int marker = id.indexOf(":" + USER);
        if (marker < 0) return null;
        try {
            return HunterDimension.valueOf(id.substring(0, marker));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public static String text(long cell) { return HunterCell.x(cell) + "," + HunterCell.z(cell); }

    private void forgetOldestWhenFull() {
        if (openCount() < CAPACITY) return;
        exits.values().stream().filter(exit -> exit.status() == HunterExit.Status.EXPLORE).map(HunterExit::id).findFirst().ifPresent(oldest -> {
            forgottenOldest++; close(oldest, "forgotten-oldest capacity=" + CAPACITY); });
    }

    public void release(String id) {
        byId(id).filter(exit -> exit.status() == HunterExit.Status.ENGAGED).ifPresent(exit -> note(exit, label(exit), "revisit", "front-again"));
        exits.computeIfPresent(id, (key, exit) -> exit.withStatus(HunterExit.Status.EXPLORE));
    }

    public void engage(String id) {
        byId(id).ifPresent(exit -> note(exit, label(exit), "taken", "return-reached"));
        exits.computeIfPresent(id, (key, exit) -> exit.withStatus(HunterExit.Status.ENGAGED));
    }

    public void close(String id) { close(id, "no-front"); }

    public void forget(String id) {
        byId(id).ifPresent(exit -> { note(exit, label(exit), "forgotten", "user-forgotten"); box(exit, "close:user-forgotten"); });
        exits.computeIfPresent(id, (key, exit) -> exit.withStatus(HunterExit.Status.FORGOTTEN).withBackbone(List.of()));
    }

    public void close(String id, String reason) {
        byId(id).ifPresent(exit -> { note(exit, label(exit), "closed", reason); box(exit, "close:" + reason); });
        exits.computeIfPresent(id, (key, exit) -> exit.withStatus(HunterExit.Status.CLOSED).withBackbone(List.of()));
        long closed = exits.values().stream().filter(exit -> exit.status() == HunterExit.Status.CLOSED).count();
        if (closed <= CLOSED_HISTORY) return;
        String oldest = exits.values().stream().filter(exit -> exit.status() == HunterExit.Status.CLOSED).map(HunterExit::id).findFirst().orElseThrow();
        exits.remove(oldest);
        log.accept("EXIT_HISTORY_TRUNCATED dropped=" + oldest + " limit=" + CLOSED_HISTORY + " a-closed-exit-may-be-registered-again");
    }
}
