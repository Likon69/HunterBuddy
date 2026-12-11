package com.hunterbuddy.modules.tridentfly;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EntityPosition;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDeltaUpdateS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import java.util.function.Supplier;

public final class TridentClientSupport {
    private static final TridentClientSupport INSTANCE = new TridentClientSupport();
    private final MinecraftClient mc = MinecraftClient.getInstance();
    private ClientWorld world;
    private BlockPos support;
    private BlockState preparedState;
    private BlockState previousState;
    private Vec3d origin;
    private Supplier<TridentFlightTrace> trace;
    private PlayerPositionLookS2CPacket pendingTeleport;
    private Vec3d teleportTarget;
    private int teleportId;
    private boolean mirrored;

    private TridentClientSupport() {
    }

    public static TridentClientSupport get() {
        return INSTANCE;
    }

    public void prepare(BlockPos pos, BlockState state, Supplier<TridentFlightTrace> trace) {
        clear("new_preparation");
        if (state == null || mc.world == null || mc.player == null) return;
        if (!mc.world.getBlockState(pos).isAir()) return;
        if (state.getCollisionShape(mc.world, pos, ShapeContext.of(mc.player)).isEmpty()) return;
        world = mc.world;
        support = pos.toImmutable();
        preparedState = state;
        previousState = world.getBlockState(support);
        origin = mc.player.getEntityPos();
        this.trace = trace;
    }

    public void beforeTeleport(PlayerPositionLookS2CPacket packet) {
        if (!mc.isOnThread()) return;
        pendingTeleport = null;
        teleportTarget = null;
        if (!currentWorld() || mc.player == null || mc.player.hasVehicle()) return;
        pendingTeleport = packet;
        teleportTarget = EntityPosition.apply(EntityPosition.fromEntity(mc.player), packet.change(), packet.relatives()).position();
    }

    public void afterTeleport(PlayerPositionLookS2CPacket packet) {
        if (!mc.isOnThread() || pendingTeleport != packet) return;
        Vec3d target = teleportTarget;
        pendingTeleport = null;
        teleportTarget = null;
        if (!currentWorld() || mc.player == null || mc.player.hasVehicle() || mirrored) return;
        if (!mc.player.getEntityPos().equals(target)) return;
        if (!world.getChunkManager().isChunkLoaded(support.getX() >> 4, support.getZ() >> 4)) return;
        if (!world.getBlockState(support).isAir()) return;
        var shape = preparedState.getCollisionShape(world, support, ShapeContext.of(mc.player));
        if (shape.isEmpty() || target.y != support.getY() + shape.getMax(Direction.Axis.Y)) return;
        Box box = mc.player.getBoundingBox();
        if (box.minY != target.y || outside(box)) return;
        previousState = world.getBlockState(support);
        teleportId = packet.teleportId();
        mirrored = world.setBlockState(support, preparedState, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
        if (mirrored) log("place", "setback_on_support");
    }

    public boolean withdrawIfSupporting(Runnable withdraw) {
        if (support == null) return false;
        if (!currentWorld() || mc.player == null) {
            clear("world_changed");
            return false;
        }
        if (!world.getChunkManager().isChunkLoaded(support.getX() >> 4, support.getZ() >> 4)) {
            discard("chunk_unloaded", false);
            return false;
        }
        if (!mirrored) return false;
        if (world.getBlockState(support) != preparedState) {
            remove("client_state_changed", false);
            previousState = world.getBlockState(support);
            return false;
        }
        if (outside(mc.player.getBoundingBox())) {
            remove("left_column", true);
            return false;
        }
        withdraw.run();
        return true;
    }

    public void serverBlock(BlockPos pos, BlockState state) {
        if (!mc.isOnThread() || !currentWorld() || !pos.equals(support)) return;
        if (mirrored && world.getBlockState(pos) != state) {
            world.setBlockState(pos, state, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
        }
        remove("server_block_update", false);
        previousState = state;
    }

    public void serverChunk(int x, int z, boolean unloaded) {
        if (!mc.isOnThread() || !currentWorld()) return;
        if ((support.getX() >> 4) != x || (support.getZ() >> 4) != z) return;
        if (unloaded) {
            discard("chunk_unloaded", false);
            return;
        }
        remove("server_chunk_data", false);
        previousState = world.getBlockState(support);
    }

    public void serverDelta(ChunkDeltaUpdateS2CPacket packet) {
        if (!mc.isOnThread() || !currentWorld()) return;
        packet.visitUpdates(this::serverBlock);
    }

    public void clear(String reason) {
        discard(reason, true);
    }

    private void discard(String reason, boolean restore) {
        remove(reason, restore);
        support = null;
        preparedState = null;
        previousState = null;
        pendingTeleport = null;
        teleportTarget = null;
        world = null;
        origin = null;
        trace = null;
    }

    private void remove(String reason, boolean restore) {
        if (!mirrored) return;
        if (restore && world.getChunkManager().isChunkLoaded(support.getX() >> 4, support.getZ() >> 4)
            && world.getBlockState(support) == preparedState) {
            world.setBlockState(support, previousState, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
        }
        log("remove", reason);
        mirrored = false;
    }

    private boolean currentWorld() {
        return support != null && world != null && world == mc.world;
    }

    private boolean outside(Box box) {
        return box.maxX <= support.getX() || box.minX >= support.getX() + 1.0
            || box.maxZ <= support.getZ() || box.minZ >= support.getZ() + 1.0;
    }

    private void log(String action, String reason) {
        if (trace == null) return;
        TridentFlightTrace current = trace.get();
        if (current == null) return;
        Vec3d relative = Vec3d.of(support).subtract(origin);
        current.safe(() -> current.emit("TF_CLIENT_SUPPORT", TridentFlightTrace.data(
            "action", action, "reason", reason, "teleportId", teleportId,
            "block", Registries.BLOCK.getId(preparedState.getBlock()).toString(),
            "preparedState", preparedState.toString(), "coordinates", "relative_to_preparation",
            "cellX", relative.x, "cellY", relative.y, "cellZ", relative.z)));
    }
}
