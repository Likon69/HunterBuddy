package com.hunterbuddy.modules.stash;

import meteordevelopment.meteorclient.MeteorClient;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer;
import net.minecraft.world.level.ChunkPos;
import java.util.Map;

public final class EntityWatch {
    private static final int SWEEP_INTERVAL_TICKS = 20;

    private final StashDetectionSettings detection;
    private final StashThresholdSettings thresholds;
    private final EntityDetections detections;
    private final PendingEntities pending;
    private int sweepCountdown;

    public EntityWatch(
        StashDetectionSettings detection,
        StashThresholdSettings thresholds,
        EntityDetections detections,
        PendingEntities pending
    ) {
        this.detection = detection;
        this.thresholds = thresholds;
        this.detections = detections;
        this.pending = pending;
    }

    public void clear() {
        pending.clear();
    }

    public void onEntityAdded(Entity entity) {
        ClientLevel world = MeteorClient.mc.level;
        if (MeteorClient.mc.player == null || world == null) return;
        if (entity instanceof ThrownEnderpearl && detection.detects(StashType.ENDER_PEARL)) {
            pending.queuePearl(entity);
        } else if (entity instanceof AbstractMinecartContainer && detection.detects(StashType.STACKED_MINECART)) {
            recordMinecartStack(world, entity);
        } else if (EntityCensus.isNamedLiving(entity) && detection.detects(StashType.NAMED_ENTITY)) {
            detections.record(entity.chunkPosition(), StashType.NAMED_ENTITY,
                EntityCensus.namedInChunk(world, entity.chunkPosition()));
        } else if (entity instanceof ItemFrame frame && detectsFrames()) {
            pending.queueFrame(frame);
        }
    }

    public void tickPending() {
        ClientLevel world = MeteorClient.mc.level;
        if (world == null) return;
        for (PendingEntities.Detection ready : pending.advance(world)) {
            detections.record(ready.chunk(), ready.type(), ready.count());
        }
    }

    public void tickSweep() {
        if (sweepCountdown > 0) {
            sweepCountdown--;
            return;
        }
        sweepCountdown = SWEEP_INTERVAL_TICKS;
        sweepMinecartPiles();
    }

    private boolean detectsFrames() {
        return detection.detects(StashType.MAP_ITEM_FRAME) || detection.detects(StashType.ITEM_FRAME);
    }

    private void recordMinecartStack(ClientLevel world, Entity cart) {
        int depth = EntityCensus.minecartsInBlock(world, cart.blockPosition());
        if (depth < thresholds.minimum(StashType.STACKED_MINECART)) return;
        detections.record(cart.chunkPosition(), StashType.STACKED_MINECART, depth);
    }

    private void sweepMinecartPiles() {
        ClientLevel world = MeteorClient.mc.level;
        if (!detection.detects(StashType.STACKED_MINECART) || world == null || MeteorClient.mc.player == null) return;
        int minimum = thresholds.minimum(StashType.STACKED_MINECART);
        for (Map.Entry<BlockPos, Integer> pile : EntityCensus.minecartPiles(world).entrySet()) {
            if (pile.getValue() >= minimum) {
                detections.record(ChunkPos.containing(pile.getKey()), StashType.STACKED_MINECART, pile.getValue());
            }
        }
    }
}
