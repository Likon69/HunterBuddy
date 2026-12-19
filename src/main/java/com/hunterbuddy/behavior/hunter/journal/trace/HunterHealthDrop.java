package com.hunterbuddy.behavior.hunter.journal.trace;

import java.util.function.Consumer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.damagesource.DamageSource;

public final class HunterHealthDrop {
    private float health = Float.NaN;

    public void observe(LocalPlayer player, Consumer<String> log) {
        float now = player.getHealth();
        if (now < health) {
            DamageSource source = player.getLastDamageSource();
            var velocity = player.getDeltaMovement();
            log.accept("HEALTH_DROP from=" + health + " to=" + now + " fallDistance=" + player.fallDistance
                + " speed=" + velocity.length() + " vy=" + velocity.y + " onGround=" + player.onGround()
                + " gliding=" + player.isFallFlying() + " source=" + (source == null ? "none" : source.type().msgId()));
        }
        health = now;
    }
}
