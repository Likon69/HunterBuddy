package com.hunterbuddy.modules.tridentfly;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockChangedAckPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

public final class TridentSupportTrace {
    private final Minecraft mc;
    private final ClientLevel world;
    private final Vec3 origin;
    private final long started;
    private long nextPlacement;
    private volatile Placement placement;

    private static final class Placement {
        final long id;
        final long attempt;
        final BlockPos support;
        final BlockPos above;
        Integer blockSequence;
        Integer bucketSequence;
        Integer confirmedSequence;
        boolean blockConfirmed;
        boolean bucketConfirmed;
        volatile boolean complete;

        Placement(long id, long attempt, BlockPos support) {
            this.id = id;
            this.attempt = attempt;
            this.support = support.immutable();
            this.above = support.above();
        }
    }

    record Received(Placement placement, long nanos, BlockPos pos, BlockState state, Integer sequence) {}

    TridentSupportTrace(Minecraft mc, Vec3 origin, long started) {
        this.mc = mc;
        this.world = mc.level;
        this.origin = origin;
        this.started = started;
    }

    JsonObject prepare(BlockPos support, boolean realSupport, long attempt) {
        Placement next = new Placement(++nextPlacement, attempt, support);
        JsonObject result = identity(next);
        result.addProperty("beforeSendNs", System.nanoTime() - started);
        result.addProperty("realSupport", realSupport);
        result.add("supportBefore", snapshot(next.support));
        result.add("aboveBefore", snapshot(next.above));
        placement = next;
        return result;
    }

    JsonObject sequence(String role, int sequence) {
        Placement current = placement;
        if (current == null) return null;
        if (role.equals("block")) {
            current.blockSequence = sequence;
            return null;
        }
        if (!role.equals("bucket")) throw new IllegalArgumentException();
        current.bucketSequence = sequence;
        JsonObject result = identity(current);
        result.add("blockSequence", number(current.blockSequence));
        result.add("bucketSequence", number(current.bucketSequence));
        result.addProperty("observation", "allocated_request_sequence_after_send_call");
        return result;
    }

    void receive(Packet<?> packet, long nanos, Consumer<Received> sink) {
        Placement current = placement;
        if (current == null) return;
        if (packet instanceof ClientboundBlockUpdatePacket update) {
            capture(current, nanos, update.getPos(), update.getBlockState(), sink);
        } else if (packet instanceof ClientboundSectionBlocksUpdatePacket update) {
            update.runUpdates((pos, state) -> capture(current, nanos, pos, state, sink));
        } else if (packet instanceof ClientboundBlockChangedAckPacket ack && !current.complete) {
            sink.accept(new Received(current, nanos, null, null, ack.sequence()));
        }
    }

    private void capture(Placement current, long nanos, BlockPos pos, BlockState state, Consumer<Received> sink) {
        if (!pos.equals(current.support) && !pos.equals(current.above)) return;
        sink.accept(new Received(current, nanos, pos.immutable(), state, null));
    }

    void observe(Received event, BiConsumer<String, JsonObject> sink) {
        if (event.sequence != null) {
            acknowledge(event, sink);
            return;
        }
        JsonObject result = identity(event.placement);
        result.addProperty("receivedNs", event.nanos - started);
        result.add("cellRelative", relative(Vec3.atLowerCornerOf(event.pos)));
        result.addProperty("cellRole", event.pos.equals(event.placement.support) ? "support" : "above");
        result.add("announcedState", state(event.state));
        result.add("lastRelevantAcknowledgedSequence", number(event.placement.confirmedSequence));
        result.addProperty("blockUpdateCarriesSequence", false);
        sink.accept("TF_SUPPORT_BLOCK_UPDATE", result);
    }

    private void acknowledge(Received event, BiConsumer<String, JsonObject> sink) {
        Placement current = event.placement;
        boolean block = current.blockSequence != null && event.sequence >= current.blockSequence;
        boolean bucket = current.bucketSequence != null && event.sequence >= current.bucketSequence;
        if ((!block || current.blockConfirmed) && (!bucket || current.bucketConfirmed)) return;
        current.blockConfirmed |= block;
        current.bucketConfirmed |= bucket;
        current.confirmedSequence = event.sequence;
        current.complete = (current.blockSequence == null || current.blockConfirmed) && current.bucketConfirmed;
        JsonObject result = identity(current);
        result.addProperty("receivedNs", event.nanos - started);
        result.addProperty("confirmedUpToSequence", event.sequence);
        result.add("blockSequence", number(current.blockSequence));
        result.add("bucketSequence", number(current.bucketSequence));
        result.addProperty("blockSequenceCoveredByAck", current.blockConfirmed);
        result.addProperty("bucketSequenceCoveredByAck", current.bucketConfirmed);
        result.addProperty("meaning", "sequence_range_acknowledged_not_placement_accepted");
        sink.accept("TF_SUPPORT_ACK", result);
    }

