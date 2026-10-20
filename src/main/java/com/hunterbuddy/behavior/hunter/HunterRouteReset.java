package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.HunterBuddyAddon;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import net.minecraft.client.MinecraftClient;

final class HunterRouteReset {
    private HunterRouteReset() {}

    static void request(HunterSettings settings) {
        settings.routeResetDone();
        if (settings.running()) {
            report("ROUTE_RESET refused: stop HunterBot before resetting the route");
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.getNetworkHandler() == null) {
            report("ROUTE_RESET refused: join a world before resetting the route");
            return;
        }
        String server = HunterWorldSession.serverOf(client);
        HunterMemoryStore store = HunterMemoryStore.open(HunterBuddyAddon.LOG::info);
        store.loadPilotState(server)
            .thenCompose(state -> store.savePilotState(server,
                new HunterPilotState(1, Map.of(), Set.of(), Map.of(), state.reportedSites(), state.skips(), state.crossings())))
            .whenComplete((done, ex) -> {
                store.close();
                client.execute(() -> report(ex == null ? "ROUTE_RESET"
                    : "ROUTE_RESET failed: " + Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())));
            });
    }

    private static void report(String message) {
        HunterBuddyAddon.LOG.info("HunterBot {}", message);
        ChatUtils.info("%s", "HunterBot " + message);
    }
}
