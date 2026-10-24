package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.LongToIntFunction;

final class HunterBranchLedger {
    static final String END = "END";
    static final String JUNCTION = "JUNCTION";
    static final String HIGHWAY = "HIGHWAY";
    static final String UNREACHABLE = "UNREACHABLE";
    static final String CROSSING_NOW = "CROSSING_NOW";
    private final Map<String, Parked> parked = new HashMap<>();
    private final Map<String, String> ends = new HashMap<>();

    boolean parked(String id) { return parked.containsKey(id); }
    int parkedCount() { return parked.size(); }
    long parkedOutside(HunterDimension current) { return parked.values().stream().filter(known -> known.dimension() != current).count(); }
    int resumes(String id) { Parked known = parked.get(id); return known == null ? 0 : known.resumes(); }
    String reason(String id) { Parked known = parked.get(id); return known == null ? "" : known.reason(); }
    boolean ended(HunterDimension dimension, String id) { return ends.containsKey(key(dimension, id)); }
    boolean endedAs(HunterDimension dimension, String id, String kind) { return kind.equals(ends.get(key(dimension, id))); }

    boolean reopen(HunterDimension dimension, String id) { return ends.remove(key(dimension, id)) != null; }

    void park(HunterDimension dimension, String id, String reason, long tick, Long target, int cells) {
        Parked known = parked.get(id);
        parked.put(id, new Parked(dimension, reason, tick, known == null ? 0 : known.resumes(), known == null ? 0 : known.failures(), target, cells, false));
    }

    void noteFailure(String id) {
        Parked known = parked.get(id);
        if (known != null) parked.put(id, new Parked(known.dimension(), known.reason(), known.tick(), known.resumes(), known.failures() + 1, known.target(), known.cells(), known.woken()));
    }

    int failures(String id) { Parked known = parked.get(id); return known == null ? 0 : known.failures(); }

    void resume(String id) {
        Parked known = parked.get(id);
        if (known != null) parked.put(id, new Parked(known.dimension(), known.reason(), known.tick(), known.resumes() + 1, known.failures(), known.target(), known.cells(), false));
    }

    boolean finish(HunterDimension dimension, String id, String kind) {
        parked.remove(id);
        return ends.putIfAbsent(key(dimension, id), kind) == null;
    }

    void wakeAll() {
        parked.replaceAll((id, known) -> new Parked(known.dimension(), known.reason(), known.tick(), known.resumes(), known.failures(), known.target(), known.cells(), true));
    }

    boolean woken(String id, LongToIntFunction trailCells) {
        Parked known = parked.get(id);
        return known != null && (known.woken() || known.target() != null && trailCells.applyAsInt(known.target()) > known.cells());
    }

    Map<String, HunterDeferral> deferrals(long clock) {
        Map<String, HunterDeferral> snapshot = new HashMap<>();
        parked.forEach((id, known) -> snapshot.put(id, new HunterDeferral(known.dimension(), known.reason(), Math.max(0, clock - known.tick()),
            known.resumes(), known.failures(), known.target(), known.cells(), known.woken())));
        return snapshot;
    }

    Map<String, String> ends() { return Map.copyOf(ends); }

    Set<String> parkedIds() { return Set.copyOf(parked.keySet()); }

    Set<String> parkedFor(HunterDimension dimension, String reason) {
        Set<String> ids = new HashSet<>();
        parked.forEach((id, known) -> { if (known.dimension() == dimension && known.reason().equals(reason)) ids.add(id); });
        return ids;
    }

    Set<String> endedIds(HunterDimension dimension) {
        String prefix = dimension + "|";
        Set<String> ids = new HashSet<>();
        ends.keySet().stream().filter(key -> key.startsWith(prefix)).forEach(key -> ids.add(key.substring(prefix.length())));
        return ids;
    }

    void restore(Map<String, HunterDeferral> deferrals, Map<String, String> finished, long clock) {
        parked.clear();
        ends.clear();
        deferrals.forEach((id, known) -> parked.put(id, new Parked(known.dimension(), known.reason(), clock - known.age(), known.resumes(), known.failures(),
            known.target(), known.cells(), known.woken())));
        ends.putAll(finished);
    }

    String summary(HunterDimension dimension, long crossed) {
        Map<String, Integer> counts = new TreeMap<>();
        List<String> unreachable = new ArrayList<>();
        String prefix = dimension + "|";
        ends.forEach((key, kind) -> {
            if (!key.startsWith(prefix)) return;
            counts.merge(kind, 1, Integer::sum);
            if (kind.equals(UNREACHABLE)) unreachable.add(key.substring(prefix.length()));
        });
        long open = parked.values().stream().filter(known -> known.dimension() == dimension).count();
        return "BRANCHES_SUMMARY dim=" + dimension + " ends=" + counts + " crossed=" + crossed + " open=" + open + " unreachable=" + unreachable;
    }

    private static String key(HunterDimension dimension, String id) { return dimension + "|" + id; }

    private record Parked(HunterDimension dimension, String reason, long tick, int resumes, int failures, Long target, int cells, boolean woken) {}
}
