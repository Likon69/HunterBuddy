package com.hunterbuddy.mcp.server;

import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.minecraft.client.MinecraftClient;

public final class McpClientThread {
    private volatile boolean closed;
    private final java.util.concurrent.Executor executor;
    private final java.util.function.BooleanSupplier worldOpen;

    public McpClientThread() { executor = null; worldOpen = null; }

    public McpClientThread(java.util.concurrent.Executor executor, java.util.function.BooleanSupplier worldOpen) {
        this.executor = java.util.Objects.requireNonNull(executor);
        this.worldOpen = java.util.Objects.requireNonNull(worldOpen);
    }

    public <T> T world(Callable<T> action) throws Exception {
        return call(() -> {
            if (worldOpen == null) requireWorld();
            else if (!worldOpen.getAsBoolean()) throw new IllegalArgumentException("no world open");
            return action.call();
        });
    }

    public static void requireWorld() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null) throw new IllegalArgumentException("no world open");
    }

    public <T> T call(Callable<T> action) throws Exception {
        if (closed) throw new IllegalArgumentException("MCP module is off");
        FutureTask<T> task = new FutureTask<>(() -> {
            if (closed) throw new IllegalArgumentException("MCP module is off");
            return action.call();
        });
        if (executor != null) executor.execute(task);
        else {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.isOnThread()) task.run();
            else client.execute(task);
        }
        try { return task.get(5, TimeUnit.SECONDS); }
        catch (TimeoutException error) { task.cancel(false); throw new IllegalArgumentException("client thread timeout"); }
        catch (InterruptedException error) { task.cancel(false); Thread.currentThread().interrupt(); throw error; }
        catch (java.util.concurrent.ExecutionException error) {
            if (error.getCause() instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalStateException("client action failed", error.getCause());
        }
    }

    public void close() { closed = true; }
}
