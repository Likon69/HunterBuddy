package com.hunterbuddy.behavior.mc.inventory;

import static com.hunterbuddy.behavior.mc.inventory.InventoryStacks.capacity;
import static com.hunterbuddy.behavior.mc.inventory.InventoryStacks.item;
import static com.hunterbuddy.behavior.mc.inventory.InventoryStacks.matches;
import static com.hunterbuddy.behavior.mc.inventory.InventoryStacks.matchingCount;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.resource.GatePolicy;
import com.hunterbuddy.behavior.resource.Lease;
import com.hunterbuddy.behavior.resource.LeaseState;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.util.QuietClicks;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import meteordevelopment.meteorclient.events.packets.ContainerSlotUpdateEvent;
import meteordevelopment.meteorclient.events.packets.InventoryEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.s2c.play.SetCursorItemS2CPacket;
import net.minecraft.network.packet.s2c.play.SetPlayerInventoryS2CPacket;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.screen.sync.ItemStackHash;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import com.hunterbuddy.behavior.mc.runtime.WorldIdentity;
import com.hunterbuddy.behavior.mc.world.WorldReader;

public final class InventoryBridge {
    private final WorldReader world;
    private final LongSupplier ticks;
    private final Consumer<String> alert;
    private final InventoryScreenSession session;
    private final PlayerReceipts receipts;
    private final InventoryPlanner planner;
    private volatile long epoch;
    private Ticket ticket;
    private ManualTicket manual;
    private Lease manualLease;
    private void manualLease(Lease lease) { if (lease.owner().equals("mcp:inventory")) manualLease = lease; }
    private Emission emission = Emission.NONE;
    private String quarantine;
    private ScreenHandler disowned;
    private long suspendedAt = -1;
    private final Deque<CursorReceipt> cursors = new ArrayDeque<>();
    private Lease quietLease;
    private long quietAt = -1;

    public boolean readyForClick(Lease lease) {
        require(lease, Resource.INVENTORY);
        if (!world.available()) return false;
        if (quietLease == lease && quietAt == ticks.getAsLong()) return true;
        if (!com.hunterbuddy.util.QuietClicks.readyOrSettle()) return false;
        quietLease = lease;
        quietAt = ticks.getAsLong();
        return true;
    }

    public InventoryBridge(WorldReader world, LongSupplier ticks, Consumer<String> alert) {
        this.world = Objects.requireNonNull(world);
        this.ticks = Objects.requireNonNull(ticks);
        this.alert = Objects.requireNonNull(alert);
        session = new InventoryScreenSession(world, ticks);
        receipts = new PlayerReceipts(world);
        planner = new InventoryPlanner(world, session);
    }

    public boolean open(BlockPos pos, Lease lease) {
        require(lease, Resource.SCREEN);
        require(lease, Resource.INTERACT);
        require(lease, Resource.LOOK);
        manualLease(lease);
        if (isOurs() && container()) return pos.equals(session.opened());
        if (isOurs() && !transactionPending()) session.forgetScreen();
        if (quarantine != null || !world.available() || world.client().currentScreen != null || !world.loaded(pos)) return false;
        if (session.requestPending()) return false;
        net.minecraft.block.Block block = world.state(pos).getBlock();
        if (!(block instanceof net.minecraft.block.ChestBlock) && !(block instanceof net.minecraft.block.ShulkerBoxBlock)
            && block != net.minecraft.block.Blocks.ENDER_CHEST) return false;
        if (!(world.client().crosshairTarget instanceof BlockHitResult hit) || !hit.getBlockPos().equals(pos)
            || world.client().player.getEyePos().squaredDistanceTo(hit.getPos()) > 4.5 * 4.5) return false;
        session.beginRequest(pos, block);
        emission = Emission.OWN;
        try {
            world.client().interactionManager.interactBlock(world.client().player, Hand.MAIN_HAND, hit);
        } finally {
            emission = Emission.NONE;
        }
        return true;
    }

    public boolean isOurs() { return session.isOurs(); }

    public boolean ready() { return session.ready(); }

    public boolean manualReady() { return !world.legacyRegear() && quarantine == null && (ticket == null || ticket.finished()); }

