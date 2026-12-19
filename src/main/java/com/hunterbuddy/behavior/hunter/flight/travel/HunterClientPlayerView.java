package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailChunks;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public final class HunterClientPlayerView implements HunterPlayerView {
    private final WorldReader world;

    public HunterClientPlayerView(WorldReader world) { this.world = Objects.requireNonNull(world); }

    @Override
    public boolean present() { return world.client().player != null; }

    @Override
    public float yaw() { return world.client().player.getYRot(); }

    @Override
    public double x() { return world.client().player.getX(); }

    @Override
    public double z() { return world.client().player.getZ(); }

    @Override
    public BlockPos feet() { return world.feet(); }

    @Override
    public int viewDistance() { return world.client().options.getEffectiveRenderDistance(); }

    @Override
    public String dimensionKey() { return world.identity().dimensionKey(); }

    @Override
    public boolean loadedRadiusOne() { return world.loadedRadiusOne(); }

    @Override
    public boolean underCeiling() { return world.available() && HunterDimension.hasCeiling(world); }

    @Override
    public HunterGroundBelow.Floor floorBelow(BlockPos feet) { return HunterGroundBelow.scan(world, feet); }

    @Override
    public boolean loaded(BlockPos point) { return world.loaded(point); }

    @Override
    public boolean paletteChunksEnabled() { return HunterTrailChunks.enabled(); }

    @Override
    public int obsidian() { return world.count(Items.OBSIDIAN); }

    @Override
    public int usableFlintAndSteel() { return world.countMatching(stack -> stack.is(Items.FLINT_AND_STEEL) && !stack.nextDamageWillBreak()); }

    @Override
    public long nowMs() { return System.nanoTime() / 1_000_000; }

    @Override
    public long epochMs() { return System.currentTimeMillis(); }

    @Override
    public int obsidianPickaxes() {
        return world.countMatching(stack -> {
            return stack.is(ItemTags.PICKAXES) && stack.getMaxDamage() - stack.getDamageValue() > 10 && stack.isCorrectToolForDrops(Blocks.OBSIDIAN.defaultBlockState());
        });
    }
}
