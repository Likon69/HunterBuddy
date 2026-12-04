package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterDiagnostics;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegionMemory;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.MinecraftClient;

public final class HunterSignalIntake implements AutoCloseable {
    private final HunterSettings settings;
    private final Consumer<String> log;
    private final HunterWorldSession world;
    private final HunterRegionMemory regions;
    private final HunterSignalPerception signalPerception;
    private final HunterSignalSource signalSource;
    private final HunterOwnChunks ownChunks = new HunterOwnChunks();
    private final HunterOwnCounted ownCounted = new HunterOwnCounted();
    private final Deque<PendingSignals> waitingSignals = new ArrayDeque<>();
    private long dropped;

    public HunterSignalIntake(MinecraftClient client, HunterSettings settings, Consumer<String> log, HunterWorldSession world, HunterRegionMemory regions) {
        this.settings = settings;
        this.log = log;
        this.world = world;
        this.regions = regions;
        signalPerception = new HunterSignalPerception(settings.integer("pending-signals"), log);
        signalSource = new HunterSignalSource(client, signalPerception, settings, log);
    }

    private Consumer<HunterSignal> fresh = signal -> { };
    private Predicate<HunterSignal> ownBlocks = signal -> false;

    public HunterSignalSource source() { return signalSource; }
    public void fresh(Consumer<HunterSignal> value) { fresh = value; }
    public void ownBlocks(Predicate<HunterSignal> value) { ownBlocks = value; }
    public void poll() { signalSource.poll(); }
    public void bind() { signalSource.bind(world.session(), world.dimension()); }
    public void clear() { signalSource.clear(); }
    public void clearWaiting() { waitingSignals.clear(); }
    public void drain() { signalPerception.drain(settings.integer("results-per-tick"), batch -> mergeSignals(batch, 0)); }
    public void chunks(int session, HunterDimension dimension, List<HunterSignal> signals, HunterSignalPolicy policy) { signalPerception.chunks(session,
        dimension, signals, policy); }
    public long dropped() { return dropped; }
    public long captureDropped() { return signalSource.dropped() + signalPerception.dropped(); }

    public void mergeWaiting() {
        int signalCount = Math.min(waitingSignals.size(), settings.integer("results-per-tick"));
        for (int i = 0; i < signalCount; i++) {
            PendingSignals pending = waitingSignals.removeFirst();
            mergeSignals(pending.batch(), pending.passes());
        }
    }

    private void mergeSignals(HunterSignalPerception.Batch batch, int passes) {
        if (batch.session() != world.session() || batch.dimension() != world.dimension()) return;
        HunterGrid grid = regions.grid();
        if (grid == null) return;
        HunterSignalPolicy policy = settings.signalPolicy();
        List<HunterSignal> blocked = new ArrayList<>();
        for (HunterSignal signal : batch.signals()) {
            if (!regions.ready(world.dimension(), grid, signal.chunkX(), signal.chunkZ())) { blocked.add(signal); continue; }
            HunterCell cell = grid.cell(signal.chunkX(), signal.chunkZ());
            HunterSignal counted = ownCounted.without(signal, ownBlocks);
            if (counted == null) continue;
            HunterSignal current = counted.era() == ChunkEra.UNSEEN && cell != null ? counted.withEra(cell.era()) : counted;
            if (ownChunks.excludes(current, world.dimension(), grid)) continue;
            if (grid.putSignal(current, policy.regionLimit())) {
                if (HunterDiagnostics.on()) log.accept(newSignalLine(current, policy));
                if (current.kind().lasting()) fresh.accept(current);
            }
        }
        if (!blocked.isEmpty()) {
            if (passes < settings.integer("waiting-passes") && waitingSignals.size() < settings.integer("pending-signals")) {
                waitingSignals.addLast(new PendingSignals(new HunterSignalPerception.Batch(batch.session(), batch.dimension(), List.copyOf(blocked)), passes + 1));
            } else dropped += blocked.size();
        }
    }

    private String newSignalLine(HunterSignal current, HunterSignalPolicy policy) {
        return "HunterBot SIGNAL_NEW kind=" + current.kind() + " dim=" + world.dimension() + " chunk=" + current.chunkX() + "," + current.chunkZ()
            + " count=" + current.count() + " example=" + current.x() + "," + current.y() + "," + current.z() + " era=" + current.era()
            + " weight=" + policy.weight(current.kind()) + " mode=" + (current.kind().live ? "LIVE" : "DURABLE")
            + (current.note().isEmpty() ? "" : " " + current.note());
    }

    @Override
    public void close() { signalSource.clear(); signalPerception.close(); }

    private record PendingSignals(HunterSignalPerception.Batch batch, int passes) {}
}
