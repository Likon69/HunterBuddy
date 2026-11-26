package com.hunterbuddy.behavior.resource;

import java.util.Objects;
import meteordevelopment.meteorclient.utils.player.Rotations;
import net.minecraft.client.MinecraftClient;

public final class LookOutput {
    private final MinecraftClient client;

    public LookOutput(MinecraftClient client) {
        this.client = Objects.requireNonNull(client);
    }

    public void apply(LookIntent intent) {
        if (intent == null || client.player == null || client.world == null) return;
        if (intent.silent()) {
            Rotations.rotate(intent.yaw(), intent.pitch());
            return;
        }
        client.player.setYaw(intent.yaw());
        client.player.setPitch(intent.pitch());
    }
}
