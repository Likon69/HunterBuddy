package com.hunterbuddy.modules.signs;

import net.minecraft.world.level.block.entity.SignTextSlot;
import java.util.List;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;

public final class SignRestorer {
    private ServerboundSignUpdatePacket pending;
    private ServerboundSignUpdatePacket sent;
    private int ticksLeft;

    public void queue(SignRecord original, boolean front, int delayTicks) {
        pending = new ServerboundSignUpdatePacket(
            original.key().pos(),
            List.of(original.line(front, 0),
                    original.line(front, 1),
                    original.line(front, 2),
                    original.line(front, 3)),
            front ? SignTextSlot.FRONT : SignTextSlot.BACK
        );
        ticksLeft = delayTicks;
    }

    public boolean tick(ClientPacketListener network) {
        if (pending == null || ticksLeft-- > 0) return false;
        sent = pending;
        pending = null;
        network.send(sent);
        return true;
    }

    public boolean isOwn(Packet<?> packet) {
        return packet == sent;
    }

    public void clear() {
        pending = null;
        sent = null;
    }
}
