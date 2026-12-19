package com.hunterbuddy.modules.mine;

import java.util.function.Predicate;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.systems.friends.Friends;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class EnemyBlocks {
    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};

    private EnemyBlocks() {
    }

    private static Minecraft mc() {
        return MeteorClient.mc;
    }

    public static Player closestEnemy(double range) {
        Minecraft mc = mc();
        if (mc.player == null || mc.level == null) {
            return null;
        }

        Player best = null;
        double bestDist = range * range;

        for (Player p : mc.level.players()) {
            if (p == mc.player || p.isSpectator() || !p.isAlive() || Friends.get().isFriend(p)) {
                continue;
            }

            double d = mc.player.distanceToSqr(p);
            if (d < bestDist) {
                bestDist = d;
                best = p;
            }
        }

        return best;
    }

    public static boolean resistant(BlockState s) {
        Block b = s.getBlock();
        if (b == Blocks.BEDROCK || b == Blocks.REINFORCED_DEEPSLATE || b == Blocks.BARRIER || b == Blocks.COMMAND_BLOCK || b == Blocks.STRUCTURE_BLOCK) {
            return false;
        }

        return b == Blocks.OBSIDIAN || b == Blocks.CRYING_OBSIDIAN || b == Blocks.ENDER_CHEST || b == Blocks.ANCIENT_DEBRIS || b == Blocks.RESPAWN_ANCHOR;
    }

    public static boolean ownSurround(BlockPos pos) {
        BlockPos me = mc().player.blockPosition();
        return pos.equals(me.north()) || pos.equals(me.south()) || pos.equals(me.east()) || pos.equals(me.west()) || pos.equals(me.above()) || pos.equals(me.above(2));
    }

    public static BlockPos enemyBlock(Player enemy, double range, boolean head, Predicate<BlockPos> busy) {
        double limit = range * range;
        BlockPos feet = enemy.blockPosition();

        if (usable(feet, limit, busy)) {
            return feet;
        }

        BlockPos best = null;
        double bestDist = limit;
        for (Direction d : SIDES) {
            BlockPos c = feet.relative(d);
            if (!usable(c, limit, busy)) {
                continue;
            }

            double dist = distSq(c);
            if (dist < bestDist) {
                bestDist = dist;
                best = c;
            }
        }

        if (best != null) {
            return best;
        }

        if (head) {
            BlockPos top = feet.above(2);
            if (usable(top, limit, busy)) {
                return top;
            }
        }

        return null;
    }

    public static BlockPos crawlBlock(double range) {
        Minecraft mc = mc();
        BlockPos above = mc.player.blockPosition().above();
        BlockState s = mc.level.getBlockState(above);
        if (s.isAir() || s.getDestroySpeed(mc.level, above) == -1.0F) {
            return null;
        }

        Block b = s.getBlock();
        if (b == Blocks.BEDROCK || b == Blocks.REINFORCED_DEEPSLATE || b == Blocks.BARRIER) {
            return null;
        }

        return distSq(above) <= range * range ? above : null;
    }

    public static Direction facing(BlockPos pos) {
        Vec3 diff = mc().player.getEyePosition().subtract(Vec3.atCenterOf(pos)).normalize();
        Direction best = Direction.UP;
        double bestDot = -1.0;

        for (Direction d : Direction.values()) {
            double dot = diff.dot(Vec3.atLowerCornerOf(d.getUnitVec3i()));
            if (dot > bestDot) {
                bestDot = dot;
                best = d;
            }
        }

        return best;
    }

    public static float[] aimAt(Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        double yaw = Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0;
        double pitch = Math.toDegrees(-Math.atan2(d.y, Math.hypot(d.x, d.z)));
        return new float[] {Mth.wrapDegrees((float) yaw), Mth.wrapDegrees((float) pitch)};
    }

    private static double distSq(BlockPos pos) {
        return mc().player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos));
    }

    private static boolean breakable(BlockPos pos) {
        BlockState s = mc().level.getBlockState(pos);
        return !s.isAir() && s.getDestroySpeed(mc().level, pos) != -1.0F;
    }

    private static boolean usable(BlockPos pos, double limit, Predicate<BlockPos> busy) {
        return breakable(pos)
            && distSq(pos) <= limit
            && !busy.test(pos)
            && resistant(mc().level.getBlockState(pos))
            && !ownSurround(pos);
    }
}
