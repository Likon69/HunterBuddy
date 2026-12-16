package com.hunterbuddy.modules;

import baritone.api.BaritoneAPI;
import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.util.ServerSlot;
import com.hunterbuddy.util.BaritoneNextRotation;
import com.hunterbuddy.modules.tridentfly.TridentFlightTrace;
import com.hunterbuddy.modules.tridentfly.TridentLandingGuard;
import com.hunterbuddy.modules.tridentfly.TridentClientSupport;
import com.hunterbuddy.modules.tridentfly.TridentSupportEscape;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent.Sent;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.BlockState;
import net.minecraft.block.FluidBlock;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.ClientTickEndC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.TeleportConfirmC2SPacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.listener.PacketListener;
import net.minecraft.network.packet.s2c.common.CommonPingS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.BlockPos.Mutable;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Direction.Axis;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.world.RaycastContext.ShapeType;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

/**
 * Riptide-powered Elytra flight with a small packet state machine for Grim's
 * Riptide validation. Inventory selection and steering remain under local control.
 */
public final class TridentFly extends Module {
    private static TridentFly instance;
    private static final boolean BARITONE_PRESENT = baritonePresent();

    // OpenBep's support geometry requires the feet to stay in this narrow band
    // above the support cell when the bucket transaction is sent.
    private static final double WATER_COLUMN_OFFSET = 1.889;
    private static final double WATER_COLUMN_BAND_MIN = 1.895;
    private static final double WATER_COLUMN_BAND_MAX = 2.09;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgFlight = settings.createGroup("Flight");
    private volatile TridentFlightTrace flightTrace;
    private TridentSupportEscape supportEscape = new TridentSupportEscape();
    private TridentLandingGuard landingGuard = new TridentLandingGuard();
    private final Setting<Boolean> debugLog = sgGeneral.add(new BoolSetting.Builder()
        .name("debug-log").description("Record relative flight measurements without changing flight decisions.").defaultValue(false)
        .onChanged(value -> { if (!value && flightTrace != null) { flightTrace.end("debug_disabled"); flightTrace = null; } }).build());
    private synchronized TridentFlightTrace trace() { if (flightTrace == null) flightTrace = new TridentFlightTrace(); return flightTrace; }

