package com.hunterbuddy.behavior.mc.runtime;

import java.util.Objects;
import net.minecraft.client.Minecraft;

public record WorldIdentity(String dimensionKey, int worldId, int playerId) {
    public WorldIdentity {
        Objects.requireNonNull(dimensionKey);
    }

    public static WorldIdentity capture(Minecraft client) {
        return new WorldIdentity(client.level == null ? "none" : client.level.dimension().identifier().toString(),
            client.level == null ? 0 : System.identityHashCode(client.level), client.player == null ? -1 : client.player.getId());
    }
}
