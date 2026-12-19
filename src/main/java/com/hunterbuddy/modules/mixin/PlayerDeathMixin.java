package com.hunterbuddy.modules.mixin;

import com.hunterbuddy.events.PlayerDeathEvent;
import meteordevelopment.meteorclient.MeteorClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Turns the server's death announcement into an event.
 *
 * <p>Read from the packet rather than from the player's health. Watching
 * {@code getHealth() <= 0} looks simpler but is unreliable: health dips through
 * transient states, respawn resets it, and regeneration can sit on the boundary,
 * so the condition either misses a death or fires several times for one. The
 * packet arrives exactly once, at the moment it happens, and already carries the
 * fully formatted reason.
 */
@Mixin(ClientPacketListener.class)
public class PlayerDeathMixin {
    @Inject(method = "handlePlayerCombatKill", at = @At("HEAD"))
    private void hb$onDeathMessage(ClientboundPlayerCombatKillPacket packet, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();

        // The handler runs twice for one packet. Its first statement is
        // NetworkThreadUtils.forceMainThread, which — off the main thread — queues
        // the packet again and throws, so the method is re-entered on the client
        // thread. A HEAD injection therefore fires once on netty and once on main:
        // two webhooks per death, the first of them reading the player's position
        // from the wrong thread. Dropping the netty pass leaves exactly one.
        if (!client.isSameThread()) return;

        var player = client.player;

        // The packet is also sent for other players' deaths on some servers.
        if (player == null || packet.playerId() != player.getId()) return;

        com.hunterbuddy.HunterBuddyAddon.LOG.info("[HB] mixin fired: {}", "PlayerDeathMixin.java");
        com.hunterbuddy.modules.VisualRangeNotifier.notifyDeath(packet.message());
    }
}