    public InventoryTransaction firstTransfer() { return planner.firstTransfer(); }

    public boolean hasMatchingItem(Predicate<ItemStack> filter) { return planner.hasMatchingItem(filter); }

    public InventoryTransaction firstDeposit(Predicate<ItemStack> filter) { return planner.firstDeposit(filter); }

    public InventoryTransaction firstDeposit(Predicate<ItemStack> filter, FailureCode fullCode) { return planner.firstDeposit(filter, fullCode); }

    public Ticket click(InventoryTransaction transaction, Lease lease, long nowMs, Consumer<String> confirmed) {
        require(lease, Resource.INVENTORY);
        require(lease, Resource.SCREEN);
        if (!readyForClick(lease)) throw new IllegalStateException("inventory clicks need settling");
        if (!ready() || quarantine != null || !session.handler().getCursorStack().isEmpty()) throw new IllegalStateException("inventory authority or empty cursor required");
        if (ticket != null && !ticket.finished()) throw new IllegalStateException("inventory transaction already pending");
        if (session.handler().syncId != transaction.syncId() || transaction.fromSlot() >= session.handler().slots.size() || transaction.toSlot() >= session.handler().slots.size()) {
            throw new IllegalStateException("inventory handler changed");
        }
        Slot from = session.handler().slots.get(transaction.fromSlot());
        Slot to = session.handler().slots.get(transaction.toSlot());
        if (!matches(from.getStack(), transaction.expectedItemId(), transaction.expectedCount()) || !from.canTakeItems(world.client().player)) {
            throw new IllegalStateException("source item changed");
        }
        if (transaction.action() == SlotActionType.SWAP && (to.inventory != world.client().player.getInventory()
            || to.getIndex() < 0 || to.getIndex() > 8 || !to.canInsert(from.getStack()) || !from.canInsert(to.getStack())
            || from.getStack().getCount() > to.getMaxItemCount(from.getStack()) || to.getStack().getCount() > from.getMaxItemCount(to.getStack()))) {
            throw new IllegalStateException("SWAP requires a hotbar destination");
        }
        if (transaction.transferCount() > 0 && (!container()
            || from.inventory == world.client().player.getInventory() || to.inventory != world.client().player.getInventory()
            || !to.canInsert(from.getStack()) || capacity(to, from.getStack()) < transaction.transferCount())) {
            throw new IllegalStateException("bounded pickup requires a container source and enough player stack capacity");
        }
        if (transaction.action() == SlotActionType.QUICK_MOVE && !container()) {
            throw new IllegalStateException("QUICK_MOVE requires a container");
        }
        if (transaction.action() == SlotActionType.QUICK_MOVE && !planner.depositAllowed(from)) throw new IllegalStateException("deposit would enter the reserve of 25 obsidian");
        epoch++;
        ticket = new Ticket(transaction, lease, nowMs, session.handler().getRevision(), Objects.requireNonNull(confirmed));
        ticket.before = session.handler().slots.stream().map(slot -> slot.getStack().copy()).toList();
        ticket.received = new java.util.HashMap<>();
        emit(transaction.fromSlot(), transaction.action() == SlotActionType.SWAP ? to.getIndex() : 0, transaction.action());
        return ticket;
    }

    private void emit(int slot, int button, SlotActionType action) {
        emission = Emission.OWN;
        try {
            world.client().getNetworkHandler().sendPacket(new ClickSlotC2SPacket(session.handler().syncId, session.handler().getRevision(),
                (short) slot, (byte) button, action, new Int2ObjectOpenHashMap<>(),
                ItemStackHash.fromItemStack(session.handler().getCursorStack(), world.client().getNetworkHandler().getComponentHasher())));
        } finally {
            emission = Emission.NONE;
        }
    }

