package com.hunterbuddy.behavior.mc.inventory;

import static com.hunterbuddy.behavior.mc.inventory.InventoryStacks.matchingCount;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.resource.Lease;
import com.hunterbuddy.behavior.mc.inventory.InventoryCursor.StackValue;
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
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import com.hunterbuddy.behavior.mc.world.WorldReader;

public final class InventoryBridge {
    private final InventoryScreenSession session;
    private final PlayerReceipts receipts;
    private final InventoryPlanner planner;
    private final InventoryQuietPeriod quiet;
    private final InventoryManual manual;
    private final InventoryClicks clicks;
    private final InventoryCursor cursor;
    private final InventoryScreens screens;
    private final InventoryLifecycle lifecycle;
    private final InventoryStatus status;
    private final InventoryPackets packets;

    public InventoryBridge(WorldReader world, LongSupplier ticks, Consumer<String> alert) {
        Objects.requireNonNull(world);
        Objects.requireNonNull(ticks);
        Objects.requireNonNull(alert);
        session = new InventoryScreenSession(world, ticks);
        receipts = new PlayerReceipts(world);
        planner = new InventoryPlanner(world, session);
        InventoryEpoch epoch = new InventoryEpoch();
        InventoryEmitter emitter = new InventoryEmitter(world, session);
        InventoryTickets tickets = new InventoryTickets(session);
        InventoryQuarantine quarantine = new InventoryQuarantine(world, alert, session, tickets);
        quiet = new InventoryQuietPeriod(world, ticks);
        InventorySuspension suspension = new InventorySuspension(ticks, session);
        manual = new InventoryManual(world, session, planner, quarantine, tickets, quiet, epoch, emitter);
        InventoryConfirmations confirmations = new InventoryConfirmations(world, session, tickets, quiet, emitter);
        clicks = new InventoryClicks(world, session, planner, quiet, quarantine, tickets, epoch, emitter);
        cursor = new InventoryCursor(world, ticks, session, tickets, manual, quarantine, confirmations, epoch, emitter);
        screens = new InventoryScreens(world, session, quarantine, tickets, manual, emitter);
        lifecycle = new InventoryLifecycle(world, session, receipts, tickets, manual, quarantine, quiet, suspension, confirmations, cursor, screens);
        status = new InventoryStatus(quarantine, manual, tickets);
        packets = new InventoryPackets(world, session, receipts, manual, tickets, confirmations, cursor, quarantine, epoch, emitter);
    }

    public boolean readyForClick(Lease lease) {
        return quiet.readyForClick(lease);
    }

    public boolean open(BlockPos pos, Lease lease) {
        return screens.open(pos, lease);
    }

    public boolean isOurs() { return session.isOurs(); }

    public boolean ready() { return session.ready(); }

    public boolean manualReady() { return manual.ready(); }

    public InventoryTransaction firstTransfer() { return planner.firstTransfer(); }

    public boolean hasMatchingItem(Predicate<ItemStack> filter) { return planner.hasMatchingItem(filter); }

    public InventoryTransaction firstDeposit(Predicate<ItemStack> filter) { return planner.firstDeposit(filter); }

    public InventoryTransaction firstDeposit(Predicate<ItemStack> filter, FailureCode fullCode) { return planner.firstDeposit(filter, fullCode); }

    public Ticket click(InventoryTransaction transaction, Lease lease, long nowMs, Consumer<String> confirmed) {
        return clicks.click(transaction, lease, nowMs, confirmed);
    }

    public ManualTicket manualClick(int slot, int button, ContainerInput action, Lease lease, long nowMs) {
        return manual.click(slot, button, action, lease, nowMs);
    }

    public void manualRead() { manual.read(); }

    public boolean screenOpen() {
        return screens.screenOpen();
    }

    public boolean close() {
        return screens.close();
    }

    public boolean release(Lease lease) {
        return cursor.release(lease);
    }

    public void suspend() {
        lifecycle.suspend();
    }

    public void resume() {
        lifecycle.resume();
    }

    public void stop() {
        lifecycle.stop();
    }

    public void advance() {
        lifecycle.advance();
    }

    public void worldLost() {
        lifecycle.worldLost();
    }

    public String alertStatus() {
        return status.alertStatus();
    }

    public String status() {
        return status.status();
    }

    @EventHandler
    private void inventory(InventoryEvent event) {
        packets.inventory(event);
    }

