package com.hunterbuddy.modules.tridentfly;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.hunterbuddy.HunterBuddyAddon;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.packet.c2s.play.*;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import java.io.InputStream;
import java.util.IdentityHashMap;
import java.util.Properties;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicLong;

public final class TridentFlightTrace {
    private final Minecraft mc = Minecraft.getInstance();
    private final ArrayBlockingQueue<Observation> events = new ArrayBlockingQueue<>(2048);
    private final IdentityHashMap<Packet<?>, Context> releases = new IdentityHashMap<>();
    private final AtomicLong dropped = new AtomicLong();
    private final StringBuilder packets = new StringBuilder();
    private volatile Context context = new Context(0, 0, 0);
    private volatile int sentSlot = -1;
    private TridentFlightMeasurements measurements;
    private volatile TridentSupportTrace support;
    private JsonObject pendingTakeoff;
    private Object world;
    private long session;
    private long started;
    private long attempt;
    private long nextAttempt;
    private long releaseCount;
    private long lostEvents;
    private long takeoffAttemptsWithoutAction;
    private int tick;
    private float sentYaw = Float.NaN;
    private float sentPitch = Float.NaN;
    private double columnRelativeY;
    private String phase = "idle";
    private String counterPhase = "activation";
    private String configuration = "";
    private boolean prepared;
    private boolean postExpected;
    private boolean baritoneDriving;
    private volatile boolean failed;
    private boolean truncated;
    private record Context(long session, int tick, long attempt) {}
    private record Observation(Context context, Packet<?> packet, long nanos, String kind, Object value) {}

    public void start(int tick, int limit, int delay, int fillers, int hold, boolean baritone, boolean trick) {
        end("restart");
        failed = false;
        this.tick = tick;
        safe(() -> {
            if (ensure()) configure(limit, delay, fillers, hold, baritone, trick);
        });
    }

    public void pre(int tick, boolean prepared, boolean deferred, boolean baritoneDriving,
                    int limit, int delay, int fillers, int hold, boolean baritone, boolean trick) {
        safe(() -> {
            this.tick = tick;
            if (!ensure()) return;
            drain();
            configure(limit, delay, fillers, hold, baritone, trick);
            this.prepared = prepared;
            this.baritoneDriving = baritoneDriving;
            measurements.drivingTick(tick, baritoneDriving);
            counterPhase = "pre";
            phase = deferred ? "after_baritone_planning" : "manual_pre";
            publish();
        });
    }

    public void plan(int tick, float yaw, float pitch, boolean baritoneDriving) {
        safe(() -> {
            this.tick = tick;
            if (!ensure()) return;
            attempt = ++nextAttempt;
            prepared = false;
            this.baritoneDriving = baritoneDriving;
            resetPackets();
            phase = "planned";
            publish();
            emit("TF_DECISION", data("stage", phase, "yaw", yaw, "pitch", pitch,
                "columnRelativeY", columnRelativeY, "baritoneDriving", baritoneDriving));
        });
    }

    public void skip(String reason) {
        safe(() -> {
            if (ensure()) measurements.refusal(tick, counterPhase, reason);
        });
    }

    public void column(double y) {
        safe(() -> {
            if (!ensure()) return;
            phase = "column_check";
            columnRelativeY = measurements.relativeY(y);
            publish();
        });
    }

    public void supportRefused(TridentSupportEscape.Result result) {
        safe(() -> {
            if (!ensure()) return;
            measurements.refusal(tick, "post", "support_exit_blocked");
            if (result.logRefusal()) emit("TF_SUPPORT_REFUSED", data("reason", "support_exit_blocked",
                "horizontalKmh", result.horizontalKmh(), "projectedTicks", result.projectedTicks()));
        });
    }

    public void supportStart(BlockPos pos, boolean realSupport) {
        safe(() -> {
            if (!ensure()) return;
            drain();
            emit("TF_SUPPORT_PREPARE", support.prepare(pos, realSupport, attempt));
        });
    }

    public void supportSequence(String role, int sequence) {
        safe(() -> {
            if (ensure()) emit("TF_SUPPORT_SEQUENCES", support.sequence(role, sequence));
        });
    }

    public void release(int slot, float yaw, float pitch, boolean baritoneDriving) {
        safe(() -> {
            if (!ensure()) return;
            drain();
            long now = System.nanoTime();
            emit("TF_PUSH_RESULT", measurements.finish("next_release", now));
            if (attempt == 0) attempt = ++nextAttempt;
            this.baritoneDriving = baritoneDriving;
            measurements.begin(attempt, tick, now, prepared, baritoneDriving);
            if (lostEvents > 0) measurements.confound("observation_loss_in_session");
            resetPackets();
            phase = "release";
            publish();
            emit("TF_PUSH", data("stage", "before_local_impulse", "slot", slot, "yaw", yaw, "pitch", pitch,
                "localVelocity", vector(mc.player.getDeltaMovement()), "baritoneDriving", baritoneDriving,
                "acceptance", "not_evaluated"));
        });
    }