    public ManualTicket manualClick(int slot, int button, SlotActionType action, Lease lease, long nowMs) {
        require(lease, Resource.INVENTORY); require(lease, Resource.SCREEN);
        manualLease(lease);
        if (!readyForClick(lease) || !ready() || quarantine != null) throw new IllegalArgumentException("inventory not ready");
        if (transactionPending()) throw new IllegalArgumentException("inventory transaction already pending");
        if (slot < 0 || slot >= session.handler().slots.size() || action != SlotActionType.PICKUP && action != SlotActionType.QUICK_MOVE && action != SlotActionType.SWAP) throw new IllegalArgumentException("invalid slot action");
        if (action == SlotActionType.SWAP ? button < 0 || button > 8 : button < 0 || button > 1) throw new IllegalArgumentException("invalid slot button");
        Slot source = session.handler().slots.get(slot);
        ItemStack cursor = session.handler().getCursorStack();
        if (action != SlotActionType.SWAP && source.getStack().isEmpty() && cursor.isEmpty()) throw new IllegalArgumentException("empty slot and cursor");
        if (!source.getStack().isEmpty() && !source.canTakeItems(world.client().player)) throw new IllegalArgumentException("slot cannot be taken");
        if (action == SlotActionType.PICKUP && !cursor.isEmpty() && !source.canInsert(cursor)) throw new IllegalArgumentException("slot cannot accept cursor");
        if (action == SlotActionType.SWAP) {
            Slot destination = session.playerSlot(button);
            if (destination.id == source.id) throw new IllegalArgumentException("same swap slot");
            if (!destination.canInsert(source.getStack()) || !destination.getStack().isEmpty() && !source.canInsert(destination.getStack())) throw new IllegalArgumentException("swap destination refused");
            if (source.getStack().getCount() > destination.getMaxItemCount(source.getStack()) || !destination.getStack().isEmpty() && destination.getStack().getCount() > source.getMaxItemCount(destination.getStack())) throw new IllegalArgumentException("swap exceeds slot capacity");
        }
        if (action == SlotActionType.QUICK_MOVE && !planner.depositAllowed(source)) throw new IllegalArgumentException("deposit would enter the reserve of 25 obsidian");
        manual = new ManualTicket(session.handler(), slot, button, action, nowMs);
        epoch++;
        emit(slot, button, action);
        return manual;
    }

    public void manualRead() { if (manual != null && manual.expired(System.currentTimeMillis())) { manual = null; epoch++; } }

    public boolean screenOpen() {
        return world.available() && world.client().currentScreen != null;
    }

    public boolean close() {
        if (!isOurs()) return false;
        if (manual != null && !manual.confirmed && !manual.failed) return false;
        if (quarantine != null || !session.handler().getCursorStack().isEmpty() || ticket != null && !ticket.finished()) return false;
        if (session.handler() != world.client().player.playerScreenHandler) world.client().player.closeHandledScreen();
        session.forgetScreen();
        return true;
    }

    public boolean release(Lease lease) {
        if (ticket == null || ticket.lease != lease || ticket.stage == Stage.QUARANTINED || ticket.stage == Stage.RELEASED) return true;
        if (ticket.stage != Stage.RETURNING) {
            ticket.stage = Stage.RETURNING;
            ticket.revokeAt = ticks.getAsLong();
        }
        return restoreCursor();
    }

    private boolean restoreCursor() {
        if (ticket.transaction.transferCount() > 0) {
            if (ticket.serverConfirmed) { ticket.stage = Stage.RELEASED; return true; }
            if (!isOurs()) { quarantine("bounded pickup lost its inventory authority"); return true; }
            return false;
        }
        if (ticket.transaction.action() != SlotActionType.PICKUP && ticket.serverConfirmed) { ticket.stage = Stage.RELEASED; return true; }
        if (!isOurs()) {
            quarantine("inventory handler or player authority changed");
            return true;
        }
        if (ticket.transaction.action() != SlotActionType.PICKUP && session.handler().getCursorStack().isEmpty()) {
            if (!ticket.serverConfirmed) return false;
            ticket.stage = Stage.RELEASED;
            return true;
        }
        if (ticket.cursor == null && !ticket.emittedReturn) return false;
        if (ticket.cursor != null && ticket.cursor.count == 0) {
            ticket.stage = Stage.RELEASED;
            return true;
        }
        if (!ticket.emittedReturn && ticket.cursor != null) {
            Slot from = session.handler().slots.get(ticket.transaction.fromSlot());
            if (session.handler().getCursorStack().isEmpty()) return false;
            if (!matches(session.handler().getCursorStack(), ticket.transaction.expectedItemId(), ticket.transaction.expectedCount())
                || !ItemStack.areEqual(session.handler().getCursorStack(), ticket.before.get(ticket.transaction.fromSlot()))
                || !from.getStack().isEmpty() || !from.canInsert(session.handler().getCursorStack())) {
                quarantine("cursor cannot be returned safely");
                return true;
            }
            if (!com.hunterbuddy.util.QuietClicks.readyOrSettle()) return false;
            ticket.emittedReturn = true;
            ticket.cursor = null;
            emit(from.id, 0, SlotActionType.PICKUP);
        }
        return false;
    }

