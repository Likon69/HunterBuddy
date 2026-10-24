package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.HunterBuddyAddon;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import net.minecraft.client.MinecraftClient;

final class HunterRouteReset {
    private HunterRouteReset() {}

    static void request() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.getNetworkHandler() == null) {
            report("ROUTE_RESET refused: join a world before resetting the route");
            return;
        }
        String server = HunterWorldSession.serverOf(client);
        HunterMemoryStore store = HunterMemoryStore.open(HunterBuddyAddon.LOG::info);
        store.loadPilotState(server)
            .thenCompose(state -> store.savePilotState(server,
                new HunterPilotState(1, Map.of(), Map.of(), Map.of(), state.reportedSites(), state.skips().stream()
                    .filter(skip -> skip.status() == HunterNode.Skip.EXPLORED || skip.status() == HunterNode.Skip.FAILED).toList(), List.of(), true, "", Map.of(), state.learning(), HunterSearchState.NONE, state.userPortals())))
            .thenCompose(done -> store.clearVisited(server))
            .whenComplete((regions, ex) -> {
                client.execute(() -> report(ex == null ? "ROUTE_RESET visited cleared regions=" + regions
                    : "ROUTE_RESET failed: " + Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())));
            });
    }

    private static void report(String message) {
        HunterBuddyAddon.LOG.info("HunterBot {}", message);
        ChatUtils.info("%s", "HunterBot " + message);
    }
}
