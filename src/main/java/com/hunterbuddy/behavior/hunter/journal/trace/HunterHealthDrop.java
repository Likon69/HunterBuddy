package com.hunterbuddy.behavior.hunter.journal.trace;

import java.util.function.Consumer;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.damage.DamageSource;

public final class HunterHealthDrop {
    private float health = Float.NaN;

    public void observe(ClientPlayerEntity player, Consumer<String> log) {
        float now = player.getHealth();
        if (now < health) {
            DamageSource source = player.getRecentDamageSource();
            var velocity = player.getVelocity();
            log.accept("HEALTH_DROP from=" + health + " to=" + now + " fallDistance=" + player.fallDistance
                + " speed=" + velocity.length() + " vy=" + velocity.y + " onGround=" + player.isOnGround()
                + " gliding=" + player.isGliding() + " source=" + (source == null ? "none" : source.getType().msgId()));
        }
        health = now;
    }
}