    public void suspend() {
        if (suspendedAt < 0) suspendedAt = ticks.getAsLong();
        if (ticket != null && !ticket.finished() && ticket.transaction.action() == SlotActionType.PICKUP) release(ticket.lease);
    }

    public void resume() {
        session.resumeRequest(suspendedAt);
        suspendedAt = -1;
    }

    public void stop() {
        if (manualLease != null) return;
        suspendedAt = -1;
        session.cancelRequest();
        if (ticket != null && !ticket.finished()) release(ticket.lease);
        else if (isOurs() && !session.handler().getCursorStack().isEmpty()) quarantine("cursor belongs to another actor at stop");
        else if (isOurs()) close();
    }

    public void advance() {
        if (manualLease != null && manualLease.state() == LeaseState.RELEASED && !transactionPending()
            && (!world.available() || world.client().player.currentScreenHandler.getCursorStack().isEmpty())) { manualLease = null; manual = null; }
        session.expireRequest(suspendedAt);
        synchronized (cursors) {
            while (!cursors.isEmpty()) {
                CursorReceipt receipt = cursors.removeFirst();
                if (manual != null && receipt.epoch == epoch && receipt.identity.equals(session.identity()) && isOurs() && world.client().getNetworkHandler() != null
                    && receipt.connection == world.client().getNetworkHandler().getConnection()) { manual.cursor = receipt.detailed.copy(); manual.confirm(session.handler()); }
                if (ticket != null && receipt.epoch == epoch && receipt.identity.equals(session.identity()) && world.available() && world.client().getNetworkHandler() != null
                    && receipt.connection == world.client().getNetworkHandler().getConnection()) acceptCursor(receipt.stack);
            }
        }
        advanceBoundedPickup();
        if (ticket != null && ticket.stage == Stage.RETURNING) {
            if (!restoreCursor() && ticks.getAsLong() - ticket.revokeAt >= GatePolicy.LEGACY.inventoryGraceTicks()) quarantine("cursor return not confirmed within 20 ticks");
        }
        if (quarantine != null && world.available() && world.client().player.currentScreenHandler.getCursorStack().isEmpty()) {
            quarantine = null;
            ticket = null;
            session.forgetScreen();
        }
        if (disowned != null && (!world.available() || world.client().player.currentScreenHandler != disowned)) disowned = null;
        if (disowned != null && quarantine == null && disowned.getCursorStack().isEmpty()) {
            world.client().player.closeHandledScreen();
            disowned = null;
        }
    }

    public void worldLost() {
        manualLease = null;
        if (manual != null) manual.failed = true;
        manual = null;
        quietLease = null;
        quietAt = -1;
        receipts.clear();
        if (ticket != null && !ticket.finished()) quarantine("session ended during an inventory transaction");
        disowned = null;
        session.forgetScreen();
        synchronized (cursors) { cursors.clear(); }
    }

    public String alertStatus() {
        return quarantine != null || ticket != null && ticket.stage == Stage.RETURNING ? status() : null;
    }

    public String status() {
        if (quarantine != null) return "INVENTORY QUARANTINED: " + quarantine;
        if (manual != null) return "INVENTORY MANUAL " + (manual.confirmed ? "CONFIRMED" : manual.failed || manual.expired(System.currentTimeMillis()) ? "UNCONFIRMED" : "PENDING") + " syncId=" + manual.syncId;
        return ticket == null ? "INVENTORY idle" : "INVENTORY " + ticket.stage + " syncId=" + ticket.transaction.syncId();
    }

    private void quarantine(String cause) {
        if (ticket != null) ticket.stage = Stage.QUARANTINED;
        if (quarantine == null) alert.accept("Inventory quarantined: " + cause + "; finish the cursor manually");
        quarantine = cause;
        session.cancelRequest();
    }