    @EventHandler
    private void slot(ContainerSlotUpdateEvent event) {
        packets.slot(event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    private void receive(PacketEvent.Receive event) {
        packets.receive(event);
    }

    @EventHandler
    private void send(PacketEvent.Send event) {
        packets.send(event);
    }

    public void retryOpen() {
        screens.retryOpen();
    }

    public boolean transactionPending() {
        return manual.transactionPending();
    }

    public boolean container() { return session.container(); }

    public boolean at(BlockPos pos) { return session.at(pos); }

    public boolean enderChest() { return session.enderChest(); }

    public List<ItemStack> containerContents() { return planner.containerContents(); }

    public boolean playerClaimable() {
        return screens.playerClaimable();
    }

    public boolean claimPlayer(Lease lease) {
        return screens.claimPlayer(lease);
    }

    public boolean claimManualScreen(Lease lease) {
        return manual.claimScreen(lease);
    }

    public InventoryTransaction playerSwap(int fromIndex, int hotbar) { return planner.playerSwap(fromIndex, hotbar); }

    public void stopManual(Lease lease) {
        lifecycle.stopManual(lease);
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

        Ticket(InventoryTransaction transaction, Lease lease, long startedMs, int revision, Consumer<String> confirmed) {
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
        boolean finished() { return stage == Stage.RELEASED || stage == Stage.QUARANTINED; }

        InventoryTransaction transaction() { return transaction; }
        Lease lease() { return lease; }
        int revision() { return revision; }
        Stage stage() { return stage; }
        ItemStack beforeAt(int slot) { return before.get(slot); }
        ItemStack receivedAt(int slot) { return received.get(slot); }
        StackValue cursor() { return cursor; }
        long revokeAt() { return revokeAt; }
        boolean emittedReturn() { return emittedReturn; }
        boolean partialStarted() { return partialStarted; }
        boolean partialReady() { return partialReady; }
        boolean partialReturning() { return partialReturning; }
        int partialMoved() { return partialMoved; }

        void snapshot(List<ItemStack> beforeStacks) {
            before = beforeStacks;
            received = new java.util.HashMap<>();
        }

        void receive(int slot, ItemStack stack) { received.put(slot, stack); }
        void clearReceived() { received.clear(); }
        void cursor(StackValue value) { cursor = value; }
        void beginReturn(long tick) {
            stage = Stage.RETURNING;
            revokeAt = tick;
        }
        void released() { stage = Stage.RELEASED; }
        void quarantined() { stage = Stage.QUARANTINED; }
        void confirmStage() { stage = Stage.CONFIRMED; }
        void confirmByServer() { serverConfirmed = true; }
        void announce(String message) { confirmed.accept(message); }
        void markReturnEmitted() { emittedReturn = true; }
        void partialProgress(int moved) {
            partialMoved = moved;
            partialReady = true;
        }
        void startPartialStep(boolean returning) {
            partialReady = false;
            partialStarted = true;
            partialReturning = returning;
        }
    }

    public static final class ManualTicket {
        private final int syncId;
        private final int revision;
        private final int slot;
        private final int button;
        private final ContainerInput action;
        private final long started;
        private final List<ItemStack> before;
        private final ItemStack beforeCursor;
        private final java.util.Map<Integer, ItemStack> received = new java.util.HashMap<>();
        private ItemStack cursor;
        private boolean confirmed;
        private boolean failed;
        ManualTicket(AbstractContainerMenu handler, int slot, int button, ContainerInput action, long now) {
            syncId = handler.containerId; revision = handler.getStateId(); this.slot = slot; this.button = button; this.action = action; started = now;
            before = handler.slots.stream().map(value -> value.getItem().copy()).toList(); beforeCursor = handler.getCarried().copy();
        }
        public boolean confirmed() { return confirmed; }
        public boolean failed() { return failed; }
        public boolean expired(long now) { return now - started >= 3000; }
        int syncId() { return syncId; }
        int revision() { return revision; }
        void fail() { failed = true; }
        void receive(int receivedSlot, ItemStack stack) { received.put(receivedSlot, stack); }
        void cursor(ItemStack stack) { cursor = stack; }
        void confirm(AbstractContainerMenu handler) {
            if (confirmed || failed) return;
            ItemStack source = received.get(slot);
            if (source == null) return;
            ItemStack original = before.get(slot);
            if (action == ContainerInput.SWAP) {
                var mc = net.minecraft.client.Minecraft.getInstance();
                Slot destination = handler.slots.stream().filter(value -> value.container == mc.player.getInventory() && value.getContainerSlot() == button).findFirst().orElse(null);
                confirmed = destination != null && received.containsKey(destination.index) && ItemStack.matches(source,
                    before.get(destination.index)) && ItemStack.matches(received.get(destination.index), original);
            } else if (action == ContainerInput.QUICK_MOVE) {
                int moved = original.getCount() - matchingCount(source, original);
                int gained = 0;
                for (Slot target : handler.slots) if (target.index != slot && received.containsKey(target.index)) gained += matchingCount(received.get(target.index),
                    original) - matchingCount(before.get(target.index), original);
                confirmed = moved > 0 && gained == moved;
            } else if (cursor != null) {
                if (beforeCursor.isEmpty()) {
                    int taken = button == 0 ? original.getCount() : (original.getCount() + 1) / 2;
                    confirmed = matchingCount(cursor, original) == taken && matchingCount(source, original) == original.getCount() - taken;
                } else if (original.isEmpty() || ItemStack.isSameItemSameComponents(original, beforeCursor)) {
                    int moved = matchingCount(source, beforeCursor) - matchingCount(original, beforeCursor);
                    confirmed = moved > 0 && matchingCount(cursor, beforeCursor) == beforeCursor.getCount() - moved;
                } else confirmed = ItemStack.matches(source, beforeCursor) && ItemStack.matches(cursor, original);
            }
        }
    }

    enum Stage { SENT, CONFIRMED, RETURNING, RELEASED, QUARANTINED }
}
