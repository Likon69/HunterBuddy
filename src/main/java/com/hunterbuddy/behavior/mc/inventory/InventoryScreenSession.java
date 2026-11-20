package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.mc.runtime.WorldIdentity;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.function.LongSupplier;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ShulkerBoxScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.math.BlockPos;

final class InventoryScreenSession {
    private final WorldReader world;
    private final LongSupplier ticks;
    private ScreenHandler handler;
    private Screen screen;
    private BlockPos opened;
    private net.minecraft.block.Block requestedBlock;
    private volatile WorldIdentity identity;
    private BlockPos requested;
    private long requestedAt;

    InventoryScreenSession(WorldReader world, LongSupplier ticks) {
        this.world = world;
        this.ticks = ticks;
    }

    ScreenHandler handler() {
        return handler;
    }

    BlockPos opened() {
        return opened;
    }

    WorldIdentity identity() {
        return identity;
    }

    boolean requestPending() {
        return requested != null;
    }

    void beginRequest(BlockPos pos, net.minecraft.block.Block block) {
        identity = world.identity();
        requested = pos.toImmutable();
        requestedBlock = block;
        requestedAt = ticks.getAsLong();
    }

    void cancelRequest() {
        requested = null;
    }

    void resumeRequest(long suspendedAt) {
        if (requested != null && suspendedAt >= 0) requestedAt += ticks.getAsLong() - suspendedAt;
    }

    void expireRequest(long suspendedAt) {
        if (requested != null && (!world.available() || !identity.equals(world.identity()) || suspendedAt < 0 && ticks.getAsLong() - requestedAt >= 100)) requested = null;
    }

    boolean isOurs() {
        return world.available() && identity != null && identity.equals(world.identity()) && handler != null
            && world.client().player.currentScreenHandler == handler && world.client().currentScreen == screen;
    }

    boolean ready() {
        return isOurs() && (handler.syncId > 0 || handler == world.client().player.playerScreenHandler);
    }

    boolean container() {
        return ready() && (handler instanceof GenericContainerScreenHandler || handler instanceof ShulkerBoxScreenHandler);
    }

    boolean at(BlockPos pos) { return container() && pos.equals(opened); }

    boolean enderChest() {
        return container() && opened != null && world.loaded(opened) && world.state(opened).isOf(net.minecraft.block.Blocks.ENDER_CHEST);
    }

    void forgetScreen() {
        handler = null;
        opened = null;
        screen = null;
        requested = null;
    }

    void claim() {
        if (requested == null || !world.available() || world.legacyRegear() || !identity.equals(world.identity())) return;
        if (!world.loaded(requested) || world.state(requested).getBlock() != requestedBlock) return;
        ScreenHandler candidate = world.client().player.currentScreenHandler;
        if ((requestedBlock instanceof net.minecraft.block.ShulkerBoxBlock) != (candidate instanceof ShulkerBoxScreenHandler)) return;
        boolean claimableContainer = ((candidate instanceof GenericContainerScreenHandler || candidate instanceof ShulkerBoxScreenHandler)
            && candidate.syncId > 0 && world.client().currentScreen instanceof HandledScreen<?>);
        if (claimableContainer) {
            handler = candidate;
            screen = world.client().currentScreen;
            opened = requested;
            requested = null;
        }
    }

    void claimPlayerScreen() {
        handler = world.client().player.playerScreenHandler;
        screen = null;
        identity = world.identity();
        opened = null;
    }

    void claimManualScreen() {
        handler = world.client().player.currentScreenHandler;
        screen = world.client().currentScreen;
        identity = world.identity(); opened = null;
    }

    Slot playerSlot(int index) {
        return handler.slots.stream().filter(slot -> slot.inventory == world.client().player.getInventory() && slot.getIndex() == index).findFirst().orElseThrow();
    }
}
