package com.hunterbuddy.modules.mixin;

import com.hunterbuddy.modules.tridentfly.TridentClientSupport;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class TridentFlySupportPacketsMixin {
    @Inject(method = "handleMovePlayer", at = @At("HEAD"))
    private void hunterBuddy$beforeSupportTeleport(ClientboundPlayerPositionPacket packet, CallbackInfo info) {
        TridentClientSupport.get().beforeTeleport(packet);
    }

    @Inject(method = "handleMovePlayer", at = @At("RETURN"))
    private void hunterBuddy$afterSupportTeleport(ClientboundPlayerPositionPacket packet, CallbackInfo info) {
        TridentClientSupport.get().afterTeleport(packet);
    }

    @Inject(method = "handleBlockUpdate", at = @At("RETURN"))
    private void hunterBuddy$supportBlockUpdate(ClientboundBlockUpdatePacket packet, CallbackInfo info) {
        TridentClientSupport.get().serverBlock(packet.getPos(), packet.getBlockState());
    }

    @Inject(method = "handleChunkBlocksUpdate", at = @At("RETURN"))
    private void hunterBuddy$supportChunkDelta(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo info) {
        TridentClientSupport.get().serverDelta(packet);
    }

    @Inject(method = "handleLevelChunkWithLight", at = @At("RETURN"))
    private void hunterBuddy$supportChunkData(ClientboundLevelChunkWithLightPacket packet, CallbackInfo info) {
        TridentClientSupport.get().serverChunk(packet.getX(), packet.getZ(), false);
    }

    @Inject(method = "handleForgetLevelChunk", at = @At("RETURN"))
    private void hunterBuddy$supportChunkUnload(ClientboundForgetLevelChunkPacket packet, CallbackInfo info) {
        TridentClientSupport.get().serverChunk(packet.pos().x(), packet.pos().z(), true);
    }
}
