package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTracks;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.LongPredicate;
import java.util.function.Supplier;

public final class HunterSelectionPlanner {
    public enum Lane { FLIGHT, VEIL }

    public record Plan(List<HunterSelectionChains.Chain> chains, List<HunterLineTrack> tracks, Set<Long> band, List<String> log) {}

    public record Selection(HunterDimension dimension, List<String> ids, Map<String, HunterTrailMap.Branch> branches, Collection<HunterTrailMap.Junction> junctions) {}

    public record Ground(HunterGroundPoint here, LongPredicate trail, double closing) {}

    public static final class Job<T> {
        private final CompletableFuture<T> result = new CompletableFuture<>();
        private final AtomicReference<Future<?>> task = new AtomicReference<>();

        public boolean done() { return result.isDone(); }

        public T join() { return result.join(); }

        public void cancel() {
            result.cancel(true);
            Future<?> queued = task.get();
            if (queued != null) queued.cancel(true);
        }
    }

    private static final Map<Lane, ScheduledThreadPoolExecutor> LANES = new EnumMap<>(Lane.class);

    static {
        for (Lane lane : Lane.values()) {
            ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(1, work -> {
                Thread thread = new Thread(work, "HunterBot-" + lane.name().toLowerCase(Locale.ROOT) + "-planner");
                thread.setDaemon(true);
                return thread;
            });
            executor.setRemoveOnCancelPolicy(true);
            LANES.put(lane, executor);
        }
    }

    private HunterSelectionPlanner() {}

    public static HunterSelectionChains.Input input(Selection selection, Ground ground) {
        HunterSelectionPlan plan = HunterSelectionPlan.create(selection.dimension(), selection.ids(), selection.branches(), ground.here());
        return new HunterSelectionChains.Input(plan, selection.branches(), selection.junctions(), ground.trail(), ground.closing());
    }

    public static Plan compute(HunterSelectionChains.Input input, HunterLineTracks.Projection projection) {
        List<String> log = new ArrayList<>();
        List<HunterSelectionChains.Chain> chains = HunterSelectionChains.of(input, log::add);
        Set<Long> band = new HashSet<>();
        for (HunterSelectionChains.Chain chain : chains) band.addAll(chain.band());
        return new Plan(chains, HunterLineTracks.of(chains, projection, log::add), band, List.copyOf(log));
    }

    public static <T> Job<T> submit(Lane lane, Supplier<T> work) {
        Job<T> job = new Job<>();
        job.task.set(LANES.get(lane).submit(() -> run(job, work)));
        return job;
    }

    public static <A, B> Job<B> then(CompletableFuture<A> source, Lane lane, Function<A, B> next) {
        Job<B> job = new Job<>();
        source.whenComplete((value, failure) -> {
            if (failure != null) job.result.completeExceptionally(failure);
            else if (!job.result.isDone()) job.task.set(LANES.get(lane).submit(() -> run(job, () -> next.apply(value))));
        });
        return job;
    }

    private static <T> void run(Job<T> job, Supplier<T> work) {
        try {
            job.result.complete(work.get());
        } catch (Throwable failure) {
            job.result.completeExceptionally(failure);
        }
    }
}
