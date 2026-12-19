package com.hunterbuddy.modules.stash;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer;
import net.minecraft.world.level.ChunkPos;

public final class EntityCensus {
    private EntityCensus() {
    }

    public static boolean isNamedLiving(Entity entity) {
        return entity instanceof LivingEntity && entity.hasCustomName();
    }

    public static int minecartsInBlock(ClientLevel world, BlockPos position) {
        int count = 0;
        for (Entity entity : world.entitiesForRendering()) {
            if (entity instanceof AbstractMinecartContainer && entity.blockPosition().equals(position)) count++;
        }
        return count;
    }

    public static Map<BlockPos, Integer> minecartPiles(ClientLevel world) {
        Map<BlockPos, Integer> piles = new HashMap<>();
        for (Entity entity : world.entitiesForRendering()) {
            if (entity instanceof AbstractMinecartContainer) piles.merge(entity.blockPosition(), 1, Integer::sum);
        }
        return piles;
    }

    public static int namedInChunk(ClientLevel world, ChunkPos chunk) {
        int count = 0;
        for (Entity entity : world.entitiesForRendering()) {
            if (isNamedLiving(entity) && entity.chunkPosition().equals(chunk)) count++;
        }
        return count;
    }

    public static int framesInChunk(ClientLevel world, ChunkPos chunk, Predicate<ItemFrame> matching) {
        int count = 0;
        for (Entity entity : world.entitiesForRendering()) {
            if (entity instanceof ItemFrame frame && frame.chunkPosition().equals(chunk) && matching.test(frame)) {
                count++;
            }
        }
        return count;
    }

    public static int settledPearlsInChunk(ClientLevel world, ChunkPos chunk, Set<Integer> settled) {
        settled.removeIf(id -> world.getEntity(id) == null);
        int count = 0;
        for (int id : settled) {
            if (world.getEntity(id).chunkPosition().equals(chunk)) count++;
        }
        return count;
    }
}