    private final Setting<Boolean> startUseTrick = sgGeneral.add(new BoolSetting.Builder()
        .name("start-use-trick")
        .description("Starts a harmless item use before releasing the Riptide trident for newer Grim versions.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> autoTakeoff = sgGeneral.add(new BoolSetting.Builder()
        .name("auto-takeoff")
        .description("Jump and deploy the equipped Elytra when the module is enabled on the ground.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> baritoneBoost = sgGeneral.add(new BoolSetting.Builder()
        .name("baritone-boost")
        .description("Let Baritone steer its active Elytra path while TridentFly supplies thrust instead of fireworks.")
        .defaultValue(false)
        .visible(() -> BARITONE_PRESENT)
        .build()
    );

    private final Setting<Integer> cruiseLimitKmh = sgGeneral.add(new IntSetting.Builder()
        .name("cruise-limit-kmh")
        .description("Speed gate before an impulse in km/h. Elytra physics can carry you past it; 0 disables the gate.")
        .defaultValue(288)
        .range(0, 1200)
        .sliderRange(0, 500)
        .build()
    );

    private final Setting<Boolean> autoForward = sgFlight.add(new BoolSetting.Builder()
        .name("auto-forward")
        .description("Continue in the direction you are looking without holding forward.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Integer> pushDelayTicks = sgFlight.add(new IntSetting.Builder()
        .name("push-delay-ticks")
        .description("Minimum gap between Riptide pushes in game ticks; 10 ticks is about half a second at 20 TPS.")
        .defaultValue(10)
        .range(10, 40)
        .sliderRange(10, 20)
        .build()
    );

    private final Setting<Integer> supportPackets = sgFlight.add(new IntSetting.Builder()
        .name("support-confirmation-packets")
        .description("Block-use packets sent before the temporary support placement. Lower values may fail Grim's support prediction.")
        .defaultValue(11)
        .range(1, 16)
        .sliderRange(1, 16)
        .build()
    );

    private final Setting<Integer> pingReplyDelayMs = sgFlight.add(new IntSetting.Builder()
        .name("ping-reply-delay-ms")
        .description("How long to defer ping replies after a support burst, in milliseconds.")
        .defaultValue(1000)
        .range(0, 1500)
        .sliderRange(0, 1500)
        .build()
    );

    private static final AtomicInteger INTERACTION_TOKEN = new AtomicInteger(1_000_000);

    private int tridentSlot = -1;
    private int bucketSlot = -1;
    private int useItemSlot = -1;
    private int fullBlockSlot = -1;
    private int restoreServerSlot = -1;
    private int tick;
    private boolean baritoneTickRegistered;
    private boolean waitingForBaritoneTick;
    private int lastSetbackTick = -100;
    private int setbackStreak;
    private int recoverUntilTick = -1;
    private volatile boolean setbackPending;
    private int airborneTicks;
    private int lastPushTick = -100;
    private long lastPushNanos;
    private double altitudeTarget = Double.NaN;
    private float pushYaw;
    private float pushPitch;
    private float steeringYaw;
    private float steeringPitch;
    private boolean pushQueued;
    private boolean pushPrepared;
    private boolean restoreAfterPush;
    private boolean baritoneFireworksSuppressed;
    private boolean warnedBaritoneUnavailable;
    private double savedBaritoneFireworkSpeed = Double.NaN;
    private boolean tickEndHeld;
    private boolean sendingTickEnd;
    private float plannedYaw;
    private float plannedPitch;
    private float sentYaw = Float.NaN;
    private float sentPitch = Float.NaN;
    private boolean sentMoveThisTick;
    private int preparedTick = -1;
    private int preparedTridentSlot = -1;
    private ItemStack preparedTrident = ItemStack.EMPTY;
    private volatile long pingHoldUntil;
    private final Object pingQueueLock = new Object();
    private final Queue<CommonPingS2CPacket> heldPings = new ConcurrentLinkedQueue<>();
    private float restoreYaw;
    private float restorePitch;
    private boolean rotationChanged;
    private float movementYaw;
    private float movementPitch;
    private String missingGearReason;
    private long windowStart;
    private boolean sentFloating = true;
    private boolean dipStarted;
    private long lastMoveSentMs;
    private long lastSureMs;
    private double lastSentY = Double.NaN;
    private int sentDipRun;
    private long groundNearSinceMs = -1L;
    private boolean teleportAnswer;
    private boolean answerSending;

    public TridentFly() {
        super(HunterBuddyAddon.HUNT_CATEGORY, "trident-fly",
            "Flies with Riptide in open air using a short-lived block and water packet sequence.");
        instance = this;
    }

    @Override
    public void onActivate() {
        TridentClientSupport.get().clear("module_activated");
        landingGuard = new TridentLandingGuard();
        supportEscape = new TridentSupportEscape();
        tick = 0;
        waitingForBaritoneTick = false;
        lastSetbackTick = -100;
        setbackStreak = 0;
        recoverUntilTick = -1;
        setbackPending = false;
        teleportAnswer = false;
        answerSending = false;
        airborneTicks = 0;
        lastPushTick = -100;
        lastPushNanos = 0L;
        sentYaw = sentPitch = Float.NaN;
        sentMoveThisTick = false;
        clearPreparedPush();
        altitudeTarget = Double.NaN;
        pushQueued = false;
        restoreServerSlot = -1;
        restoreAfterPush = false;
        tickEndHeld = false;
        sendingTickEnd = false;
        rotationChanged = false;
        missingGearReason = null;
        windowStart = 0L;
        resetFloatTracker();
        warnedBaritoneUnavailable = false;
        restoreBaritoneFireworks();
        if (debugLog.get()) trace().start(tick, cruiseLimitKmh.get(), pushDelayTicks.get(), supportPackets.get(), pingReplyDelayMs.get(), baritoneBoost.get(), startUseTrick.get());
        locateGear();
    }

    @Override
    public void onDeactivate() {
        TridentClientSupport.get().clear("module_disabled");
        if (debugLog.get()) trace().end("module_disabled");
        waitingForBaritoneTick = false;
        withdrawForLanding();
        setbackPending = false;
        teleportAnswer = false;
        answerSending = false;
        tridentSlot = bucketSlot = useItemSlot = fullBlockSlot = -1;
        altitudeTarget = Double.NaN;
    }

    @EventHandler
    private void onReceive(PacketEvent.Receive event) {
        if (debugLog.get()) trace().receive(event.packet);
        if (event.packet instanceof CommonPingS2CPacket ping) {
            synchronized (pingQueueLock) {
                if (System.currentTimeMillis() < pingHoldUntil || !heldPings.isEmpty()) {
                    heldPings.add(ping);
                    event.cancel();
                    return;
                }
            }
        }
        if (event.packet instanceof PlayerPositionLookS2CPacket) {
            setbackPending = true;
        }
    }

    @EventHandler(priority = 200)
    private void onGameLeft(GameLeftEvent event) {
        TridentClientSupport.get().clear("world_left");
        landingGuard = new TridentLandingGuard();
        if (debugLog.get()) trace().end("world_left");
        waitingForBaritoneTick = false;
        restoreRotation();
        restoreBaritoneFireworks();
        synchronized (pingQueueLock) {
            pingHoldUntil = 0L;
            heldPings.clear();
        }
        pushQueued = false;
        clearPreparedPush();
        restoreAfterPush = false;
        setbackPending = false;
        tickEndHeld = false;
        rotationChanged = false;
        teleportAnswer = false;
        answerSending = false;
        altitudeTarget = Double.NaN;
        resetFloatTracker();
        sentYaw = sentPitch = Float.NaN;
        lastSetbackTick = tick - 100;
        setbackStreak = 0;
        recoverUntilTick = -1;
        restoreServerSlot = -1;
        tridentSlot = bucketSlot = useItemSlot = fullBlockSlot = -1;
    }

    @EventHandler
    private void onPreTick(TickEvent.Pre event) {
        waitingForBaritoneTick = false;
        if (baritoneBoost.get() && BARITONE_PRESENT && registerBaritoneTick()) {
            // Meteor's Pre is at MinecraftClient.tick HEAD. Baritone computes
            // its target later in that method; reading it here sees last tick's
            // already-cleared target. The appended listener runs after planning.
            waitingForBaritoneTick = true;
            return;
        }
        flightTick();
    }

    private boolean registerBaritoneTick() {
        if (baritoneTickRegistered) return true;
        try {
            BaritoneTickBridge.register(this);
            baritoneTickRegistered = true;
            return true;
        } catch (LinkageError | RuntimeException e) {
            if (!warnedBaritoneUnavailable) {
                warning("Unable to register TridentFly after Baritone's planning tick: %s", e.getClass().getSimpleName());
                warnedBaritoneUnavailable = true;
            }
            return false;
        }
    }

    // Kept in a separate nested class so this optional API is only linked when
    // Baritone is present. Registration happens once, after its built-in listeners.
    private static final class BaritoneTickBridge {
        private static void register(TridentFly module) {
            BaritoneAPI.getProvider().getPrimaryBaritone().getGameEventHandler().registerEventListener(
                new baritone.api.event.listener.AbstractGameEventListener() {
                    @Override
                    public void onTick(baritone.api.event.events.TickEvent event) {
                        if (event.getType() != baritone.api.event.events.TickEvent.Type.IN
                            || !module.isActive() || !module.waitingForBaritoneTick) return;
                        module.waitingForBaritoneTick = false;
                        module.flightTick();
                    }
                });
        }
    }

    private void flightTick() {
        if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null) {
            return;
        }

        tick++;
        if (debugLog.get()) trace().pre(tick, pushPrepared, baritoneBoost.get() && baritoneTickRegistered, baritoneBoost.get() && baritoneElytraActive(), cruiseLimitKmh.get(), pushDelayTicks.get(), supportPackets.get(), pingReplyDelayMs.get(), baritoneBoost.get(), startUseTrick.get());
        sentMoveThisTick = false;
        if (!sentFloating && System.currentTimeMillis() - lastMoveSentMs >= 100L) {
            markSure(lastMoveSentMs);
            dipStarted = false;
        }
        if (setbackPending) {
            setbackPending = false;
            setbackStreak = tick - lastSetbackTick <= 60 ? setbackStreak + 1 : 1;
            lastSetbackTick = tick;
            pushQueued = false;
            clearPreparedPush();
            sentFloating = true;
            dipStarted = false;
            sentDipRun = 0;
            restoreRotation();
            restoreServerSelection();
            if (setbackStreak >= 3 && recoverUntilTick < tick) recoverUntilTick = tick + 40;
        }
        if (System.currentTimeMillis() >= pingHoldUntil) flushPings();
        if (TridentClientSupport.get().withdrawIfSupporting(this::withdrawForLanding)) return;
        if (landingGuard.withdrawIfLanding(BARITONE_PRESENT, debugLog.get() ? trace() : null, this::withdrawForLanding)) return;
        if (tick < recoverUntilTick) {
            restoreBaritoneFireworks();
            if (debugLog.get()) trace().skip("recovery"); return;
        }
        if (!mc.player.isGliding()) {
            pushQueued = false;
            clearPreparedPush();
            altitudeTarget = Double.NaN;
            restoreBaritoneFireworks();
            restoreServerSelection();
            if (autoTakeoff.get() && !(baritoneBoost.get() && baritoneElytraActive())) attemptTakeoff();
            if (debugLog.get()) trace().skip("not_gliding"); return;
        }

        if (Double.isNaN(altitudeTarget)) altitudeTarget = mc.player.getY();
        if (!locateGear()) {
            pushQueued = false;
            clearPreparedPush();
            restoreBaritoneFireworks();
            restoreServerSelection();
            return;
        }

        boolean baritoneDriving = baritoneBoost.get() && baritoneElytraActive();
        float[] baritoneLook = baritoneDriving ? BaritoneNextRotation.get() : null;
        if (baritoneDriving) {
            if (baritoneLook == null || baritoneLook.length < 2
                || !Float.isFinite(baritoneLook[0]) || !Float.isFinite(baritoneLook[1])) {
                clearPreparedPush();
                restoreServerSelection();
                restoreBaritoneFireworks();
                if (!warnedBaritoneUnavailable) {
                    warning("Baritone's upcoming flight rotation is unavailable; TridentFly is waiting and has restored its fireworks.");
                    warnedBaritoneUnavailable = true;
                }
                if (debugLog.get()) trace().skip("baritone_look_unavailable"); return;
            }
            if (!suppressBaritoneFireworks()) {
                clearPreparedPush();
                restoreServerSelection();
                if (debugLog.get()) trace().skip("baritone_settings_unavailable"); return;
            }
        } else {
            restoreBaritoneFireworks();
        }

        int vertical = (mc.options.jumpKey.isPressed() ? 1 : 0) - (mc.options.sneakKey.isPressed() ? 1 : 0);
        if (vertical != 0) altitudeTarget += vertical * 0.25;
        if (pushPrepared) {
            boolean valid = tick == preparedTick + 1 && tridentSlot == preparedTridentSlot
                && ItemStack.areEqual(preparedTrident, mc.player.getInventory().getStack(tridentSlot));
            clearPreparedPush();
            if (!valid || !mc.player.isGliding() || setbackPending || !setbackBackoffElapsed()) {
                restoreServerSelection();
                restoreBaritoneFireworks();
                if (debugLog.get()) trace().skip("prepared_push_invalid"); return;
            }

            beginRotation(plannedYaw, plannedPitch);
            restoreAfterPush = true;
            releaseRiptide();
            lastPushTick = tick;
            lastPushNanos = System.nanoTime();
            return;
        }

        if (baritoneDriving) {
            pushYaw = baritoneLook[0];
            pushPitch = baritoneLook[1];
            steeringYaw = pushYaw;
            steeringPitch = pushPitch;
        } else {
            planPushRotation(vertical);
        }
        if (pushPitch < -3.0f && !pushPathClear(pushYaw, pushPitch)) pushPitch = 0.0f;
        beginRotation(steeringYaw, steeringPitch);

        double horizontalSpeedKmh = mc.player.getVelocity().horizontalLength() * 72.0;
        if (cruiseLimitKmh.get() > 0 && horizontalSpeedKmh >= cruiseLimitKmh.get()) { if (debugLog.get()) trace().skip("current_speed_cap"); return; }
        if (!setbackBackoffElapsed()) { if (debugLog.get()) trace().skip("setback_backoff"); return; }
        if (tick - lastPushTick < pushDelayTicks.get()) { if (debugLog.get()) trace().skip("tick_delay"); return; }
        if (lastPushNanos != 0L && System.nanoTime() - lastPushNanos < 465_000_000L) { if (debugLog.get()) trace().skip("elapsed_delay"); return; }
        if (!baritoneDriving && vertical == 0 && !hasSteeringInput()) { if (debugLog.get()) trace().skip("no_input"); return; }
        if (!chunksAheadLoaded()) { if (debugLog.get()) trace().skip("unloaded_chunks"); return; }
        if (!paperWindowOk(60L)) { if (debugLog.get()) trace().skip("paper_window"); return; }

        double burstY = mc.player.getY() + glideStep(mc.player.getVelocity(), pushYaw, 90.0f).y;
        if (!prepareWaterColumn(burstY)) {
            if (baritoneDriving) {
                restoreBaritoneFireworks();
            } else if (!antiFloatDue()) {
                float seekPitch = seekWaterBandPitch(steeringYaw, steeringPitch);
                if (!Float.isNaN(seekPitch)) beginRotation(steeringYaw, seekPitch);
            }
            return;
        }

        if (cruiseLimitKmh.get() > 0 && projectedSpeedKmh() > cruiseLimitKmh.get()) { if (debugLog.get()) trace().skip("projected_speed_cap"); return; }
        plannedYaw = pushYaw;
        plannedPitch = pushPitch;
        pushQueued = true;
        if (debugLog.get()) trace().plan(tick, plannedYaw, plannedPitch, baritoneDriving);
        // Grim's support and bucket burst must be aimed at the temporary support
        // below the player. The Riptide push angle is kept separately above.
        beginRotation(pushYaw, 90.0f);
    }

    @EventHandler(priority = 300)
    private void onSend(PacketEvent.Send event) {
        if (debugLog.get()) trace().sending(event.packet, tick, pushQueued, pushPrepared);
        if (event.packet instanceof TeleportConfirmC2SPacket) {
            teleportAnswer = true;
        } else if (teleportAnswer && event.packet instanceof PlayerMoveC2SPacket packet && packet.changesPosition()) {
            teleportAnswer = false;
            answerSending = true;
            return;
        }

        if (event.packet instanceof PlayerInteractItemC2SPacket || event.packet instanceof PlayerInteractBlockC2SPacket) {
            long now = System.currentTimeMillis();
            if (now - windowStart >= 300L) windowStart = now;
        }
        if (event.packet instanceof ClientTickEndC2SPacket && !sendingTickEnd && pushQueued) {
            event.cancel();
            tickEndHeld = true;
        }
    }

    @EventHandler
    private void onPacketSent(Sent event) {
        if (debugLog.get()) trace().sent(event.packet);
        if (mc.player == null || mc.world == null || !(event.packet instanceof PlayerMoveC2SPacket packet)) return;
        sentMoveThisTick = true;
        if (packet.changesLook()) {
            sentYaw = packet.getYaw(mc.player.getYaw());
            sentPitch = packet.getPitch(mc.player.getPitch());
        }
        if (answerSending) {
            answerSending = false;
            if (packet.changesPosition()) lastSentY = packet.getY(lastSentY);
            return;
        }
        trackSentMove(packet);
    }

    @EventHandler
    private void onPostTick(TickEvent.Post event) {
        boolean committingBurst = pushQueued;
        if (debugLog.get()) trace().postBegin(tick, committingBurst);
        try {
            if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null) return;
            if (TridentClientSupport.get().withdrawIfSupporting(this::withdrawForLanding)) return;
            if (landingGuard.withdrawIfLanding(BARITONE_PRESENT, debugLog.get() ? trace() : null, this::withdrawForLanding)) return;

            if (!pushQueued) return;
            pushQueued = false;
            if (!mc.player.isGliding() || !locateGear() || !prepareWaterColumn(mc.player.getY())) { if (debugLog.get()) trace().skip("post_prerequisite"); return; }
            // A second flight controller may have replaced our downward look.
            // Do not commit support packets against a different movement packet.
            if (!sentMoveThisTick || Float.isNaN(sentYaw) || Float.isNaN(sentPitch)
                || Math.abs(sentPitch - 90.0f) > 0.001f
                || Math.abs(MathHelper.wrapDegrees(sentYaw - plannedYaw)) > 0.01f) { if (debugLog.get()) trace().skip("post_wire_look"); return; }
            if (plannedPitch < -3.0f && !pushPathClear(plannedYaw, plannedPitch)) plannedPitch = 0.0f;
            if (setbackPending || !levelLookClear() || !paperWindowOk(0L)) { if (debugLog.get()) trace().skip("post_safety_gate"); return; }
            if (cruiseLimitKmh.get() > 0
                && projectedSpeedKmh(plannedYaw, plannedPitch) > cruiseLimitKmh.get()) { if (debugLog.get()) trace().skip("post_projected_speed_cap"); return; }

            var escape = supportEscape.evaluate(mc, plannedYaw, plannedPitch, WATER_COLUMN_OFFSET);
            if (!escape.allowed()) {
                if (debugLog.get()) trace().supportRefused(escape);
                return;
            }
            placeWaterColumn();
            preparedTick = tick;
            preparedTridentSlot = tridentSlot;
            preparedTrident = mc.player.getInventory().getStack(tridentSlot).copy();
            pushPrepared = true;
        } finally {
            releaseTickEnd();
            restoreRotation();
            if (restoreAfterPush || committingBurst && !pushPrepared) {
                restoreAfterPush = false;
                restoreServerSelection();
                if (committingBurst) restoreBaritoneFireworks();
            }
            if (debugLog.get()) trace().post(tick, pushPrepared, setbackPending);
        }
    }

    private void withdrawForLanding() {
        restoreRotation();
        restoreBaritoneFireworks();
        pushQueued = false;
        clearPreparedPush();
        restoreAfterPush = false;
        restoreServerSelection();
        releaseTickEnd();
        releasePingHold();
    }

    private void beginRotation(float yaw, float pitch) {
        if (!rotationChanged) {
            restoreYaw = mc.player.getYaw();
            restorePitch = mc.player.getPitch();
            rotationChanged = true;
        }
        movementYaw = yaw;
        movementPitch = pitch;
        mc.player.setYaw(yaw);
        mc.player.setPitch(pitch);
    }

    public static float flightYaw(float fallback) {
        TridentFly module = activeRotation();
        return module != null ? module.movementYaw : fallback;
    }

    public static float flightPitch(float fallback) {
        TridentFly module = activeRotation();
        return module != null ? module.movementPitch : fallback;
    }

    public static Vec3d flightLook(net.minecraft.entity.LivingEntity entity, Vec3d fallback) {
        TridentFly module = activeRotation();
        return module != null && entity == module.mc.player
            ? Vec3d.fromPolar(module.movementPitch, module.movementYaw) : fallback;
    }

    private static TridentFly activeRotation() {
        TridentFly module = instance;
        return module != null && module.isActive() && module.rotationChanged && !module.setbackPending
            && module.mc.player != null && module.mc.world != null && module.mc.player.isGliding()
            ? module : null;
    }

    private static boolean baritonePresent() {
        try {
            Class.forName("baritone.api.BaritoneAPI");
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean baritoneElytraActive() {
        if (!BARITONE_PRESENT) return false;
        try {
            return BaritoneAPI.getProvider().getPrimaryBaritone().getElytraProcess().isActive();
        } catch (LinkageError | RuntimeException ignored) {
            return false;
        }
    }

    private boolean suppressBaritoneFireworks() {
        if (baritoneFireworksSuppressed) return true;
        try {
            savedBaritoneFireworkSpeed = BaritoneAPI.getSettings().elytraFireworkSpeed.value;
            BaritoneAPI.getSettings().elytraFireworkSpeed.value = 0.0;
            baritoneFireworksSuppressed = true;
            return true;
        } catch (LinkageError | RuntimeException ignored) {
            if (!warnedBaritoneUnavailable) {
                warning("Baritone Elytra control is unavailable; TridentFly will leave its steering and fireworks alone.");
                warnedBaritoneUnavailable = true;
            }
            return false;
        }
    }

    private void restoreBaritoneFireworks() {
        if (!baritoneFireworksSuppressed) return;
        try {
            BaritoneAPI.getSettings().elytraFireworkSpeed.value = savedBaritoneFireworkSpeed;
        } catch (LinkageError | RuntimeException ignored) {
            // Baritone may be unloading; do not prevent module shutdown.
        } finally {
            baritoneFireworksSuppressed = false;
            savedBaritoneFireworkSpeed = Double.NaN;
        }
    }

    private boolean locateGear() {
        if (mc.player == null || mc.world == null) return false;

        tridentSlot = bucketSlot = useItemSlot = fullBlockSlot = -1;
        float bestStrength = 0.0f;

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getStack(slot);
            if (stack.isOf(Items.TRIDENT)) {
                float strength = EnchantmentHelper.getTridentSpinAttackStrength(stack, mc.player);
                if (strength > bestStrength) {
                    bestStrength = strength;
                    tridentSlot = slot;
                }
            } else if (stack.isOf(Items.WATER_BUCKET)) {
                bucketSlot = slot;
            } else if (startUseTrick.get() && useItemSlot == -1
                && (stack.isOf(Items.SPYGLASS) || stack.isOf(Items.SHIELD) || stack.isOf(Items.GOAT_HORN))) {
                useItemSlot = slot;
            } else if (fullBlockSlot == -1 && stack.getItem() instanceof BlockItem block
                && block.getBlock().getDefaultState().isFullCube(mc.world, BlockPos.ORIGIN)) {
                fullBlockSlot = slot;
            }
        }

        if (tridentSlot < 0) return missingGear("Hotbar needs a Riptide trident.");
        if (bucketSlot < 0) return missingGear("Hotbar needs a water bucket.");
        if (startUseTrick.get() && useItemSlot < 0) {
            return missingGear("Start-use trick needs a spyglass, shield or goat horn in the hotbar.");
        }
        return true;
    }

    private boolean missingGear(String reason) {
        if (debugLog.get()) trace().skip(reason);
        if (!reason.equals(missingGearReason)) {
            warning(reason);
            missingGearReason = reason;
        }
        return false;
    }

    private boolean prepareWaterColumn(double y) {
        if (debugLog.get()) trace().column(y);
        if (!inWaterBand(y)) { if (debugLog.get()) trace().skip("water_band"); return false; }

        int targetY = MathHelper.floor(y - WATER_COLUMN_OFFSET);
        BlockPos waterPos = new BlockPos(MathHelper.floor(mc.player.getX()), targetY, MathHelper.floor(mc.player.getZ()));
        BlockPos abovePos = waterPos.up();
        if (targetY + 1 > mc.world.getTopYInclusive() || !mc.world.getBlockState(abovePos).isAir()) { if (debugLog.get()) trace().skip("water_column_obstructed"); return false; }

        BlockState below = mc.world.getBlockState(waterPos);
        if (!below.isAir()) {
            if (below.getBlock() instanceof FluidBlock
                || !below.isSideSolidFullSquare(mc.world, waterPos, Direction.UP)) { if (debugLog.get()) trace().skip("water_support_invalid"); return false; }
        } else if (fullBlockSlot < 0) {
            return missingGear("Hotbar needs a full block for TridentFly's temporary support in open air.");
        }
        missingGearReason = null;
        return true;
    }

    private static boolean inWaterBand(double playerY) {
        double relativeHeight = playerY - Math.floor(playerY - WATER_COLUMN_OFFSET);
        return relativeHeight >= WATER_COLUMN_BAND_MIN && relativeHeight < WATER_COLUMN_BAND_MAX;
    }

    private void placeWaterColumn() {
        if (restoreServerSlot < 0) {
            int currentServerSlot = ServerSlot.get().slot();
            restoreServerSlot = currentServerSlot >= 0 ? currentServerSlot : mc.player.getInventory().getSelectedSlot();
        }

        BlockPos waterPos = new BlockPos(MathHelper.floor(mc.player.getX()),
            MathHelper.floor(mc.player.getY() - WATER_COLUMN_OFFSET), MathHelper.floor(mc.player.getZ()));
        boolean realSupport = !mc.world.getBlockState(waterPos).isAir();
        TridentClientSupport.get().prepare(waterPos,
            realSupport ? null : ((BlockItem) mc.player.getInventory().getStack(fullBlockSlot).getItem()).getBlock().getDefaultState(),
            () -> debugLog.get() ? trace() : null);
        if (debugLog.get()) trace().supportStart(waterPos, realSupport);
        float yaw = sentYaw;
        float pitch = sentPitch;
        synchronized (pingQueueLock) {
            pingHoldUntil = System.currentTimeMillis() + pingReplyDelayMs.get();
        }

        if (!realSupport) {
            ServerSlot.get().select(fullBlockSlot);
            for (int i = 0; i < supportPackets.get(); i++) {
                sendItemUse(yaw, pitch);
            }

            BlockHitResult hit = new BlockHitResult(
                new Vec3d(waterPos.getX() + 0.5, waterPos.getY() + 1.0, waterPos.getZ() + 0.5),
                Direction.UP,
                waterPos,
                false
            );
            mc.getNetworkHandler().sendPacket(new PlayerInteractBlockC2SPacket(
                Hand.MAIN_HAND,
                hit,
                INTERACTION_TOKEN.getAndIncrement()
            ));
            if (debugLog.get()) trace().supportSequence("block", INTERACTION_TOKEN.get() - 1);
        }

        ServerSlot.get().select(bucketSlot);
        sendItemUse(realSupport ? plannedYaw : yaw, realSupport ? plannedPitch : pitch);
        if (debugLog.get()) trace().supportSequence("bucket", INTERACTION_TOKEN.get() - 1);
        ServerSlot.get().select(tridentSlot);
    }

    private void releaseRiptide() {
        if (debugLog.get()) trace().release(tridentSlot, plannedYaw, plannedPitch, baritoneBoost.get() && baritoneElytraActive());
        if (startUseTrick.get()) {
            ServerSlot.get().select(useItemSlot);
            sendItemUse(plannedYaw, plannedPitch);
        }

        ServerSlot.get().select(tridentSlot);
        mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(
            PlayerActionC2SPacket.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, Direction.DOWN));

        ItemStack trident = mc.player.getInventory().getStack(tridentSlot);
        float strength = EnchantmentHelper.getTridentSpinAttackStrength(trident, mc.player);
        if (strength <= 0.0f) return;

        mc.player.setVelocity(mc.player.getVelocity().add(
            riptideImpulse(plannedYaw, plannedPitch, strength, mc.player.verticalCollision)));
        if (debugLog.get()) trace().impulse(strength);
    }

    private void sendItemUse(float yaw, float pitch) {
        mc.getNetworkHandler().sendPacket(new PlayerInteractItemC2SPacket(
            Hand.MAIN_HAND,
            INTERACTION_TOKEN.getAndIncrement(),
            yaw,
            pitch
        ));
    }

    private void releasePingHold() {
        synchronized (pingQueueLock) {
            pingHoldUntil = 0L;
        }
        flushPings();
    }

    private void flushPings() {
        if (mc.getNetworkHandler() == null) {
            heldPings.clear();
            return;
        }

        CommonPingS2CPacket ping;
        while ((ping = heldPings.poll()) != null) applyPing(mc.getNetworkHandler(), ping);
    }

    private <T extends PacketListener> void applyPing(T listener, Packet<T> packet) {
        if (mc.isOnThread()) packet.apply(listener);
        else mc.execute(() -> {
            if (listener.accepts(packet)) packet.apply(listener);
         });
    }

    private boolean hasSteeringInput() {
        int side = (mc.options.rightKey.isPressed() ? 1 : 0) - (mc.options.leftKey.isPressed() ? 1 : 0);
        int forward = (autoForward.get() || mc.options.forwardKey.isPressed() ? 1 : 0)
            - (mc.options.backKey.isPressed() ? 1 : 0);
        return side != 0 || forward != 0;
    }

    private double projectedSpeedKmh() {
        return projectedSpeedKmh(pushYaw, pushPitch);
    }

    private double projectedSpeedKmh(float yaw, float pitch) {
        ItemStack trident = mc.player.getInventory().getStack(tridentSlot);
        float strength = EnchantmentHelper.getTridentSpinAttackStrength(trident, mc.player);
        Vec3d impulse = riptideImpulse(yaw, pitch, strength, mc.player.verticalCollision);
        Vec3d velocity = mc.player.getVelocity();
        return glideStep(velocity.add(impulse), yaw, pitch).horizontalLength() * 72.0;
    }

    private static Vec3d glideStep(Vec3d velocity, float yaw, float pitch) {
        double pitchRadians = Math.toRadians(pitch);
        Vec3d look = Vec3d.fromPolar(pitch, yaw);
        double horizontalLook = Math.sqrt(look.x * look.x + look.z * look.z);
        double horizontalSpeed = velocity.horizontalLength();
        double cosPitch = Math.cos(pitchRadians);
        cosPitch = cosPitch * cosPitch * Math.min(1.0, look.length() / 0.4);

        velocity = velocity.add(0.0, 0.08 * (-1.0 + cosPitch * 0.75), 0.0);
        if (velocity.y < 0.0 && horizontalLook > 0.0) {
            double lift = velocity.y * -0.1 * cosPitch;
            velocity = velocity.add(look.x * lift / horizontalLook, lift, look.z * lift / horizontalLook);
        }
        if (pitchRadians < 0.0 && horizontalLook > 0.0) {
            double diveLift = horizontalSpeed * -Math.sin(pitchRadians) * 0.04;
            velocity = velocity.add(-look.x * diveLift / horizontalLook, diveLift * 3.2,
                -look.z * diveLift / horizontalLook);
        }
        if (horizontalLook > 0.0) {
            velocity = velocity.add((look.x / horizontalLook * horizontalSpeed - velocity.x) * 0.1, 0.0,
                (look.z / horizontalLook * horizontalSpeed - velocity.z) * 0.1);
        }
        return velocity.multiply(0.99, 0.98, 0.99);
    }

    private boolean paperWindowOk(long aheadMs) {
        long since = System.currentTimeMillis() + aheadMs - windowStart;
        return since < 220L || since >= 420L;
    }

    private boolean levelLookClear() {
        Vec3d eye = mc.player.getEyePos();
        Vec3d end = eye.add(Vec3d.fromPolar(plannedPitch, plannedYaw).multiply(6.0));
        BlockHitResult hit = mc.world.raycast(new RaycastContext(eye, end, ShapeType.OUTLINE,
            FluidHandling.SOURCE_ONLY, mc.player));
        return hit.getType() == Type.MISS;
    }

    private boolean pushPathClear(float yaw, float pitch) {
        ItemStack trident = mc.player.getInventory().getStack(tridentSlot);
        float strength = EnchantmentHelper.getTridentSpinAttackStrength(trident, mc.player);
        Vec3d after = mc.player.getVelocity().add(riptideImpulse(yaw, pitch, strength, mc.player.verticalCollision));
        double length = after.length();
        if (length < 0.001) return true;
        Vec3d direction = after.multiply(1.0 / length);
        double distance = length * 20.0 + 4.0;
        net.minecraft.util.math.Box box = mc.player.getBoundingBox();
        double x = (box.minX + box.maxX) * 0.5;
        double z = (box.minZ + box.maxZ) * 0.5;
        for (double y : new double[] {box.minY + 0.05, box.maxY - 0.05}) {
            Vec3d from = new Vec3d(x, y, z);
            BlockHitResult hit = mc.world.raycast(new RaycastContext(from, from.add(direction.multiply(distance)),
                ShapeType.COLLIDER, FluidHandling.NONE, mc.player));
            if (hit.getType() != Type.MISS) return false;
        }
        return true;
    }

    private void resetFloatTracker() {
        long now = System.currentTimeMillis();
        sentFloating = true;
        dipStarted = false;
        sentDipRun = 0;
        lastSentY = Double.NaN;
        lastMoveSentMs = lastSureMs = now;
        groundNearSinceMs = -1L;
    }

    private void markSure(long time) {
        if (time > lastSureMs) lastSureMs = time;
    }

    private double ticksSinceSure(long now) {
        return (now - lastSureMs) / 50.0;
    }

    private void trackSentMove(PlayerMoveC2SPacket packet) {
        long now = System.currentTimeMillis();
        boolean due = sentFloating && ticksSinceSure(now) >= 40.0;
        double dy = 0.0;
        if (packet.changesPosition()) {
            double y = packet.getY(lastSentY);
            if (!Double.isNaN(lastSentY)) dy = y - lastSentY;
            lastSentY = y;
        }

        double x = packet.getX(mc.player.getX());
        double y = Double.isNaN(lastSentY) ? mc.player.getY() : lastSentY;
        double z = packet.getZ(mc.player.getZ());
        if (!(dy < -0.0325) && !realBlocksAround(x, y, z)) {
            if (!sentFloating && now - lastMoveSentMs >= 100L) markSure(lastMoveSentMs);
            sentDipRun = 0;
            sentFloating = true;
            dipStarted = false;
        } else {
            sentDipRun++;
            if (sentDipRun == 1 && due) dipStarted = true;
            if (sentDipRun >= 2) {
                markSure(now);
                dipStarted = false;
            }
            sentFloating = false;
        }

        if (realGroundWithin(x, y, z, 1.5)) {
            if (groundNearSinceMs < 0L) groundNearSinceMs = now;
            else if (now - groundNearSinceMs >= 1600L) markSure(now - 1600L);
        } else {
            groundNearSinceMs = -1L;
        }
        lastMoveSentMs = now;
    }

    private boolean realBlocksAround(double x, double y, double z) {
        int x0 = MathHelper.floor(x - 0.3625);
        int x1 = MathHelper.floor(x + 0.3625);
        int z0 = MathHelper.floor(z - 0.3625);
        int z1 = MathHelper.floor(z + 0.3625);
        int y0 = MathHelper.floor(y - 0.6125);
        int y1 = MathHelper.floor(y + 1.8625);
        Mutable pos = new Mutable();
        for (int bx = x0; bx <= x1; bx++) {
            for (int by = y0; by <= y1; by++) {
                for (int bz = z0; bz <= z1; bz++) {
                    pos.set(bx, by, bz);
                    if (!mc.world.getBlockState(pos).isAir()) return true;
                }
            }
        }
        return false;
    }

    private boolean realGroundWithin(double x, double y, double z, double depth) {
        int x0 = MathHelper.floor(x - 0.3);
        int x1 = MathHelper.floor(x + 0.3);
        int z0 = MathHelper.floor(z - 0.3);
        int z1 = MathHelper.floor(z + 0.3);
        int y0 = MathHelper.floor(y - depth - 1.0);
        int y1 = MathHelper.floor(y);
        Mutable pos = new Mutable();
        for (int bx = x0; bx <= x1; bx++) {
            for (int bz = z0; bz <= z1; bz++) {
                for (int by = y1; by >= y0; by--) {
                    pos.set(bx, by, bz);
                    BlockState state = mc.world.getBlockState(pos);
                    if (state.isAir()) continue;
                    VoxelShape shape = state.getCollisionShape(mc.world, pos);
                    if (shape.isEmpty()) continue;
                    double top = by + shape.getMax(Axis.Y);
                    if (top <= y + 1.0E-6 && top >= y - depth) return true;
                }
            }
        }
        return false;
    }

    private boolean antiFloatDue() {
        long now = System.currentTimeMillis();
        return sentFloating ? ticksSinceSure(now) >= 40.0
            : dipStarted && sentDipRun == 1 && now - lastMoveSentMs < 100L;
    }

    private float pitchForVerticalSpeed(float yaw, double targetVerticalSpeed) {
        Vec3d velocity = mc.player.getVelocity();
        float bestPitch = 0.0f;
        double bestError = Double.MAX_VALUE;
        for (int i = 0; i <= 600; i++) {
            float pitch = -60.0f + i * 0.25f;
            double vertical = glideStep(velocity, yaw, pitch).y;
            double error = (vertical - targetVerticalSpeed) * (vertical - targetVerticalSpeed)
                + 1.0E-7 * Math.abs(pitch);
            if (error < bestError) {
                bestError = error;
                bestPitch = pitch;
            }
        }
        return bestPitch;
    }

    private float seekWaterBandPitch(float yaw, float preferredPitch) {
        Vec3d motion = mc.player.getVelocity();
        double preferredVy = glideStep(motion, yaw, preferredPitch).y;
        double y = mc.player.getY();
        float result = Float.NaN;
        double bestDifference = Double.POSITIVE_INFINITY;
        // Account for this steering tick followed by the downward preparation
        // tick. Integer + .995 puts the feet inside the support's water band.
        for (int level = MathHelper.floor(y) - 3; level <= MathHelper.floor(y) + 4; level++) {
            double wantedVy = (level + 0.995 - y + 0.0784) / 1.98;
            double difference = Math.abs(wantedVy - preferredVy);
            if (difference >= bestDifference) continue;
            float pitch = pitchForVerticalSpeed(yaw, wantedVy);
            Vec3d next = glideStep(motion, yaw, pitch);
            double nextBurstY = y + next.y + glideStep(next, yaw, 90.0f).y;
            if (Math.abs(next.y - wantedVy) < 0.04 && inWaterBand(nextBurstY)) {
                result = pitch;
                bestDifference = difference;
            }
        }
        return result;
    }

    private boolean setbackBackoffElapsed() {
        int backoff = setbackStreak >= 3 ? 40 : 3;
        return tick - lastSetbackTick > backoff;
    }

    private void clearPreparedPush() {
        pushPrepared = false;
        preparedTick = -1;
        preparedTridentSlot = -1;
        preparedTrident = ItemStack.EMPTY;
    }

    private static Vec3d riptideImpulse(float yaw, float pitch, float strength, boolean verticalCollision) {
        float yawRadians = yaw * ((float) Math.PI / 180.0f);
        float pitchRadians = pitch * ((float) Math.PI / 180.0f);
        float pitchCos = RiptideTrig.cos(pitchRadians);
        float x = -RiptideTrig.sin(yawRadians) * pitchCos;
        float y = -RiptideTrig.sin(pitchRadians);
        float z = RiptideTrig.cos(yawRadians) * pitchCos;
        float scale = strength / (float) Math.sqrt(x * x + y * y + z * z);
        return new Vec3d(x * scale, verticalCollision ? 0.0 : (double) y * scale, z * scale);
    }

    // Riptide prediction in the OpenBep reference uses Minecraft's legacy float
    // sine indexing. Vec3d.fromPolar uses a different calculation in 1.21.11.
    private static final class RiptideTrig {
        private static final float[] SINE = new float[1 << 16];

        static {
            for (int i = 0; i < SINE.length; i++) {
                SINE[i] = (float) Math.sin(i * Math.PI * 2.0 / SINE.length);
            }
        }

        private static float sin(float radians) {
            return SINE[(int) (radians * 10430.378f) & 0xffff];
        }

        private static float cos(float radians) {
            return SINE[(int) (radians * 10430.378f + 16384.0f) & 0xffff];
        }
    }

    private boolean chunksAheadLoaded() {
        int currentX = MathHelper.floor(mc.player.getX()) >> 4;
        int currentZ = MathHelper.floor(mc.player.getZ()) >> 4;
        if (!mc.world.getChunkManager().isChunkLoaded(currentX, currentZ)) return false;
        Vec3d velocity = mc.player.getVelocity();
        double horizontalSpeed = velocity.horizontalLength();
        if (horizontalSpeed < 0.001) return true;

        double lookAhead = MathHelper.clamp(horizontalSpeed * 16.0, 24.0, 48.0);
        double directionX = velocity.x / horizontalSpeed;
        double directionZ = velocity.z / horizontalSpeed;
        for (double fraction : new double[] {0.0, 0.5, 1.0}) {
            int chunkX = MathHelper.floor(mc.player.getX() + directionX * lookAhead * fraction) >> 4;
            int chunkZ = MathHelper.floor(mc.player.getZ() + directionZ * lookAhead * fraction) >> 4;
            if (!mc.world.getChunkManager().isChunkLoaded(chunkX, chunkZ)) return false;
        }
        return true;
    }

    private void planPushRotation(int verticalInput) {
        float yaw = mc.player.getYaw();
        int side = (mc.options.rightKey.isPressed() ? 1 : 0) - (mc.options.leftKey.isPressed() ? 1 : 0);
        int forward = (autoForward.get() || mc.options.forwardKey.isPressed() ? 1 : 0)
            - (mc.options.backKey.isPressed() ? 1 : 0);
        if (side != 0 || forward != 0) yaw += (float) Math.toDegrees(Math.atan2(side, forward));

        double altitudeError = altitudeTarget - mc.player.getY();
        double verticalSpeed = mc.player.getVelocity().y;
        float pitch;
        if (verticalInput < 0 || altitudeError < -2.0) pitch = 15.0f;
        else if (verticalInput > 0 || altitudeError > 2.0) pitch = -15.0f;
        else if (verticalSpeed > 0.2) pitch = 5.0f;
        else if (verticalSpeed < -0.2) pitch = -3.0f;
        else pitch = 0.0f;

        pushYaw = yaw;
        pushPitch = pitch;
        steeringYaw = yaw;
        steeringPitch = antiFloatDue() ? pitchForVerticalSpeed(yaw, -0.06) : pitch;
    }

    private void attemptTakeoff() {
        if (debugLog.get()) trace().takeoffAttempt(tick);
        if (!mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) return;
        if (mc.player.isOnGround()) {
            airborneTicks = 0;
            if (debugLog.get()) trace().takeoffAction("jump");
            mc.player.jump();
        } else if (!mc.player.isTouchingWater() && !mc.player.hasVehicle() && ++airborneTicks >= 2
            && mc.player.checkGliding()) {
            if (debugLog.get()) trace().takeoffAction("request_start_fall_flying");
            mc.getNetworkHandler().sendPacket(new ClientCommandC2SPacket(
                mc.player, ClientCommandC2SPacket.Mode.START_FALL_FLYING));
            altitudeTarget = mc.player.getY() + 30.0;
        }
    }

    private void restoreRotation() {
        if (!rotationChanged || mc.player == null) return;
        mc.player.setYaw(restoreYaw);
        mc.player.setPitch(restorePitch);
        rotationChanged = false;
    }

    private void restoreServerSelection() {
        if (restoreServerSlot < 0) return;
        int slot = mc.player != null ? mc.player.getInventory().getSelectedSlot() : restoreServerSlot;
        ServerSlot.get().select(slot);
        restoreServerSlot = -1;
        // The support transaction ends after the push or an abort. Do not let
        // the next burst extend a previous transaction's pending ping replies.
        releasePingHold();
    }

    private void releaseTickEnd() {
        if (!tickEndHeld || mc.getNetworkHandler() == null) return;
        tickEndHeld = false;
        sendingTickEnd = true;
        try {
            mc.getNetworkHandler().sendPacket(ClientTickEndC2SPacket.INSTANCE);
        } finally {
            sendingTickEnd = false;
        }
    }

}
