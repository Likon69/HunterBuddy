package com.hunterbuddy.util;

import com.hunterbuddy.modules.mixin.accessors.PlayerInventoryAccessor;
import com.hunterbuddy.modules.mixin.accessors.UpdateSelectedSlotS2CPacketAccessor;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.entity.player.Inventory;

public final class ServerSlot {
    private static ServerSlot INSTANCE;

    private final Minecraft mc = Minecraft.getInstance();
    private int serverSlot = -1;
    private boolean serverPicked;
    private boolean sending;

    private ServerSlot() {
        MeteorClient.EVENT_BUS.subscribe(this);
    }

    public static ServerSlot get() {
        if (INSTANCE == null) {
            INSTANCE = new ServerSlot();
        }

        return INSTANCE;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (this.serverSlot == -1 && this.mc.player != null) {
            this.serverSlot = this.clientSlot();
        }
    }

    @EventHandler
    private void onSend(PacketEvent.Send event) {
        if (this.sending || !(event.packet instanceof ServerboundSetCarriedItemPacket packet)) {
            return;
        }

        int slot = packet.getSlot();
        if (!Inventory.isHotbarSlot(slot) || (slot == this.serverSlot && !this.serverPicked)) {
            event.cancel();
            return;
        }

        this.serverPicked = false;
        this.serverSlot = slot;
    }

    @EventHandler
    private void onReceive(PacketEvent.Receive event) {
        if (event.packet instanceof ClientboundSetHeldSlotPacket packet) {
            this.serverSlot = ((UpdateSelectedSlotS2CPacketAccessor) (Object) packet).getSlot();
            this.serverPicked = true;
        }
    }

    @EventHandler
    private void onGameLeft(GameLeftEvent event) {
        this.serverSlot = -1;
    }

    public void select(int slot) {
        if (this.mc.player == null || this.mc.getConnection() == null) {
            return;
        }

        if (this.serverSlot == -1) {
            this.serverSlot = this.clientSlot();
        }

        if (Inventory.isHotbarSlot(slot) && slot != this.serverSlot) {
            this.send(slot);
        }
    }

    public void resync() {
        if (this.mc.player == null || this.mc.getConnection() == null) {
            return;
        }

        int slot = this.clientSlot();
        if (slot != this.serverSlot) {
            this.send(slot);
        }
    }

    public int slot() {
        return this.serverSlot;
    }

    private void send(int slot) {
        this.sending = true;

        try {
            this.mc.getConnection().send(new ServerboundSetCarriedItemPacket(slot));
            this.serverPicked = false;
            this.serverSlot = slot;
        } finally {
            this.sending = false;
        }
    }

    private int clientSlot() {
        return ((PlayerInventoryAccessor) this.mc.player.getInventory()).getSelectedSlot();
    }
}