    public void impulse(float strength) {
        safe(() -> {
            if (!ensure()) return;
            drain();
            emit("TF_PUSH", data("stage", "after_local_impulse", "strength", strength,
                "localVelocity", vector(mc.player.getDeltaMovement()), "packetsObservedSoFar", packets.toString(),
                "packetListTruncated", truncated, "baritoneDriving", baritoneDriving, "acceptance", "not_evaluated"));
            phase = "released";
            publish();
        });
    }

    public void postBegin(int tick, boolean committingBurst) {
        safe(() -> {
            this.tick = tick;
            if (!ensure()) return;
            counterPhase = "post";
            postExpected = committingBurst;
            phase = "post_begin";
            publish();
        });
    }

    public void post(int tick, boolean prepared, boolean setback) {
        safe(() -> {
            this.tick = tick;
            if (!ensure()) return;
            drain();
            finishTakeoff();
            if (postExpected && !prepared) measurements.refusal(tick, "post", "post_rejected");
            if (prepared && !this.prepared) emit("TF_BURST", data("packetsObservedSoFar", packets.toString(),
                "packetListTruncated", truncated, "columnRelativeY", columnRelativeY, "baritoneDriving", baritoneDriving));
            this.prepared = prepared;
            if (setback) measurements.confound("setback_pending");
            emit("TF_PUSH_RESULT", measurements.sample(tick, System.nanoTime(), mc.player.position(),
                mc.player.isFallFlying(), mc.player.horizontalCollision, mc.player.verticalCollision, sentYaw, sentPitch));
            postExpected = false;
            phase = "post";
            publish();
        });
    }

