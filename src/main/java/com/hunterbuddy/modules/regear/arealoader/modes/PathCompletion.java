package com.hunterbuddy.modules.regear.arealoader.modes;

import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.misc.AutoReconnect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket;

final class PathCompletion {
    private static final String MESSAGE = "[Search Area] Path is complete";

    private PathCompletion() {
    }

    static void disconnect() {
        AutoReconnect autoReconnect = Modules.get().get(AutoReconnect.class);
        if (autoReconnect != null && autoReconnect.isActive()) {
            autoReconnect.toggle();
        }
        ClientPacketListener handler = Minecraft.getInstance().getConnection();
        if (handler != null) {
            handler.handleDisconnect(new ClientboundDisconnectPacket(Component.literal(MESSAGE)));
        }
    }
}
