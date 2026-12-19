package com.hunterbuddy.behavior.resource;

import java.util.Objects;
import meteordevelopment.meteorclient.utils.player.Rotations;
import net.minecraft.client.Minecraft;

public final class LookOutput {
    private final Minecraft client;

    public LookOutput(Minecraft client) {
        this.client = Objects.requireNonNull(client);
    }

    public void apply(LookIntent intent) {
        if (intent == null || client.player == null || client.level == null) return;
        if (intent.silent()) {
            Rotations.rotate(intent.yaw(), intent.pitch());
            return;
        }
        client.player.setYRot(intent.yaw());
        client.player.setXRot(intent.pitch());
    }
}
