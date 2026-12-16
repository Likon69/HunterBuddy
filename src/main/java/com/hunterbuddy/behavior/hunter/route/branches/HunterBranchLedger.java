package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.LongToIntFunction;

public final class HunterBranchLedger {
    static final String END = "END";
    static final String JUNCTION = "JUNCTION";
    static final String HIGHWAY = "HIGHWAY";
    public static final String UNREACHABLE = "UNREACHABLE";
    public static final String CROSSING_NOW = "CROSSING_NOW";
    public static final String REQUESTED = "REQUESTED";
    static final String UNSEEN_END = "UNSEEN_END";
    static final String LOST = "LOST";
    static final String CONTINUED = "CONTINUED";
    static final String STALLED = "STALLED";
    static final int UNSEEN_END_RETRY_TICKS = 1200;
    private final Map<String, Integer> unseenEnds = new HashMap<>();
    private final Map<String, HunterFrontier> unseenFrontiers = new HashMap<>();
    private final Map<String, Long> unseenObservations = new HashMap<>();
    private final Map<String, Parked> parked = new HashMap<>();
    private final Map<String, String> ends = new HashMap<>();

    public boolean parked(String id) { return parked.containsKey(id); }
    int parkedCount() { return parked.size(); }
    public boolean parkedAfter(HunterDimension current, long tick) { return parked.values().stream().anyMatch(known -> known.dimension() != current && known.tick() > tick); }
    public long parkedOutside(HunterDimension current) { return parked.values().stream().filter(known -> known.dimension() != current).count(); }
    int resumes(String id) { Parked known = parked.get(id); return known == null ? 0 : known.resumes(); }
    String reason(String id) { Parked known = parked.get(id); return known == null ? "" : known.reason(); }
    public boolean ended(HunterDimension dimension, String id) { return ends.containsKey(key(dimension, id)); }
    public boolean endedAs(HunterDimension dimension, String id, String kind) { return kind.equals(ends.get(key(dimension, id))); }

    public boolean reopen(HunterDimension dimension, String id) { return ends.remove(key(dimension, id)) != null; }

    String unseenRoot(String id) { HunterFrontier known = unseenFrontiers.get(id); return known == null ? id : known.id(); }
    HunterFrontier unseenFrontier(String id) { return unseenFrontiers.get(unseenRoot(id)); }
    boolean unseen(String id) { return unseenEnds.getOrDefault(unseenRoot(id), 0) > 0; }
    boolean unseenAlias(String id) { return !unseenRoot(id).equals(id); }

    Set<String> unseenGroup(String id) {
        String root = unseenRoot(id);
        Set<String> group = new HashSet<>();
        group.add(root);
        unseenFrontiers.forEach((alias, frontier) -> { if (frontier.id().equals(root)) group.add(alias); });
        return group;
    }

    void releaseUnseenGroup(String id) {
        Set<String> group = unseenGroup(id);
        for (String member : group) {
            parked.remove(member);
            unseenEnds.remove(member);
            unseenFrontiers.remove(member);
            unseenObservations.remove(member);
        }
    }

    List<HunterFrontier> unseenFrontiers(HunterDimension dimension) {
        return unseenEnds.keySet().stream().map(unseenFrontiers::get).filter(Objects::nonNull).filter(frontier -> {
            Parked known = parked.get(frontier.id());
            return known != null && known.dimension() == dimension;
        }).toList();
    }

    void bindUnseenFrontier(HunterFrontier frontier) { unseenFrontiers.putIfAbsent(frontier.id(), frontier); }

    long unseenRetryIn(String id, long tick) {
        Parked known = parked.get(unseenRoot(id));
        return known == null || !unseen(id) ? 0 : Math.max(0, UNSEEN_END_RETRY_TICKS - (tick - known.tick()));
    }

    boolean unseenChanged(String id, Long observation) {
        String root = unseenRoot(id);
        Parked known = parked.get(root);
        return known != null && observation != null && !observation.equals(unseenObservations.get(root));
    }

    void attachUnseen(HunterDimension dimension, String id, HunterFrontier frontier, long tick) {
        reopen(dimension, id);
        park(dimension, id, UNSEEN_END, tick, frontier.target(), 0);
        unseenFrontiers.put(id, frontier);
    }

    void park(HunterDimension dimension, String id, String reason, long tick, Long target, int cells) {
        Parked known = parked.get(id);
        parked.put(id, new Parked(dimension, reason, tick, known == null ? 0 : known.resumes(), known == null ? 0 : known.failures(), target, cells, false));
    }

    void forget(String id) { parked.remove(id); }

    void noteFailure(String id) {
        Parked known = parked.get(id);
        if (known != null) parked.put(id, new Parked(known.dimension(), known.reason(), known.tick(), known.resumes(), known.failures() + 1, known.target(),
            known.cells(), known.woken()));
    }

    int failures(String id) { Parked known = parked.get(id); return known == null ? 0 : known.failures(); }

    public void release(HunterDimension dimension, String reason) {
        parked.values().removeIf(known -> known.dimension() == dimension && known.reason().equals(reason));
    }

    void resume(String id) {
        Parked known = parked.get(id);
        if (known != null) parked.put(id, new Parked(known.dimension(), known.reason(), known.tick(), known.resumes() + 1, known.failures(), known.target(), known.cells(), false));
    }

    boolean finish(HunterDimension dimension, String id, String kind) {
        parked.remove(id);
        return ends.putIfAbsent(key(dimension, id), kind) == null;
    }

    public void wakeAll() {
        parked.replaceAll((id, known) -> new Parked(known.dimension(), known.reason(), known.tick(), known.resumes(), known.failures(), known.target(), known.cells(), true));
    }

    boolean woken(String id, LongToIntFunction trailCells) {
        Parked known = parked.get(id);
        return known != null && (known.woken() || known.target() != null && trailCells.applyAsInt(known.target()) > known.cells());
    }

    public Map<String, HunterDeferral> deferrals(long clock) {
        Map<String, HunterDeferral> snapshot = new HashMap<>();
        parked.forEach((id, known) -> snapshot.put(id, new HunterDeferral(known.dimension(), known.reason(), Math.max(0, clock - known.tick()),
            known.resumes(), known.failures(), known.target(), known.cells(), known.woken(), unseenEnds.getOrDefault(id, 0), unseenFrontier(id), unseenObservations.get(id))));
        return snapshot;
    }

    public Map<String, String> ends() { return Map.copyOf(ends); }

    Set<String> parkedIds() { return Set.copyOf(parked.keySet()); }

    public Set<String> parkedFor(HunterDimension dimension, String reason) {
        Set<String> ids = new HashSet<>();
        parked.forEach((id, known) -> { if (known.dimension() == dimension && known.reason().equals(reason)) ids.add(id); });
        return ids;
    }

    public Set<String> endedIds(HunterDimension dimension) {
        String prefix = dimension + "|";
        Set<String> ids = new HashSet<>();
        ends.keySet().stream().filter(key -> key.startsWith(prefix)).forEach(key -> ids.add(key.substring(prefix.length())));
        return ids;
    }

    public void restore(Map<String, HunterDeferral> deferrals, Map<String, String> finished, long clock) {
        parked.clear();
        ends.clear();
        unseenEnds.clear();
        unseenFrontiers.clear();
        unseenObservations.clear();
        deferrals.forEach((id, known) -> parked.put(id, new Parked(known.dimension(), known.reason(), clock - known.age(), known.resumes(), known.failures(),
            known.target(), known.cells(), known.woken())));
        ends.putAll(finished);
    }

    public String summary(HunterDimension dimension, long crossed) {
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
