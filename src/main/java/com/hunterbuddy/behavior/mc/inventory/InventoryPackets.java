package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.mc.inventory.InventoryCursor.StackValue;
import com.hunterbuddy.behavior.mc.runtime.WorldIdentity;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import meteordevelopment.meteorclient.events.packets.ContainerSlotUpdateEvent;
import meteordevelopment.meteorclient.events.packets.InventoryEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.s2c.play.SetCursorItemS2CPacket;
import net.minecraft.network.packet.s2c.play.SetPlayerInventoryS2CPacket;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;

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
        receipts.observeContents(event.packet.getSyncId(), event.packet.getContents());
        if (manual.authority(event.packet.getSyncId(), event.packet.getRevision())) {
            for (int slot = 0; slot < event.packet.getContents().size(); slot++) manual.current().receive(slot, event.packet.getContents().get(slot).copy());
            manual.current().cursor(event.packet.getCursorStack().copy()); manual.current().confirm(session.handler());
        }
        if (!tickets.receiptAuthority() || event.packet.getSyncId() != tickets.current().transaction().syncId() || event.packet.getRevision() <= tickets.current().revision()) return;
        for (int slot = 0; slot < event.packet.getContents().size(); slot++) confirmations.acceptSlot(slot, event.packet.getContents().get(slot));
        confirmations.acceptCursor(StackValue.of(event.packet.getCursorStack()));
    }

    void slot(ContainerSlotUpdateEvent event) {
        receipts.observeSlot(event.packet.getSyncId(), event.packet.getSlot(), event.packet.getStack());
        if (manual.authority(event.packet.getSyncId(), event.packet.getRevision())) {
            manual.current().receive(event.packet.getSlot(), event.packet.getStack().copy()); manual.current().confirm(session.handler());
        }
        if (tickets.receiptAuthority() && event.packet.getSyncId() == tickets.current().transaction().syncId() && event.packet.getRevision() > tickets.current().revision()) {
            confirmations.acceptSlot(event.packet.getSlot(), event.packet.getStack());
        }
    }

    void receive(PacketEvent.Receive event) {
        if (event.isCancelled() || !world.available() || event.connection != world.client().getNetworkHandler().getConnection()) return;
        if (event.packet instanceof SetPlayerInventoryS2CPacket update) {
            WorldIdentity capturedWorld = world.identity();
            long capturedEpoch = epoch.current();
            ItemStack capturedStack = update.contents().copy();
            world.client().execute(() -> {
                if (world.available() && capturedWorld.equals(world.identity())) {
                    receipts.observePlayer(update.slot(), capturedStack);
                    if (tickets.receiptAuthority() && epoch.current() == capturedEpoch && session.handler().syncId == 0) {
                        for (Slot slot : session.handler().slots) if (slot.inventory == world.client().player.getInventory()
                            && slot.getIndex() == update.slot()) confirmations.acceptSlot(slot.id, capturedStack);
                    }
                }
            });
        }
        if (event.packet instanceof net.minecraft.network.packet.s2c.play.EntityEquipmentUpdateS2CPacket equipment
            && equipment.getEntityId() == world.client().player.getId()) {
            WorldIdentity equipmentWorld = world.identity();
            for (var pair : equipment.getEquipmentList()) if (pair.getFirst() == net.minecraft.entity.EquipmentSlot.CHEST) {
                ItemStack chestStack = pair.getSecond().copy();
                world.client().execute(() -> {
                    if (world.available() && equipmentWorld.equals(world.identity())) receipts.observePlayer(38, chestStack);
                });
            }
        }
        if (!(event.packet instanceof SetCursorItemS2CPacket packet)) return;
        WorldIdentity captured = session.identity();
        if (captured == null) return;
        cursor.receive(captured, event.connection, packet);
    }

    void send(PacketEvent.Send event) {
        if (session.requestPending() && emitter.foreign() && event.packet instanceof PlayerInteractBlockC2SPacket) session.cancelRequest();
        if (event.packet instanceof ClickSlotC2SPacket click && emitter.foreign()) {
            manual.foreignClick(click.getSyncId());
            boolean unconfirmedForeignClick = (tickets.current() != null && click.getSyncId() == tickets.current().transaction().syncId() && !tickets.current().finished()
                && (!tickets.current().confirmed() || tickets.current().transaction().action() == SlotActionType.PICKUP));
            if (unconfirmedForeignClick && !unrelatedThrow(click)) quarantine.quarantine("another actor clicked the inventory");
            if (session.handler() != null && click.getSyncId() == session.handler().syncId) {
                if (world.available() && session.handler() != world.client().player.playerScreenHandler) quarantine.disown(session.handler());
                session.forgetScreen();
            }
        }
    }

    private boolean unrelatedThrow(ClickSlotC2SPacket click) {
        InventoryTransaction transaction = tickets.current().transaction();
        return click.getActionType() == SlotActionType.THROW && transaction.action() != SlotActionType.PICKUP
            && click.getSlot() != transaction.fromSlot() && click.getSlot() != transaction.toSlot();
    }
}
