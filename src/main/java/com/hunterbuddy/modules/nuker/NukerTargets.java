package com.hunterbuddy.modules.nuker;

import com.hunterbuddy.modules.HMine;
import java.util.function.Predicate;
import meteordevelopment.meteorclient.MeteorClient;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class NukerTargets {
    private static final Direction[] SIDES = Direction.values();
    private final Minecraft mc = MeteorClient.mc;
    private final NukerSettings config;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    private final NukerPickSelection selection;

    public NukerTargets(NukerSettings config, NukerPickSelection selection) {
        this.config = config;
        this.selection = selection;
    }

    public BlockPos next(HMine mine, Predicate<BlockPos> unavailable) {
        View view = view(mine);
        Vec3 eye = view.eye;
        double range = view.range;
        int minX = Mth.floor(eye.x - range) - 1;
        int minY = Math.max(mc.level.getMinY(), Mth.floor(eye.y - range) - 1);
        int minZ = Mth.floor(eye.z - range) - 1;
        int maxX = Mth.floor(eye.x + range);
        int maxY = Math.min(mc.level.getMaxY(), Mth.floor(eye.y + range));
        int maxZ = Mth.floor(eye.z + range);
        BlockPos best = null;
        double bestDistance = 0;
        float bestSpeed = 0;
        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    cursor.set(x, y, z);
                    if (unavailable.test(cursor) || !eligible(mine, cursor, view)) continue;
                    BlockState state = mc.level.getBlockState(cursor);
                    float speed = mine.breakDelta(state, cursor);
                    if (Float.isNaN(speed) || speed <= 0) continue;
                    double distance = NukerRules.distanceSquared(eye.x, eye.y, eye.z, x, y, z);
                    if (best != null && !NukerRules.better(config.order.get(), distance, speed, bestDistance, bestSpeed)) continue;
                    if (config.visibleOnly.get() && !visible(cursor, state, eye, range)) continue;
                    best = cursor.immutable();
                    bestDistance = distance;
                    bestSpeed = speed;
                }
            }
        }
        return best;
    }

    public boolean accepts(HMine mine, BlockPos pos) {
        if (mc.player == null || mc.level == null) return false;
        View view = view(mine);
        return eligible(mine, pos, view)
            && (!config.visibleOnly.get() || visible(pos, mc.level.getBlockState(pos), view.eye, view.range));
    }

    private View view(HMine mine) {
        return new View(mc.player.getEyePosition(), mc.player.getBoundingBox(), mc.player.getBlockPosBelowThatAffectsMyMovement(),
            mc.player.getBlockY(), Math.min(config.range.get(), mine.miningRange()));
    }

    private boolean eligible(HMine mine, BlockPos pos, View view) {
        if (!NukerRules.shapeAllows(config.shape.get(), pos.getY(), view.feetY)) return false;
        if (NukerRules.distanceSquared(view.eye.x, view.eye.y, view.eye.z, pos.getX(), pos.getY(), pos.getZ()) > view.range * view.range) return false;
        if (!mc.level.hasChunkAt(pos)) return false;
        BlockState state = mc.level.getBlockState(pos);
        if (state.isAir() || state.getBlock() instanceof LiquidBlock || state.getDestroySpeed(mc.level, pos) < 0) return false;
        if (mine.excludedFromAutomation(state)) return false;
        if (!blockAllowed(state.getBlock())) return false;
        if (config.ignoreStandingBlock.get()) {
            AABB body = view.body;
            if (pos.equals(view.support)
                || NukerRules.supportsPlayer(pos.getX(), pos.getY(), pos.getZ(), Mth.floor(body.minY - 0.00001),
                    body.minX, body.maxX, body.minZ, body.maxZ)) return false;
        }
        if (!config.antiBreak.get()) return true;
        ItemStack tool = mine.miningTool(state);
        Tool component = tool.get(DataComponents.TOOL);
        if (component == null || component.damagePerBlock() == 0) return true;
        return NukerRules.toolSafe(tool.getMaxDamage(), tool.getDamageValue(), config.minimumDurability.get(),
            component.damagePerBlock() * mine.miningCapacity());
    }

    private boolean blockAllowed(Block block) {
        if (selection.active()) return selection.allows(block);
        return NukerRules.filterAllows(config.filter.get(), listedOrVariant(block));
    }

    private boolean listedOrVariant(Block block) {
        for (Block listed : config.blocks.get()) {
            if (NukerRules.sameBlockType(listed, block)) return true;
        }
        return false;
    }

    private boolean visible(BlockPos pos, BlockState state, Vec3 eye, double range) {
        VoxelShape shape = state.getShape(mc.level, pos);
        if (shape.isEmpty()) return false;
        AABB bounds = shape.bounds().move(pos);
        Vec3 center = bounds.getCenter();
        for (Direction side : SIDES) {
            double x = center.x + side.getStepX() * Math.max(0, bounds.getXsize() * 0.5 - 0.00001);
            double y = center.y + side.getStepY() * Math.max(0, bounds.getYsize() * 0.5 - 0.00001);
            double z = center.z + side.getStepZ() * Math.max(0, bounds.getZsize() * 0.5 - 0.00001);
            BlockHitResult hit = mc.level.clip(new ClipContext(eye, new Vec3(x, y, z),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
            if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos)
                && eye.distanceToSqr(hit.getLocation()) <= range * range) return true;
        }
        return false;
    }

    private record View(Vec3 eye, AABB body, BlockPos support, int feetY, double range) {
    }
}