    JsonObject setback(ClientboundPlayerPositionPacket packet) {
        JsonObject result = new JsonObject();
        result.add("teleportTargetFromPacket", target(packet));
        result.addProperty("clientStateSampleNs", System.nanoTime() - started);
        Placement current = placement;
        if (current == null) {
            result.add("trackedSupport", JsonNull.INSTANCE);
        } else {
            JsonObject support = identity(current);
            support.add("clientState", snapshot(current.support));
            result.add("trackedSupport", support);
        }
        if (mc.player != null && mc.level == world) {
            BlockPos feet = BlockPos.containing(mc.player.getX(), Math.nextDown(mc.player.getBoundingBox().minY), mc.player.getZ());
            result.add("clientImmediatelyBelowFeet", snapshot(feet));
        } else result.add("clientImmediatelyBelowFeet", JsonNull.INSTANCE);
        return result;
    }

    private JsonObject target(ClientboundPlayerPositionPacket packet) {
        Vec3 position = packet.change().position();
        boolean x = packet.relatives().contains(Relative.X);
        boolean y = packet.relatives().contains(Relative.Y);
        boolean z = packet.relatives().contains(Relative.Z);
        JsonArray components = array(x ? position.x : position.x - origin.x,
            y ? position.y : position.y - origin.y, z ? position.z : position.z - origin.z);
        JsonArray modes = new JsonArray();
        modes.add(x ? "offset_from_preteleport_position" : "session_relative_coordinate");
        modes.add(y ? "offset_from_preteleport_position" : "session_relative_coordinate");
        modes.add(z ? "offset_from_preteleport_position" : "session_relative_coordinate");
        JsonArray flags = new JsonArray();
        packet.relatives().stream().map(Enum::name).sorted().forEach(flags::add);
        JsonObject result = TridentFlightTrace.data("teleportId", packet.id(),
            "positionComponents", components, "positionAxisModes", modes, "relativeFlags", flags);
        result.add("sessionRelativeTarget", x || y || z ? JsonNull.INSTANCE : components.deepCopy());
        result.addProperty("resolution", x || y || z ? "relative_offsets_preserved_base_not_sampled" : "absolute_packet_position");
        return result;
    }

    private JsonObject snapshot(BlockPos pos) {
        JsonObject result = new JsonObject();
        result.add("cellRelative", relative(Vec3.atLowerCornerOf(pos)));
        if (world == null || mc.level != world || mc.player == null) {
            result.addProperty("available", false);
            return result;
        }
        boolean loaded = world.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
        result.addProperty("available", loaded);
        if (!loaded) return result;
        BlockState block = world.getBlockState(pos);
        result.add("state", state(block));
        var collision = block.getCollisionShape(world, pos, CollisionContext.of(mc.player));
        result.addProperty("collisionEmpty", collision.isEmpty());
        JsonArray boxes = new JsonArray();
        for (var box : collision.toAabbs()) {
            boxes.add(array(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ));
        }
        result.add("collisionBoxesLocalToCell", boxes);
        return result;
    }

    private JsonObject state(BlockState state) {
        var fluid = state.getFluidState();
        return TridentFlightTrace.data("block", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(),
            "blockState", state.toString(), "fluid", BuiltInRegistries.FLUID.getKey(fluid.getType()).toString(),
            "fluidState", fluid.toString(), "fluidEmpty", fluid.isEmpty());
    }

    private JsonObject identity(Placement current) {
        return TridentFlightTrace.data("placementId", current.id, "supportAttempt", current.attempt,
            "supportCellRelative", relative(Vec3.atLowerCornerOf(current.support)), "aboveCellRelative", relative(Vec3.atLowerCornerOf(current.above)));
    }

    private JsonArray relative(Vec3 position) {
        return array(position.x - origin.x, position.y - origin.y, position.z - origin.z);
    }

    private static JsonElement number(Integer value) {
        return value == null ? JsonNull.INSTANCE : new com.google.gson.JsonPrimitive(value);
    }

    private static JsonArray array(double... values) {
        JsonArray result = new JsonArray();
        for (double value : values) {
            if (Double.isFinite(value)) result.add(value);
            else result.add(JsonNull.INSTANCE);
        }
        return result;
    }
}
