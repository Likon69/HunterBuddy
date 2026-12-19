package com.hunterbuddy.modules.visualrange;

import meteordevelopment.meteorclient.MeteorClient;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import java.util.Objects;

public final class PlayerIdentity {
    private PlayerIdentity() {
    }

    public static boolean isSelf(Player other) {
        LocalPlayer me = MeteorClient.mc.player;
        if (me == null) return false;
        return other == me
            || Objects.equals(other.getUUID(), me.getUUID())
            || Objects.equals(other.getGameProfile().name(), me.getGameProfile().name());
    }
}