    @EventHandler
    private void inventory(InventoryEvent event) {
        session.claim();
        receipts.observeContents(event.packet.syncId(), event.packet.contents());
        if (manualAuthority(event.packet.syncId(), event.packet.revision())) {
            for (int slot = 0; slot < event.packet.contents().size(); slot++) manual.received.put(slot, event.packet.contents().get(slot).copy());
            manual.cursor = event.packet.cursorStack().copy(); manual.confirm(session.handler());
        }
        if (!receiptAuthority() || event.packet.syncId() != ticket.transaction.syncId() || event.packet.revision() <= ticket.revision) return;
        for (int slot = 0; slot < event.packet.contents().size(); slot++) acceptSlot(slot, event.packet.contents().get(slot));
        acceptCursor(StackValue.of(event.packet.cursorStack()));
    }

    @EventHandler
    private void slot(ContainerSlotUpdateEvent event) {
        receipts.observeSlot(event.packet.getSyncId(), event.packet.getSlot(), event.packet.getStack());
        if (manualAuthority(event.packet.getSyncId(), event.packet.getRevision())) {
            manual.received.put(event.packet.getSlot(), event.packet.getStack().copy()); manual.confirm(session.handler());
        }
        if (receiptAuthority() && event.packet.getSyncId() == ticket.transaction.syncId() && event.packet.getRevision() > ticket.revision) {
            acceptSlot(event.packet.getSlot(), event.packet.getStack());
        }
    }

    private boolean receiptAuthority() {
        return ticket != null && isOurs();
    }

    private boolean manualAuthority(int syncId, int revision) { return manual != null && !manual.failed && isOurs() && manual.syncId == syncId && revision > manual.revision; }

