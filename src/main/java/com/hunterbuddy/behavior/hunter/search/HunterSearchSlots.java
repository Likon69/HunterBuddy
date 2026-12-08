package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

public final class HunterSearchSlots {
    private static final String ISLAND_SEPARATOR = "|";
    private final Consumer<String> log;
    private final Map<String, Long> islands = new HashMap<>();
    private final Set<String> rejected = new HashSet<>();
    private final Slot<HunterSearchRequest> request = new Slot<>();
    private final Slot<HunterSearchTarget> target = new Slot<>();

    public HunterSearchSlots(Consumer<String> log) { this.log = log; }

    public boolean active() { return request.present(); }

    public boolean dataUnavailable() { return request.present() && request.get().reason() == HunterSearchRequest.Reason.DATA_UNAVAILABLE; }

    boolean stale(HunterDimension current) { return request.present() && request.get().dimension() != current; }

    public boolean targetPresent() { return target.present(); }

    boolean unplanned() { return request.present() && !target.present(); }

    public boolean islandKnown(HunterDimension dimension) {
        return islands(dimension).keySet().stream().anyMatch(id -> !rejected.contains(id));
    }

    boolean islandChoosable(HunterDimension dimension) {
        boolean arrival = request.present() && request.get().reason() == HunterSearchRequest.Reason.CROSSING_ARRIVAL;
        return !arrival && islandKnown(dimension);
    }

    public void begin(HunterSearchRequest started) {
        request.set(started);
        log.accept("SEARCH_STARTED dim=" + started.dimension() + " reason=" + started.reason());
        log.accept("OFF_TRAIL_EXCEPTION_ENTERED dim=" + started.dimension());
    }

    public void end(String why) {
        boolean was = request.present();
        request.clear();
        target.clear();
        if (was) log.accept("OFF_TRAIL_EXCEPTION_EXITED why=" + why);
    }

    public void noteIsland(HunterDimension dimension, String id, long targetCell) { islands.put(dimension + ISLAND_SEPARATOR + id, targetCell); }

    Map<String, Long> islands(HunterDimension dimension) {
        Map<String, Long> known = new HashMap<>();
        String prefix = dimension + ISLAND_SEPARATOR;
        islands.forEach((key, cell) -> { if (key.startsWith(prefix)) known.put(key.substring(prefix.length()), cell); });
        return known;
    }

    public void forgetIsland(HunterDimension dimension, String id) { islands.remove(dimension + ISLAND_SEPARATOR + id); }

    boolean rejected(String id) { return rejected.contains(id); }

    Set<String> rejectedIds() { return Set.copyOf(rejected); }

    void reject(HunterSearchTarget refused) {
        rejected.addAll(refused.members());
        rejected.add(refused.id());
        target.clear();
    }

    void choose(HunterSearchTarget chosen, double distanceBlocks, String values) {
        target.set(chosen);
        String where = "center=" + chosen.chunkX() + "," + chosen.chunkZ() + " distance=" + Math.round(distanceBlocks);
        if (chosen.kind() == HunterSearchTarget.Kind.ISLAND) log.accept("ISLAND_CHOSEN branch=" + chosen.id() + " " + where);
        else log.accept("GROUP_CHOSEN " + where + " trails=" + chosen.members().size() + " kind=" + chosen.kind() + " " + values);
    }

    public HunterSearchState state() { return new HunterSearchState(request.get(), target.get(), new HashMap<>(islands)); }

    public void restore(HunterSearchState saved) {
        HunterSearchState state = saved == null ? HunterSearchState.NONE : saved;
        if (!state.valid()) {
            log.accept("SEARCH_STATE_DROPPED reason=invalid");
            state = HunterSearchState.NONE;
        }
        request.set(state.request());
        target.set(state.target());
        islands.clear();
        islands.putAll(state.islands());
        if (request.present()) log.accept("OFF_TRAIL_EXCEPTION_ENTERED dim=" + request.get().dimension() + " restored=true");
    }

    public HunterSearchRequest request() { return request.get(); }

    public HunterSearchTarget target() { return target.get(); }

    public void noteTarget(HunterSearchTarget value) { target.set(value); }

    private static final class Slot<T> {
        private T value;

        T get() { return value; }

        void set(T next) { value = next; }

        void clear() { value = null; }

        boolean present() { return value != null; }
    }
}
