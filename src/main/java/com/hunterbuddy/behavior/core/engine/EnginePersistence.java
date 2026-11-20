package com.hunterbuddy.behavior.core.engine;

import com.hunterbuddy.behavior.core.runtime.Clock;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TickContext;

import com.hunterbuddy.behavior.bot.Bot;
import com.hunterbuddy.behavior.bot.BotContext;
import com.hunterbuddy.behavior.bot.BotStats;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.persist.PersistentStore;
import com.hunterbuddy.behavior.persist.SharedMemoryStore;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

final class EnginePersistence {
    private final Clock clock;
    private final TickContext ctx;
    private final Consumer<String> alerts;
    private final EngineBotSlot botSlot;
    private PersistentStore store;
    private String worldKey = "simulated";
    private CompletableFuture<Map<Key<?>, Object>> memoryLoad;
    private boolean memoryReadFailed;
    private final SharedMemoryStore sharedMemory = new SharedMemoryStore();
    private CompletableFuture<BotStats.Snapshot> statsLoad;
    private long saveAt;
    private long loadingAt = -1;
    private final Map<String, BotStats> statsByBot = new LinkedHashMap<>();
    private final Map<String, CompletableFuture<BotStats.Snapshot>> statsReads = new LinkedHashMap<>();
    private final Set<String> statsRestored = new HashSet<>();
    private final AtomicLong checkpoint = new AtomicLong();

    EnginePersistence(Clock clock, TickContext ctx, Consumer<String> alerts, EngineBotSlot botSlot) {
        this.clock = clock;
        this.ctx = ctx;
        this.alerts = alerts;
        this.botSlot = botSlot;
    }

    void connect(PersistentStore store) {
        this.store = Objects.requireNonNull(store);
    }

    boolean storeAbsent() {
        return store == null;
    }

    String worldKey() {
        return worldKey;
    }

    void bind(String key) {
        worldKey = Objects.requireNonNull(key);
        ctx.bb().world(key);
    }

    void clearReadFailure() {
        memoryReadFailed = false;
    }

    BotStats statsFor(Bot next) {
        return statsByBot.computeIfAbsent(next.name(), name -> new BotStats());
    }

    void beginLoad(Bot next, BotContext context) {
        if (store != null) {
            memoryLoad = store.load(worldKey, context.owner());
            sharedMemory.load(store, worldKey);
            statsLoad = statsRestored.contains(next.name()) ? null : statsReads.computeIfAbsent(next.name(), store::loadStats);
            loadingAt = -1;
        }
    }

    void checkpoint(String owner) {
        if (owner.equals(botSlot.botOwner())) persist();
        if (sharedMemory.contains(owner)) sharedMemory.save(owner, store, worldKey, ctx.bb());
        if (store != null && owner.startsWith("bot:") && !owner.equals(botSlot.botOwner()) && !sharedMemory.contains(owner)) {
            checkpoint.incrementAndGet();
            store.save(worldKey, owner, ctx.bb().durable(owner));
        }
    }

    MemoryLoadResult loadMemory() {
        if (memoryLoad != null && !memoryLoad.isDone() || statsLoad != null && !statsLoad.isDone()
            || sharedMemory.loading()) {
            if (loadingAt < 0) loadingAt = clock.nowMs();
            if (clock.nowMs() - loadingAt >= 5_000) return MemoryLoadResult.stop(ExitReason.STOPPED, "Persistent store loading exceeded 5 seconds");
            return MemoryLoadResult.WAITING;
        }
        if (memoryLoad != null) {
            try {
                ctx.bb().loadDurable(botSlot.botOwner(), memoryLoad.join());
            } catch (CompletionException ex) {
                memoryReadFailed = true;
                memoryLoad = null;
                return MemoryLoadResult.stop(ExitReason.FAILED, "Bot memory unavailable: " + ex.getCause().getMessage());
            }
            memoryLoad = null;
        }
        sharedMemory.restore(ctx.bb(), alerts);
        if (statsLoad != null) {
            BotStats.Snapshot stored = statsLoad.exceptionally(ex -> BotStats.EMPTY).join();
            botSlot.stats().mergeCumulative(stored.cumulative());
            statsRestored.add(botSlot.bot().name());
            statsLoad = null;
        }
        return MemoryLoadResult.READY;
    }

    void saveIfDue() {
        if (store != null && clock.tick() - saveAt >= 40) persist();
    }

    void persist() {
        if (store == null || botSlot.bot() == null || botSlot.stats() == null) return;
        sharedMemory.save(store, worldKey, ctx.bb());
        if (memoryReadFailed) return;
        String owner = "bot:" + botSlot.bot().name();
        Map<Key<?>, Object> memory = new LinkedHashMap<>(ctx.bb().durable(owner));
        Map<Key<?>, Object> current = Map.copyOf(memory);
        BotStats.Snapshot snapshot = botSlot.stats().snapshot();
        String key = worldKey;
        String name = botSlot.bot().name();
        long sequence = checkpoint.incrementAndGet();
        CompletableFuture<Map<Key<?>, Object>> worldRead = memoryLoad == null ? CompletableFuture.completedFuture(Map.of()) : memoryLoad;
        CompletableFuture<BotStats.Snapshot> totals = statsLoad == null ? CompletableFuture.completedFuture(BotStats.EMPTY) : statsLoad.exceptionally(ex -> BotStats.EMPTY);
        worldRead.thenCombine(totals, (loaded, previous) -> {
            if (checkpoint.get() != sequence) return null;
            Map<Key<?>, Object> merged = new LinkedHashMap<>(loaded);
            merged.putAll(current);
            BotStats.Snapshot combined = BotStats.combine(snapshot, previous.cumulative());
            merged.put(new Key<>("stats", BotStats.Snapshot.class, Scope.WORLD, true), combined);
            store.save(key, owner, merged);
            store.saveStats(name, combined);
            return null;
        });
        saveAt = clock.tick();
    }

    void reloadMemory(String botOwner) {
        if (store != null) memoryLoad = store.load(worldKey, botOwner);
    }

    Map<Key<?>, Object> durableMemory(String owner) {
        return ctx.bb().durable(owner);
    }

    void editDurableMemory(String key, String owner, Consumer<TickContext> update) {
        Map<Key<?>, Object> memory = store == null ? Map.of() : store.load(key, owner).exceptionally(ex -> Map.of()).join();
        ctx.bb().world(key);
        try {
            ctx.bb().clear(owner, Scope.OWNER);
            ctx.bb().clear(owner, Scope.WORLD);
            ctx.bb().loadDurable(owner, memory);
            update.accept(ctx);
            if (store != null) store.overwrite(key, owner, ctx.bb().durable(owner)).join();
        } finally {
            ctx.bb().world(worldKey);
        }
    }

    void resetStats() {
        statsByBot.values().forEach(BotStats::reset);
        statsRestored.addAll(statsByBot.keySet());
        statsLoad = null;
        persist();
    }

    void registerSharedOwner(String owner) {
        if (botSlot.bot() != null) throw new IllegalStateException("register shared memory owners before starting");
        sharedMemory.register(owner);
    }
}
