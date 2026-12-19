package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.mc.runtime.WorldIdentity;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.function.LongSupplier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;

final class InventoryScreenSession {
    private final WorldReader world;
    private final LongSupplier ticks;
    private AbstractContainerMenu handler;
    private Screen screen;
    private BlockPos opened;
    private net.minecraft.world.level.block.Block requestedBlock;
    private volatile WorldIdentity identity;
    private BlockPos requested;
    private long requestedAt;

    InventoryScreenSession(WorldReader world, LongSupplier ticks) {
        this.world = world;
        this.ticks = ticks;
    }

    AbstractContainerMenu handler() {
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

    void beginRequest(BlockPos pos, net.minecraft.world.level.block.Block block) {
        identity = world.identity();
        requested = pos.immutable();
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
            && world.client().player.containerMenu == handler && world.client().gui.screen() == screen;
    }

    boolean ready() {
        return isOurs() && (handler.containerId > 0 || handler == world.client().player.inventoryMenu);
    }

    boolean container() {
        return ready() && (handler instanceof ChestMenu || handler instanceof ShulkerBoxMenu);
    }

    boolean at(BlockPos pos) { return container() && pos.equals(opened); }

    boolean enderChest() {
        return container() && opened != null && world.loaded(opened) && world.state(opened).is(net.minecraft.world.level.block.Blocks.ENDER_CHEST);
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
        AbstractContainerMenu candidate = world.client().player.containerMenu;
        if ((requestedBlock instanceof net.minecraft.world.level.block.ShulkerBoxBlock) != (candidate instanceof ShulkerBoxMenu)) return;
        boolean claimableContainer = ((candidate instanceof ChestMenu || candidate instanceof ShulkerBoxMenu)
            && candidate.containerId > 0 && world.client().gui.screen() instanceof AbstractContainerScreen<?>);
        if (claimableContainer) {
            handler = candidate;
            screen = world.client().gui.screen();
            opened = requested;
            requested = null;
        }
    }

    void claimPlayerScreen() {
        handler = world.client().player.inventoryMenu;
        screen = null;
        identity = world.identity();
        opened = null;
    }

    void claimManualScreen() {
        handler = world.client().player.containerMenu;
        screen = world.client().gui.screen();
        identity = world.identity(); opened = null;
    }

    Slot playerSlot(int index) {
        return handler.slots.stream().filter(slot -> slot.container == world.client().player.getInventory() && slot.getContainerSlot() == index).findFirst().orElseThrow();
    }
}
