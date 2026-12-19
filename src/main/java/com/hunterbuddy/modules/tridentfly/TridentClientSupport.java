package com.hunterbuddy.modules.tridentfly;

import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

public final class TridentClientSupport {
    private static final TridentClientSupport INSTANCE = new TridentClientSupport();
    private final Minecraft mc = Minecraft.getInstance();
    private ClientLevel world;
    private BlockPos support;
    private BlockState preparedState;
    private BlockState previousState;
    private Vec3 origin;
    private Supplier<TridentFlightTrace> trace;
    private ClientboundPlayerPositionPacket pendingTeleport;
    private Vec3 teleportTarget;
    private int teleportId;
    private boolean mirrored;

    private TridentClientSupport() {
    }

    public static TridentClientSupport get() {
        return INSTANCE;
    }

    public void prepare(BlockPos pos, BlockState state, Supplier<TridentFlightTrace> trace) {
        clear("new_preparation");
        if (state == null || mc.level == null || mc.player == null) return;
        if (!mc.level.getBlockState(pos).isAir()) return;
        if (state.getCollisionShape(mc.level, pos, CollisionContext.of(mc.player)).isEmpty()) return;
        world = mc.level;
        support = pos.immutable();
        preparedState = state;
        previousState = world.getBlockState(support);
        origin = mc.player.position();
        this.trace = trace;
    }

    public void beforeTeleport(ClientboundPlayerPositionPacket packet) {
        if (!mc.isSameThread()) return;
        pendingTeleport = null;
        teleportTarget = null;
        if (!currentWorld() || mc.player == null || mc.player.isPassenger()) return;
        pendingTeleport = packet;
        teleportTarget = PositionMoveRotation.calculateAbsolute(PositionMoveRotation.of(mc.player), packet.change(), packet.relatives()).position();
    }

    public void afterTeleport(ClientboundPlayerPositionPacket packet) {
        if (!mc.isSameThread() || pendingTeleport != packet) return;
        Vec3 target = teleportTarget;
        pendingTeleport = null;
        teleportTarget = null;
        if (!currentWorld() || mc.player == null || mc.player.isPassenger() || mirrored) return;
        if (!mc.player.position().equals(target)) return;
        if (!world.getChunkSource().hasChunk(support.getX() >> 4, support.getZ() >> 4)) return;
        if (!world.getBlockState(support).isAir()) return;
        var shape = preparedState.getCollisionShape(world, support, CollisionContext.of(mc.player));
        if (shape.isEmpty() || target.y != support.getY() + shape.max(Direction.Axis.Y)) return;
        AABB box = mc.player.getBoundingBox();
        if (box.minY != target.y || outside(box)) return;
        previousState = world.getBlockState(support);
        teleportId = packet.id();
        mirrored = world.setBlock(support, preparedState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        if (mirrored) log("place", "setback_on_support");
    }

    public boolean withdrawIfSupporting(Runnable withdraw) {
        if (support == null) return false;
        if (!currentWorld() || mc.player == null) {
            clear("world_changed");
            return false;
        }
        if (!world.getChunkSource().hasChunk(support.getX() >> 4, support.getZ() >> 4)) {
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
        if (!mc.isSameThread() || !currentWorld() || !pos.equals(support)) return;
        if (mirrored && world.getBlockState(pos) != state) {
            world.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        remove("server_block_update", false);
        previousState = state;
    }

    public void serverChunk(int x, int z, boolean unloaded) {
        if (!mc.isSameThread() || !currentWorld()) return;
        if ((support.getX() >> 4) != x || (support.getZ() >> 4) != z) return;
        if (unloaded) {
            discard("chunk_unloaded", false);
            return;
        }
        remove("server_chunk_data", false);
        previousState = world.getBlockState(support);
    }

    public void serverDelta(ClientboundSectionBlocksUpdatePacket packet) {
        if (!mc.isSameThread() || !currentWorld()) return;
        packet.runUpdates(this::serverBlock);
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
        if (restore && world.getChunkSource().hasChunk(support.getX() >> 4, support.getZ() >> 4)
            && world.getBlockState(support) == preparedState) {
            world.setBlock(support, previousState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        log("remove", reason);
        mirrored = false;
    }

    private boolean currentWorld() {
        return support != null && world != null && world == mc.level;
    }

    private boolean outside(AABB box) {
        return box.maxX <= support.getX() || box.minX >= support.getX() + 1.0
            || box.maxZ <= support.getZ() || box.minZ >= support.getZ() + 1.0;
    }

    private void log(String action, String reason) {
        if (trace == null) return;
        TridentFlightTrace current = trace.get();
        if (current == null) return;
        Vec3 relative = Vec3.atLowerCornerOf(support).subtract(origin);
        current.safe(() -> current.emit("TF_CLIENT_SUPPORT", TridentFlightTrace.data(
            "action", action, "reason", reason, "teleportId", teleportId,
            "block", BuiltInRegistries.BLOCK.getKey(preparedState.getBlock()).toString(),
            "preparedState", preparedState.toString(), "coordinates", "relative_to_preparation",
            "cellX", relative.x, "cellY", relative.y, "cellZ", relative.z)));
    }
}