    @EventHandler(priority = EventPriority.LOWEST)
    private void receive(PacketEvent.Receive event) {
        if (event.isCancelled() || !world.available() || event.connection != world.client().getNetworkHandler().getConnection()) return;
        if (event.packet instanceof SetPlayerInventoryS2CPacket update) {
            WorldIdentity capturedWorld = world.identity();
            long capturedEpoch = epoch;
            ItemStack capturedStack = update.contents().copy();
            world.client().execute(() -> {
                if (world.available() && capturedWorld.equals(world.identity())) {
                    receipts.observePlayer(update.slot(), capturedStack);
                    if (receiptAuthority() && epoch == capturedEpoch && session.handler().syncId == 0) {
                        for (Slot slot : session.handler().slots) if (slot.inventory == world.client().player.getInventory() && slot.getIndex() == update.slot()) acceptSlot(slot.id, capturedStack);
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
        synchronized (cursors) {
            if (cursors.size() >= 64) cursors.removeFirst();
            cursors.addLast(new CursorReceipt(captured, epoch, event.connection, StackValue.of(packet.contents()), packet.contents().copy()));
        }
    }

    @EventHandler
    private void send(PacketEvent.Send event) {
        if (session.requestPending() && emission != Emission.OWN && event.packet instanceof PlayerInteractBlockC2SPacket) session.cancelRequest();
        if (event.packet instanceof ClickSlotC2SPacket click && emission != Emission.OWN) {
            manualLease = null;
            if (manual != null && click.syncId() == manual.syncId && !manual.confirmed) manual.failed = true;
            manual = null;
            if (ticket != null && click.syncId() == ticket.transaction.syncId() && !ticket.finished()
                && (!ticket.serverConfirmed || ticket.transaction.action() == SlotActionType.PICKUP)) quarantine("another actor clicked the inventory");
            if (session.handler() != null && click.syncId() == session.handler().syncId) {
                if (world.available() && session.handler() != world.client().player.playerScreenHandler) disowned = session.handler();
                session.forgetScreen();
            }
        }
    }

    public void retryOpen() {
        if (ticket != null && !ticket.finished()) throw new IllegalStateException("cannot replay a pending transaction");
        session.forgetScreen();
    }

    public boolean transactionPending() {
        return ticket != null && !ticket.finished() || manual != null && !manual.confirmed && !manual.failed;
    }

    private void acceptSlot(int slot, ItemStack stack) {
        if (ticket == null || ticket.stage != Stage.SENT && ticket.stage != Stage.RETURNING) return;
        ticket.received.put(slot, stack.copy());
        confirm();
    }

    private void acceptCursor(StackValue cursor) {
        if (ticket == null) return;
        ticket.cursor = cursor;
        confirm();
    }

    private void confirm() {
        if (ticket.serverConfirmed || ticket.stage != Stage.SENT && ticket.stage != Stage.RETURNING) return;
        InventoryTransaction tx = ticket.transaction;
        if (tx.transferCount() > 0) {
            confirmBoundedPickup();
            return;
        }
        ItemStack source = ticket.received.get(tx.fromSlot());
        if (source == null) return;
        ItemStack before = ticket.before.get(tx.fromSlot());
        boolean received = false;
        if (tx.action() == SlotActionType.SWAP) {
            ItemStack destination = ticket.received.get(tx.toSlot());
            received = destination != null && ItemStack.areEqual(destination, before)
                && ItemStack.areEqual(source, ticket.before.get(tx.toSlot()));
        } else if (tx.action() == SlotActionType.QUICK_MOVE) {
            int remaining = source.isEmpty() ? 0 : ItemStack.areItemsAndComponentsEqual(source, before) ? source.getCount() : before.getCount();
            int moved = before.getCount() - remaining;
            int gained = 0;
            boolean fromPlayer = session.handler().slots.get(tx.fromSlot()).inventory == world.client().player.getInventory();
            for (Slot slot : session.handler().slots) {
                if ((slot.inventory == world.client().player.getInventory()) == fromPlayer) continue;
                ItemStack next = ticket.received.get(slot.id);
                if (next == null) continue;
                ItemStack previous = ticket.before.get(slot.id);
                gained += matchingCount(next, before) - matchingCount(previous, before);
            }
            received = moved > 0 && gained == moved;
        } else {
            received = source.isEmpty() && ticket.cursor != null && ticket.cursor.id.equals(tx.expectedItemId())
                && ticket.cursor.count == tx.expectedCount();
        }
        if (received) {
            if (ticket.stage == Stage.SENT) ticket.stage = Stage.CONFIRMED;
            ticket.serverConfirmed = true;
            ticket.confirmed.accept("TRANSACTION_CONFIRMED syncId=" + tx.syncId() + " from=" + tx.fromSlot() + " to=" + tx.toSlot());
        }
    }

    private void confirmBoundedPickup() {
        InventoryTransaction tx = ticket.transaction;
        ItemStack before = ticket.before.get(tx.fromSlot());
        ItemStack source = ticket.received.get(tx.fromSlot());
        ItemStack destination = ticket.received.get(tx.toSlot());
        int destinationBefore = matchingCount(ticket.before.get(tx.toSlot()), before);
        if (ticket.partialReturning) {
            if (source == null || destination == null || ticket.cursor == null || ticket.cursor.count != 0
                || matchingCount(source, before) != before.getCount() - ticket.partialMoved
                || matchingCount(destination, before) != destinationBefore + ticket.partialMoved) return;
            if (ticket.stage == Stage.SENT) ticket.stage = Stage.CONFIRMED;
            ticket.serverConfirmed = true;
            ticket.confirmed.accept("BOUNDED_TRANSACTION_CONFIRMED syncId=" + tx.syncId() + " moved=" + ticket.partialMoved);
            return;
        }
        int moved = ticket.partialStarted ? ticket.partialMoved + 1 : 0;
        if (ticket.cursor == null || !ticket.cursor.id.equals(tx.expectedItemId())
            || ticket.cursor.count != before.getCount() - moved) return;
        if (!ticket.partialStarted && (source == null || !source.isEmpty())) return;
        if (ticket.partialStarted && (destination == null
            || matchingCount(destination, before) != destinationBefore + moved)) return;
        ticket.partialMoved = moved;
        ticket.partialReady = true;
    }

    private void advanceBoundedPickup() {
        if (ticket == null || ticket.transaction.transferCount() == 0 || !ticket.partialReady
            || ticket.serverConfirmed || !isOurs()
            || ticket.stage != Stage.SENT && ticket.stage != Stage.RETURNING) return;
        if (ticket.stage == Stage.RETURNING ? !QuietClicks.readyOrSettle() : !readyForClick(ticket.lease)) return;
        InventoryTransaction tx = ticket.transaction;
        boolean returning = ticket.stage == Stage.RETURNING || ticket.partialMoved >= tx.transferCount();
        ticket.partialReady = false;
        ticket.partialStarted = true;
        ticket.partialReturning = returning;
        ItemStack destination = ticket.received.get(tx.toSlot());
        ticket.received.clear();
        if (returning) ticket.received.put(tx.toSlot(), destination == null ? ticket.before.get(tx.toSlot()) : destination);
        ticket.cursor = null;
        emit(returning ? tx.fromSlot() : tx.toSlot(), returning ? 0 : 1, SlotActionType.PICKUP);
    }

    public boolean container() { return session.container(); }

    public boolean at(BlockPos pos) { return session.at(pos); }

    public boolean enderChest() { return session.enderChest(); }

    public List<ItemStack> containerContents() { return planner.containerContents(); }

    public boolean playerClaimable() {
        return world.available() && quarantine == null && world.client().currentScreen == null
            && world.client().player.currentScreenHandler == world.client().player.playerScreenHandler;
    }

    public boolean claimPlayer(Lease lease) {
        require(lease, Resource.INVENTORY);
        if (!playerClaimable()) return false;
        manualLease(lease);
        session.claimPlayerScreen();
        return true;
    }

    public boolean claimManualScreen(Lease lease) {
        require(lease, Resource.INVENTORY); require(lease, Resource.SCREEN);
        manualLease(lease);
        if (!world.available() || quarantine != null || transactionPending() || !(world.client().currentScreen instanceof HandledScreen<?>)) return false;
        session.claimManualScreen();
        return true;
    }

    public InventoryTransaction playerSwap(int fromIndex, int hotbar) { return planner.playerSwap(fromIndex, hotbar); }

    public void stopManual(Lease lease) {
        if (manualLease == lease) { manualLease = null; manual = null; }
        stop();
    }

    public InventoryTransaction takeStack(int containerSlot, ItemStack expected) { return planner.takeStack(containerSlot, expected); }

    public boolean mergesWithoutNewSlot(ItemStack expected, int maximum) { return planner.mergesWithoutNewSlot(expected, maximum); }

    public InventoryTransaction takeStackUpTo(int containerSlot, ItemStack expected, int maximum) { return planner.takeStackUpTo(containerSlot, expected, maximum); }

    public InventoryTransaction takeStackToHotbar(int containerSlot, ItemStack expected, int hotbar) { return planner.takeStackToHotbar(containerSlot, expected, hotbar); }

    public InventoryTransaction takeShulker(ShulkerSignature signature) { return planner.takeShulker(signature); }

    public InventoryTransaction storeShulker(ShulkerSignature signature) { return planner.storeShulker(signature); }

    public void observePlayer() { receipts.observePlayer(); }

    public long playerVersion() { return receipts.playerVersion(); }

    public int confirmedCount(Predicate<ItemStack> filter) { return receipts.confirmedCount(filter); }

    public boolean confirmedChest(ItemStack stack) { return receipts.confirmedChest(stack); }

    public int confirmedTotal(Predicate<ItemStack> filter) { return receipts.confirmedTotal(filter); }

    public boolean containerCapacity(java.util.function.Predicate<ItemStack> filter) { return planner.containerCapacity(filter); }

    public ItemStack sourceStack(InventoryTransaction transaction) { return planner.sourceStack(transaction); }

    public boolean playerSource(InventoryTransaction transaction) { return planner.playerSource(transaction); }

    private static void require(Lease lease, Resource resource) {
        if (lease == null || lease.state() != LeaseState.GRANTED || !lease.resources().contains(resource)) {
            throw new IllegalStateException("inventory action without " + resource + " lease");
        }
    }

    public static final class Ticket {
        private final InventoryTransaction transaction;
        private final Lease lease;
        private long startedMs;
        private final int revision;
        private final Consumer<String> confirmed;
        private Stage stage = Stage.SENT;
        private List<ItemStack> before;
        private java.util.Map<Integer, ItemStack> received;

        private StackValue cursor;
        private long revokeAt;
        private boolean emittedReturn;
        private boolean serverConfirmed;
        private boolean partialStarted;
        private boolean partialReady;
        private boolean partialReturning;
        private int partialMoved;

        private Ticket(InventoryTransaction transaction, Lease lease, long startedMs, int revision, Consumer<String> confirmed) {
            this.transaction = transaction;
            this.lease = lease;
            this.startedMs = startedMs;
            this.revision = revision;
            this.confirmed = confirmed;
        }

        public boolean confirmed() { return serverConfirmed; }
        public void delay(long ms) { startedMs += ms; }
        public boolean failed() { return stage == Stage.QUARANTINED || stage == Stage.RETURNING || stage == Stage.RELEASED; }
        public boolean expired(long nowMs) { return stage == Stage.SENT && nowMs - startedMs >= 3_000L * (transaction.transferCount() == 0 ? 1 : transaction.transferCount() + 2); }
        private boolean finished() { return stage == Stage.RELEASED || stage == Stage.QUARANTINED; }
    }

    public static final class ManualTicket {
        private final int syncId;
        private final int revision;
        private final int slot;
        private final int button;
        private final SlotActionType action;
        private final long started;
        private final List<ItemStack> before;
        private final ItemStack beforeCursor;
        private final java.util.Map<Integer, ItemStack> received = new java.util.HashMap<>();
        private ItemStack cursor;
        private boolean confirmed;
        private boolean failed;
        private ManualTicket(ScreenHandler handler, int slot, int button, SlotActionType action, long now) {
            syncId = handler.syncId; revision = handler.getRevision(); this.slot = slot; this.button = button; this.action = action; started = now;
            before = handler.slots.stream().map(value -> value.getStack().copy()).toList(); beforeCursor = handler.getCursorStack().copy();
        }
        public boolean confirmed() { return confirmed; }
        public boolean failed() { return failed; }
        public boolean expired(long now) { return now - started >= 3000; }
        private void confirm(ScreenHandler handler) {
            if (confirmed || failed) return;
            ItemStack source = received.get(slot);
            if (source == null) return;
            ItemStack original = before.get(slot);
            if (action == SlotActionType.SWAP) {
                var mc = net.minecraft.client.MinecraftClient.getInstance();
                Slot destination = handler.slots.stream().filter(value -> value.inventory == mc.player.getInventory() && value.getIndex() == button).findFirst().orElse(null);
                confirmed = destination != null && received.containsKey(destination.id) && ItemStack.areEqual(source, before.get(destination.id)) && ItemStack.areEqual(received.get(destination.id), original);
            } else if (action == SlotActionType.QUICK_MOVE) {
                int moved = original.getCount() - matchingCount(source, original);
                int gained = 0;
                for (Slot target : handler.slots) if (target.id != slot && received.containsKey(target.id)) gained += matchingCount(received.get(target.id), original) - matchingCount(before.get(target.id), original);
                confirmed = moved > 0 && gained == moved;
            } else if (cursor != null) {
                if (beforeCursor.isEmpty()) {
                    int taken = button == 0 ? original.getCount() : (original.getCount() + 1) / 2;
                    confirmed = matchingCount(cursor, original) == taken && matchingCount(source, original) == original.getCount() - taken;
                } else if (original.isEmpty() || ItemStack.areItemsAndComponentsEqual(original, beforeCursor)) {
                    int moved = matchingCount(source, beforeCursor) - matchingCount(original, beforeCursor);
                    confirmed = moved > 0 && matchingCount(cursor, beforeCursor) == beforeCursor.getCount() - moved;
                } else confirmed = ItemStack.areEqual(source, beforeCursor) && ItemStack.areEqual(cursor, original);
            }
        }
    }

    private record StackValue(String id, int count) {
        private static StackValue of(ItemStack stack) { return new StackValue(item(stack), stack.getCount()); }
    }

    private record CursorReceipt(WorldIdentity identity, long epoch, Object connection, StackValue stack, ItemStack detailed) {
    }

    private enum Stage { SENT, CONFIRMED, RETURNING, RELEASED, QUARANTINED }
    private enum Emission { NONE, OWN }
}
