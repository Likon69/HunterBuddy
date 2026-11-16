package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.HunterBuddyAddon;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.MinecraftClient;
import meteordevelopment.meteorclient.utils.player.ChatUtils;

final class HunterRouteReset {
    private static final String PENDING_MESSAGE = "ROUTE_RESET pending, applied at next join";
    private static volatile boolean pending;
    private static String pendingServer;
    private static CompletableFuture<Void> applying;
    private static final Map<String, Long> revisions = new HashMap<>();

    private HunterRouteReset() {}

    static synchronized void request() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.getNetworkHandler() == null) {
            pending = true;
            pendingServer = null;
            report(PENDING_MESSAGE);
            return;
        }
        String server = HunterWorldSession.serverOf(client);
        revisions.merge(server, 1L, Long::sum);
        applying = reset(server);
        applying.whenComplete((done, ex) -> client.execute(() -> report(ex == null ? "ROUTE_RESET routes cleared"
            : "ROUTE_RESET failed: " + Objects.toString(ex.getMessage(), ex.getClass().getSimpleName()))));
    }

    static synchronized CompletableFuture<Void> beforePilotStateLoad(String server) {
        if (!pending) return applying == null ? CompletableFuture.completedFuture(null) : applying;
        if (applying != null && applying.isCompletedExceptionally()) {
            applying = null;
            pendingServer = null;
        }
        if (applying == null || !Objects.equals(pendingServer, server)) {
            pendingServer = server;
            revisions.merge(server, 1L, Long::sum);
            applying = reset(server);
        }
        CompletableFuture<Void> future = applying;
        future.whenComplete((ignored, error) -> {
            if (error != null) return;
            synchronized (HunterRouteReset.class) {
                if (applying != future || !pending || !Objects.equals(pendingServer, server)) return;
                pending = false;
                pendingServer = null;
                applying = null;
            }
        });
        return future;
    }

    static synchronized long revision(String server) { return revisions.getOrDefault(server, 0L); }

    static synchronized boolean inProgress(String server) {
        return pending && (pendingServer == null || Objects.equals(pendingServer, server))
            || applying != null && !applying.isDone();
    }

    private static CompletableFuture<Void> reset(String server) {
        HunterMemoryStore store = HunterMemoryStore.open(HunterBuddyAddon.LOG::info);
        return store.loadPilotState(server).thenCompose(state -> store.savePilotState(server,
            new HunterPilotState(1, Map.of(), Map.of(), Map.of(), state.reportedSites(), state.skips().stream()
                .filter(skip -> skip.status() == HunterNode.Skip.EXPLORED || skip.status() == HunterNode.Skip.FAILED).toList(),
                List.of(), true, "", Map.of(), state.learning(), HunterSearchState.NONE, state.userPortals(), List.of())))
            .thenCompose(done -> store.clearRoutes(server)).thenCompose(ignored -> HunterAtlasMaps.reset(server));
    }

    private static void report(String message) {
        HunterBuddyAddon.LOG.info("HunterBot {}", message);
        ChatUtils.info("%s", "HunterBot " + message);
    }
}
