package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.Lease;
import com.hunterbuddy.behavior.resource.Resource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;

final class InventoryScreens {
    private final WorldReader world;
    private final InventoryScreenSession session;
    private final InventoryQuarantine quarantine;
    private final InventoryTickets tickets;
    private final InventoryManual manual;
    private final InventoryEmitter emitter;

    InventoryScreens(WorldReader world, InventoryScreenSession session, InventoryQuarantine quarantine, InventoryTickets tickets, InventoryManual manual,
                     InventoryEmitter emitter) {
        this.world = world;
        this.session = session;
        this.quarantine = quarantine;
        this.tickets = tickets;
        this.manual = manual;
        this.emitter = emitter;
    }

    boolean open(BlockPos pos, Lease lease) {
        InventoryLeases.require(lease, Resource.SCREEN);
        InventoryLeases.require(lease, Resource.INTERACT);
        InventoryLeases.require(lease, Resource.LOOK);
        manual.lease(lease);
        if (session.isOurs() && session.container()) return pos.equals(session.opened());
        if (session.isOurs() && !manual.transactionPending()) session.forgetScreen();
        if (quarantine.cause() != null || !world.available() || world.client().gui.screen() != null || !world.loaded(pos)) return false;
        if (session.requestPending()) return false;
        net.minecraft.world.level.block.Block block = world.state(pos).getBlock();
        if (!(block instanceof net.minecraft.world.level.block.ChestBlock) && !(block instanceof net.minecraft.world.level.block.ShulkerBoxBlock)
            && block != net.minecraft.world.level.block.Blocks.ENDER_CHEST) return false;
        if (!(world.client().hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(pos)
            || world.client().player.getEyePosition().distanceToSqr(hit.getLocation()) > 4.5 * 4.5) return false;
        session.beginRequest(pos, block);
        emitter.markOwn();
        try {
            world.client().gameMode.useItemOn(world.client().player, InteractionHand.MAIN_HAND, hit);
        } finally {
            emitter.markNone();
        }
        return true;
    }

    boolean screenOpen() {
        return world.available() && world.client().gui.screen() != null;
    }

    boolean close() {
        if (!session.isOurs()) return false;
        if (manual.current() != null && !manual.current().confirmed() && !manual.current().failed()) return false;
        if (quarantine.cause() != null || !session.handler().getCarried().isEmpty() || tickets.current() != null && !tickets.current().finished()) return false;
        if (session.handler() != world.client().player.inventoryMenu) world.client().player.closeContainer();
        session.forgetScreen();
        return true;
    }

    void retryOpen() {
        if (tickets.current() != null && !tickets.current().finished()) throw new IllegalStateException("cannot replay a pending transaction");
        session.forgetScreen();
    }

    boolean playerClaimable() {
        return world.available() && quarantine.cause() == null && world.client().gui.screen() == null
            && world.client().player.containerMenu == world.client().player.inventoryMenu;
    }

    boolean claimPlayer(Lease lease) {
        InventoryLeases.require(lease, Resource.INVENTORY);
        if (!playerClaimable()) return false;
        manual.lease(lease);
        session.claimPlayerScreen();
        return true;
    }
}
