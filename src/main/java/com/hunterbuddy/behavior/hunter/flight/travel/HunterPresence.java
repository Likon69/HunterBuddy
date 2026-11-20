package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import net.minecraft.client.MinecraftClient;

public final class HunterPresence {
    private final MinecraftClient client;
    private final HunterSettings settings;
    private long lastNearbyPlayer;

    public HunterPresence(MinecraftClient client, HunterSettings settings) { this.client = client; this.settings = settings; }

    public void scan() {
        if (client.world.getPlayers().stream().anyMatch(player -> player != client.player
            && player.squaredDistanceTo(client.player) <= (double) settings.integer("player-radius") * settings.integer("player-radius"))) {
            lastNearbyPlayer = System.currentTimeMillis();
        }
    }

    public void reset() { lastNearbyPlayer = 0; }
    public boolean playerCooldown() { return System.currentTimeMillis() - lastNearbyPlayer < settings.integer("player-cooldown-seconds") * 1000L; }
    public long millisLeft(long now) { return Math.max(0, settings.integer("player-cooldown-seconds") * 1000L - (now - lastNearbyPlayer)); }
}
