package com.hunterbuddy.modules.mixin;

import com.hunterbuddy.modules.tridentfly.TridentClientSupport;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDataS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDeltaUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.network.packet.s2c.play.UnloadChunkS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public abstract class TridentFlySupportPacketsMixin {
    @Inject(method = "onPlayerPositionLook", at = @At("HEAD"))
    private void hunterBuddy$beforeSupportTeleport(PlayerPositionLookS2CPacket packet, CallbackInfo info) {
        TridentClientSupport.get().beforeTeleport(packet);
    }

    @Inject(method = "onPlayerPositionLook", at = @At("RETURN"))
    private void hunterBuddy$afterSupportTeleport(PlayerPositionLookS2CPacket packet, CallbackInfo info) {
        TridentClientSupport.get().afterTeleport(packet);
    }

    @Inject(method = "onBlockUpdate", at = @At("RETURN"))
    private void hunterBuddy$supportBlockUpdate(BlockUpdateS2CPacket packet, CallbackInfo info) {
        TridentClientSupport.get().serverBlock(packet.getPos(), packet.getState());
    }

    @Inject(method = "onChunkDeltaUpdate", at = @At("RETURN"))
    private void hunterBuddy$supportChunkDelta(ChunkDeltaUpdateS2CPacket packet, CallbackInfo info) {
        TridentClientSupport.get().serverDelta(packet);
    }

    @Inject(method = "onChunkData", at = @At("RETURN"))
    private void hunterBuddy$supportChunkData(ChunkDataS2CPacket packet, CallbackInfo info) {
        TridentClientSupport.get().serverChunk(packet.getChunkX(), packet.getChunkZ(), false);
    }

    @Inject(method = "onUnloadChunk", at = @At("RETURN"))
    private void hunterBuddy$supportChunkUnload(UnloadChunkS2CPacket packet, CallbackInfo info) {
        TridentClientSupport.get().serverChunk(packet.pos().x, packet.pos().z, true);
    }
}
