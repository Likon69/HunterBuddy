package com.hunterbuddy.modules.vanityesp;

import com.hunterbuddy.modules.regear.util.MapUtil;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import meteordevelopment.meteorclient.events.entity.player.InteractBlockEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

final class TreasureFeature implements VanityFeature {
    private static final int MAX_ANNOUNCED = 100;
    private static final double SHOW_DISTANCE = 64.0;
    private static final String WAYPOINT_NAME = "Buried Treasure";
    private static final String WAYPOINT_INITIALS = "✖";
    private static final Set<Block> BURIAL_BLOCKS = Set.of(Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.GRASS_BLOCK,
        Blocks.MYCELIUM, Blocks.SAND, Blocks.RED_SAND, Blocks.GRAVEL, Blocks.CLAY);

    private final Minecraft mc = Minecraft.getInstance();
    private final VanityOptions options;
    private final AlertDispatcher alerts;
    private final List<BlockPos> announced = new ArrayList<>();
    private final Set<BlockPos> looted = new HashSet<>();

    TreasureFeature(VanityOptions options) {
        this.options = options;
        this.alerts = new AlertDispatcher(options.treasureAlerts);
    }

    @Override
    public void activate() {
        if (!options.buriedTreasure.get() || mc.level == null || mc.player == null) return;
        int view = mc.options.renderDistance().get();
        ChunkPos centre = mc.player.chunkPosition();
        for (int x = centre.x() - view; x < centre.x() + view; x++) {
            for (int z = centre.z() - view; z < centre.z() + view; z++) {
                chunkData(mc.level.getChunkSource().getChunkNow(x, z));
            }
        }
    }

    @Override
    public void deactivate() {
        announced.clear();
        looted.clear();
    }

    @Override
    public void chunkData(LevelChunk chunk) {
        if (!options.buriedTreasure.get() || chunk == null) return;
        for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
            if (blockEntity instanceof ChestBlockEntity && isNewBuriedChest(blockEntity.getBlockPos())) {
                announce(blockEntity.getBlockPos());
            }
        }
    }

    private boolean isNewBuriedChest(BlockPos pos) {
        return !announced.contains(pos) && BURIAL_BLOCKS.contains(mc.level.getBlockState(pos.above()).getBlock());
    }

    private void announce(BlockPos pos) {
        alerts.waypoint(pos, WAYPOINT_NAME, WAYPOINT_INITIALS, MapUtil.WpColor.Dark_Red);
        alerts.sound(SoundEvents.CHEST_OPEN, 1.0f);
        alerts.chat(ChatFormatting.GREEN + "Found " + ChatFormatting.GOLD + "buried treasure" + ChatFormatting.GRAY, pos);
        announced.add(pos);
        if (announced.size() > MAX_ANNOUNCED) {
            announced.remove(0);
        }
    }

    @Override
    public void interact(InteractBlockEvent event) {
        if (!options.buriedTreasure.get() || mc.level == null) return;
        BlockPos clicked = event.result.getBlockPos();
        if (!announced.contains(clicked) || !(mc.level.getBlockState(clicked).getBlock() instanceof ChestBlock)) return;
        looted.add(clicked);
        alerts.removeWaypoint(clicked);
    }

    @Override
    public void render(Render3DEvent event) {
        if (!options.buriedTreasure.get() || !options.treasureStyle.drawsShapes() || mc.player == null) return;
        Vec3 player = mc.player.position();
        for (BlockPos pos : announced) {
            if (!looted.contains(pos) && pos.closerToCenterThan(player, SHOW_DISTANCE)) {
                Outline.block(event, pos, options.treasureStyle);
                Outline.tracer(event, Vec3.atCenterOf(pos), options.treasureStyle);
            }
        }
    }
}