    public void takeoffAttempt(int tick) {
        safe(() -> {
            this.tick = tick;
            if (!ensure()) return;
            finishTakeoff();
            pendingTakeoff = data("moduleTickAtAttempt", tick, "attemptNs", System.nanoTime() - started,
                "reason", "auto_takeoff_not_gliding", "action", "none", "onGround", mc.player.onGround(),
                "elytraEquipped", mc.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA),
                "touchingWater", mc.player.isInWater(), "hasVehicle", mc.player.isPassenger(),
                "horizontalCollision", mc.player.horizontalCollision, "verticalCollision", mc.player.verticalCollision,
                "baritoneDrivingAtPre", baritoneDriving);
        });
    }

    public void takeoffAction(String action) {
        safe(() -> {
            if (pendingTakeoff != null) pendingTakeoff.addProperty("action", action);
        });
    }

    public void receive(Packet<?> packet) {
        Context observed = context;
        long nanos = System.nanoTime();
        TridentSupportTrace current = support;
        if (current != null) safe(() -> current.receive(packet, nanos, value -> offer(new Observation(observed, packet, nanos, "support", value))));
        if (packet instanceof ClientboundPlayerPositionPacket || packet instanceof ClientboundSetEntityMotionPacket)
            offer(new Observation(observed, packet, nanos, "receive", null));
    }

    public void sending(Packet<?> packet, int tick, boolean queued, boolean prepared) {
        if (!(packet instanceof ServerboundUseItemPacket) && !(packet instanceof ServerboundPlayerActionPacket)) return;
        if (!mc.isSameThread()) return;
        safe(() -> {
            this.tick = tick;
            if (!ensure()) return;
            rememberRelease(packet);
            if (packet instanceof ServerboundUseItemPacket use) observeUse(use, queued, prepared);
        });
    }

    public void sent(Packet<?> packet) {
        if (!tracked(packet)) return;
        Context release;
        synchronized (releases) {
            release = releases.remove(packet);
        }
        if (packet instanceof ServerboundSetCarriedItemPacket slot) sentSlot = slot.getSlot();
        offer(new Observation(release == null ? context : release, packet, System.nanoTime(),
            release == null ? "send_tail" : "release_tail", null));
    }

    public void end(String reason) {
        safe(() -> {
            if (measurements != null) finishSession(reason);
        });
        measurements = null;
        support = null;
        pendingTakeoff = null;
        world = null;
        events.clear();
        synchronized (releases) {
            releases.clear();
        }
        context = new Context(0, 0, 0);
    }

    private boolean ensure() {
        if (mc.player == null || mc.level == null) return false;
        if (measurements != null && world != mc.level) end("world_changed");
        if (measurements == null) beginSession();
        return true;
    }

    private void beginSession() {
        world = mc.level;
        started = System.nanoTime();
        session++;
        nextAttempt = 0;
        attempt = 0;
        releaseCount = 0;
        lostEvents = 0;
        takeoffAttemptsWithoutAction = 0;
        sentSlot = -1;
        prepared = false;
        postExpected = false;
        baritoneDriving = false;
        configuration = "";
        phase = "start";
        counterPhase = "activation";
        sentYaw = Float.NaN;
        sentPitch = Float.NaN;
        resetPackets();
        dropped.set(0);
        Vec3 origin = mc.player.position();
        measurements = new TridentFlightMeasurements(origin);
        support = new TridentSupportTrace(mc, origin, started);
        publish();
        emit("TF_SESSION", data("requestObservation", "unavailable_no_public_baritone_event",
            "sendTailMeaning", "method_return_not_wire_or_server_ack", "itemUseCoverage", "client_thread_only",
            "speedUnit", "blocks_per_tick", "positions", "relative_to_session_start", "build", build(),
            "preexistingPropulsion", "not_identified", "resultScope", "observed_window_only", "traceVersion", "lot_0_ter"));
    }

    private void finishSession(String reason) {
        drain();
        finishTakeoff();
        long now = System.nanoTime();
        emit("TF_PUSH_RESULT", measurements.finish(reason, now));
        JsonObject result = measurements.summary(now - started);
        result.addProperty("releaseSendTails", releaseCount);
        result.addProperty("lostObservationEvents", lostEvents);
        result.addProperty("takeoffAttemptsWithoutAction", takeoffAttemptsWithoutAction);
        result.addProperty("reason", reason);
        emit("TF_SUMMARY", result);
    }

    private void finishTakeoff() {
        if (pendingTakeoff == null) return;
        String action = pendingTakeoff.get("action").getAsString();
        if (action.equals("jump") || action.equals("request_start_fall_flying")) emit("TF_TAKEOFF", pendingTakeoff);
        else takeoffAttemptsWithoutAction++;
        pendingTakeoff = null;
    }

    private void publish() {
        context = new Context(session, tick, attempt);
    }

    private void configure(int limit, int delay, int fillers, int hold, boolean baritone, boolean trick) {
        JsonObject value = data("capKmh", limit, "delayTicks", delay, "supportPackets", fillers,
            "pingMaximumMs", hold, "baritone", baritone, "startUseTrick", trick);
        String current = value.toString();
        if (configuration.equals(current)) return;
        configuration = current;
        emit("TF_CONFIG", value);
    }

    private void rememberRelease(Packet<?> packet) {
        if (!(packet instanceof ServerboundPlayerActionPacket action)
            || action.getAction() != ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM || !phase.equals("release")) return;
        synchronized (releases) {
            if (releases.size() >= 256) {
                releases.clear();
                dropped.incrementAndGet();
            }
            releases.put(packet, context);
        }
    }

    private void observeUse(ServerboundUseItemPacket use, boolean queued, boolean prepared) {
        boolean known = use.getHand() == InteractionHand.OFF_HAND || sentSlot >= 0;
        int slot = known ? sentSlot : mc.player.getInventory().getSelectedSlot();
        var item = use.getHand() == InteractionHand.OFF_HAND ? mc.player.getOffhandItem() : mc.player.getInventory().getItem(slot);
        String caller = fireworkCaller();
        if (!item.is(Items.FIREWORK_ROCKET) && caller == null) return;
        JsonObject value = data("stage", "send_requested", "source", caller == null ? "unknown" : "baritone_elytra_firework_frame",
            "sourceMethod", caller, "moduleTickAtSend", tick, "queued", queued, "prepared", prepared,
            "sequence", use.getSequence(), "hand", use.getHand().name(),
            "item", known ? (item.is(Items.FIREWORK_ROCKET) ? "firework" : "other") : "unknown",
            "phaseAtSend", phase, "attemptAtSend", attempt, "clientAgeTick", mc.player.tickCount,
            "slotSource", known ? "send_tail_selection_or_offhand" : "client_selection_unconfirmed", "internalRequest", "unobservable");
        offer(new Observation(context, use, System.nanoTime(), "item_use", value));
    }

    private String fireworkCaller() {
        return StackWalker.getInstance().walk(frames -> frames.filter(frame ->
            frame.getClassName().equals("baritone.process.elytra.ElytraBehavior")
                && frame.getDescriptor().equals("(Ljava/lang/String;)Z")
                && (frame.getMethodName().equals("a") || frame.getMethodName().equals("useFirework")))
            .map(StackWalker.StackFrame::getMethodName).findFirst().orElse(null));
    }

    private boolean tracked(Packet<?> packet) {
        return packet instanceof ServerboundMovePlayerPacket || packet instanceof ServerboundSetCarriedItemPacket
            || packet instanceof ServerboundUseItemPacket || packet instanceof ServerboundUseItemOnPacket
            || packet instanceof ServerboundClientTickEndPacket || packet instanceof ServerboundPlayerActionPacket;
    }

    private void offer(Observation event) {
        if (event.context.session == 0) return;
        if (!events.offer(event)) dropped.incrementAndGet();
    }

    private void drain() {
        long lost = dropped.getAndSet(0);
        if (lost > 0) {
            lostEvents += lost;
            measurements.confound("observation_loss");
            emit("TF_TRACE_LOSS", data("events", lost));
        }
        for (int count = 0; count < 2048; count++) {
            Observation event = events.poll();
            if (event == null) return;
            if (event.context.session == session) observe(event);
        }
    }

    private void observe(Observation event) {
        if (event.kind.equals("receive")) receiveObserved(event);
        else if (event.kind.equals("support")) support.observe((TridentSupportTrace.Received) event.value, this::emit);
        else if (event.kind.equals("item_use")) {
            JsonObject value = (JsonObject) event.value;
            value.addProperty("eventNs", event.nanos - started);
            emit("TF_ITEM_USE", value);
            if (!value.get("item").getAsString().equals("other")) measurements.confound("possible_firework_use");
        } else sentObserved(event);
    }

    private void receiveObserved(Observation event) {
        if (event.packet instanceof ClientboundPlayerPositionPacket packet) {
            measurements.correction();
            emit("TF_SERVER_SETBACK", data("receivedNs", event.nanos - started,
                "moduleTickAtReceive", event.context.tick, "attemptAtReceive", event.context.attempt,
                "evidence", "position_correction_packet_received", "cause", "unknown", "supportObservation", support.setback(packet)));
        } else if (mc.player != null && event.packet instanceof ClientboundSetEntityMotionPacket velocity
            && velocity.getId() == mc.player.getId()) measurements.confound("server_velocity");
    }

    private void sentObserved(Observation event) {
        if (event.packet instanceof ServerboundMovePlayerPacket move && move.hasRotation()) {
            sentYaw = move.getYRot(sentYaw);
            sentPitch = move.getXRot(sentPitch);
        }
        String prefix = event.context.tick + ":";
        if (event.packet instanceof ServerboundSetCarriedItemPacket slot) append(prefix + "slot:" + slot.getSlot());
        if (event.packet instanceof ServerboundUseItemPacket use) append(prefix + "use:" + use.getSequence());
        if (event.packet instanceof ServerboundUseItemOnPacket block) append(prefix + "block:" + block.getSequence());
        if (event.packet instanceof ServerboundClientTickEndPacket) append(prefix + "tick_end");
        if (event.kind.equals("release_tail")) {
            measurements.releaseObserved(event.context.attempt);
            releaseCount++;
            append(prefix + "release_send_tail");
        }
    }

    private void resetPackets() {
        packets.setLength(0);
        truncated = false;
    }

    private void append(String packet) {
        if (attempt == 0) return;
        if (packets.length() >= 4096) {
            truncated = true;
            return;
        }
        if (!packets.isEmpty()) packets.append(',');
        packets.append(packet);
    }

    private JsonElement vector(Vec3 value) {
        JsonArray result = new JsonArray();
        result.add(value.x);
        result.add(value.y);
        result.add(value.z);
        return result;
    }

    private JsonObject build() {
        Properties properties = new Properties();
        try (InputStream stream = getClass().getResourceAsStream("/hunterbuddy-mcp-build.properties")) {
            if (stream != null) properties.load(stream);
            return data("commit", properties.getProperty("commit", "unknown"), "dirty", properties.getProperty("dirty", "unknown"));
        } catch (Exception error) {
            return data("metadata", "unavailable");
        }
    }

    void emit(String label, JsonObject value) {
        if (value == null) return;
        value.addProperty("session", session);
        value.addProperty("tick", tick);
        value.addProperty("attemptContext", attempt);
        value.addProperty("ns", System.nanoTime() - started);
        if (mc.player != null && mc.level == world && measurements != null)
            value.add("relativePosition", measurements.relative(mc.player.position()));
        HunterBuddyAddon.LOG.info("{} {}", label, value);
    }

    void safe(Runnable action) {
        if (failed) return;
        try {
            action.run();
        } catch (RuntimeException error) {
            failed = true;
            HunterBuddyAddon.LOG.info("TF_TRACE_ERROR type={}", error.getClass().getSimpleName());
        }
    }

    static JsonObject data(Object... pairs) {
        JsonObject result = new JsonObject();
        for (int i = 0; i < pairs.length; i += 2) {
            String key = (String) pairs[i];
            Object value = pairs[i + 1];
            if (value instanceof JsonElement element) result.add(key, element);
            else if (value instanceof Boolean bool) result.addProperty(key, bool);
            else if (value instanceof Number number && Double.isFinite(number.doubleValue())) result.addProperty(key, number);
            else if (value == null || value instanceof Number) result.add(key, JsonNull.INSTANCE);
            else result.addProperty(key, (String) value);
        }
        return result;
    }
}
