package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.mc.inventory.InventoryCursor.StackValue;
import com.hunterbuddy.behavior.mc.runtime.WorldIdentity;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import meteordevelopment.meteorclient.events.packets.ContainerSlotUpdateEvent;
import meteordevelopment.meteorclient.events.packets.InventoryEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import net.minecraft.network.protocol.game.ClientboundSetCursorItemPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class InventoryPackets {
    private final WorldReader world;
    private final InventoryScreenSession session;
    private final PlayerReceipts receipts;
    private final InventoryManual manual;
    private final InventoryTickets tickets;
    private final InventoryConfirmations confirmations;
    private final InventoryCursor cursor;
    private final InventoryQuarantine quarantine;
    private final InventoryEpoch epoch;
    private final InventoryEmitter emitter;

    InventoryPackets(WorldReader world, InventoryScreenSession session, PlayerReceipts receipts, InventoryManual manual, InventoryTickets tickets,
                     InventoryConfirmations confirmations, InventoryCursor cursor, InventoryQuarantine quarantine, InventoryEpoch epoch, InventoryEmitter emitter) {
        this.world = world;
        this.session = session;
        this.receipts = receipts;
        this.manual = manual;
        this.tickets = tickets;
        this.confirmations = confirmations;
        this.cursor = cursor;
        this.quarantine = quarantine;
        this.epoch = epoch;
        this.emitter = emitter;
    }

    void inventory(InventoryEvent event) {
        session.claim();
        receipts.observeContents(event.packet.containerId(), event.packet.items());
        if (manual.authority(event.packet.containerId(), event.packet.stateId())) {
            for (int slot = 0; slot < event.packet.items().size(); slot++) manual.current().receive(slot, event.packet.items().get(slot).copy());
            manual.current().cursor(event.packet.carriedItem().copy()); manual.current().confirm(session.handler());
        }
        if (!tickets.receiptAuthority() || event.packet.containerId() != tickets.current().transaction().syncId() || event.packet.stateId() <= tickets.current().revision()) return;
        for (int slot = 0; slot < event.packet.items().size(); slot++) confirmations.acceptSlot(slot, event.packet.items().get(slot));
        confirmations.acceptCursor(StackValue.of(event.packet.carriedItem()));
    }

    void slot(ContainerSlotUpdateEvent event) {
        receipts.observeSlot(event.packet.getContainerId(), event.packet.getSlot(), event.packet.getItem());
        if (manual.authority(event.packet.getContainerId(), event.packet.getStateId())) {
            manual.current().receive(event.packet.getSlot(), event.packet.getItem().copy()); manual.current().confirm(session.handler());
        }
        if (tickets.receiptAuthority() && event.packet.getContainerId() == tickets.current().transaction().syncId() && event.packet.getStateId() > tickets.current().revision()) {
            confirmations.acceptSlot(event.packet.getSlot(), event.packet.getItem());
        }
    }

    void receive(PacketEvent.Receive event) {
        if (event.isCancelled() || !world.available() || event.connection != world.client().getConnection().getConnection()) return;
        if (event.packet instanceof ClientboundSetPlayerInventoryPacket update) {
            WorldIdentity capturedWorld = world.identity();
            long capturedEpoch = epoch.current();
            ItemStack capturedStack = update.contents().copy();
            world.client().execute(() -> {
                if (world.available() && capturedWorld.equals(world.identity())) {
                    receipts.observePlayer(update.slot(), capturedStack);
                    if (tickets.receiptAuthority() && epoch.current() == capturedEpoch && session.handler().containerId == 0) {
                        for (Slot slot : session.handler().slots) if (slot.container == world.client().player.getInventory()
                            && slot.getContainerSlot() == update.slot()) confirmations.acceptSlot(slot.index, capturedStack);
                    }
                }
            });
        }
        if (event.packet instanceof net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket equipment
            && equipment.getEntity() == world.client().player.getId()) {
            WorldIdentity equipmentWorld = world.identity();
            for (var pair : equipment.getSlots()) if (pair.getFirst() == net.minecraft.world.entity.EquipmentSlot.CHEST) {
                ItemStack chestStack = pair.getSecond().copy();
                world.client().execute(() -> {
                    if (world.available() && equipmentWorld.equals(world.identity())) receipts.observePlayer(38, chestStack);
                });
            }
        }
        if (!(event.packet instanceof ClientboundSetCursorItemPacket packet)) return;
        WorldIdentity captured = session.identity();
        if (captured == null) return;
        cursor.receive(captured, event.connection, packet);
    }

    void send(PacketEvent.Send event) {
        if (session.requestPending() && emitter.foreign() && event.packet instanceof ServerboundUseItemOnPacket) session.cancelRequest();
        if (event.packet instanceof ServerboundContainerClickPacket click && emitter.foreign()) {
            manual.foreignClick(click.containerId());
            boolean unconfirmedForeignClick = (tickets.current() != null && click.containerId() == tickets.current().transaction().syncId() && !tickets.current().finished()
                && (!tickets.current().confirmed() || tickets.current().transaction().action() == ContainerInput.PICKUP));
            if (unconfirmedForeignClick && !unrelatedThrow(click)) quarantine.quarantine("another actor clicked the inventory");
            if (session.handler() != null && click.containerId() == session.handler().containerId) {
                if (world.available() && session.handler() != world.client().player.inventoryMenu) quarantine.disown(session.handler());
                session.forgetScreen();
            }
        }
    }

    private boolean unrelatedThrow(ServerboundContainerClickPacket click) {
        InventoryTransaction transaction = tickets.current().transaction();
        return click.containerInput() == ContainerInput.THROW && transaction.action() != ContainerInput.PICKUP
            && click.slotNum() != transaction.fromSlot() && click.slotNum() != transaction.toSlot();
    }
}
