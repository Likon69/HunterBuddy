package com.hunterbuddy.modules.sorter;

import com.hunterbuddy.modules.AutoFlyingRegear;
import com.hunterbuddy.modules.SpawnerDetector;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.world.entity.player.Player;

import static meteordevelopment.meteorclient.MeteorClient.mc;

final class SorterSafety {
    static final long PAUSE_LIMIT_NANOS = 120_000_000_000L;
    static final long RESUME_DELAY_NANOS = 5_000_000_000L;

    String waitingReason(boolean ignoreFriends) {
        String driver = driverReason();
        return driver != null ? driver : visiblePlayerReason(ignoreFriends);
    }

    String driverReason() {
        SpawnerDetector spawner = Modules.get().get(SpawnerDetector.class);
        if (spawner != null && spawner.isActive()) {
            return "SpawnerDetector active";
        }
        AutoFlyingRegear regear = Modules.get().get(AutoFlyingRegear.class);
        if (regear != null && regear.isRunning()) {
            return "AutoFlyingRegear running";
        }
        return null;
    }

    String visiblePlayerReason(boolean ignoreFriends) {
        if (mc.level == null || mc.player == null) {
            return null;
        }
        for (Player player : mc.level.players()) {
            if (player == mc.player || player.getUUID().equals(mc.player.getUUID())) {
                continue;
            }
            if (ignoreFriends && Friends.get().isFriend(player)) {
                continue;
            }
            return "Player visible: " + player.getName().getString();
        }
        return null;
    }
}
