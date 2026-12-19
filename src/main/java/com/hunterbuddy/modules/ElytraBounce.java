package com.hunterbuddy.modules;

import baritone.api.BaritoneAPI;
import baritone.api.pathing.goals.GoalBlock;
import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.modules.regear.util.BaritoneHelper;
import com.hunterbuddy.modules.regear.util.Utils;
import com.hunterbuddy.util.GliderSwap;
import com.hunterbuddy.util.PlanSlot;
import com.hunterbuddy.util.BounceHazards;
import com.hunterbuddy.util.BounceProbe;
import com.hunterbuddy.util.HopPlanner;
import com.hunterbuddy.util.BaritoneStallReplan;
import com.hunterbuddy.util.SwapWindow;
import java.util.ArrayDeque;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import meteordevelopment.meteorclient.events.entity.player.SendMovementPacketsEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent.Receive;
import meteordevelopment.meteorclient.events.world.ChunkDataEvent;
import meteordevelopment.meteorclient.events.world.PlaySoundEvent;
import meteordevelopment.meteorclient.events.world.TickEvent.Pre;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WVerticalList;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import meteordevelopment.meteorclient.settings.BoolSetting.Builder;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.player.ChestSwap;
import meteordevelopment.meteorclient.utils.network.MeteorExecutor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundBlockChangedAckPacket;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public class ElytraBounce extends Module {
   private final SettingGroup sgGeneral = this.settings.getDefaultGroup();
   private final SettingGroup sgObstaclePasser = this.settings.createGroup("Obstacle Passer");
   private final SettingGroup sgHazards = this.settings.createGroup("Hazards");
   private final Setting<Boolean> bounce = this.sgGeneral
      .add(new Builder().name("bounce").description("Automatically does bounce efly.").defaultValue(true).build());
   private final Setting<Boolean> lockPitch = this.sgGeneral
      .add(
         new Builder().name("lock-pitch").description("Whether to lock your pitch when bounce is enabled.")
                  .defaultValue(true)
               .visible(this.bounce::get)
            .build()
      );
   private final Setting<Boolean> solvePitch = this.sgGeneral
      .add(
         new Builder().name("solve-pitch")
                     .description(
                        "Computes the pitch that gives the highest bounce speed rather than holding a fixed angle. The result depends on the room above your head, and gains are largest under a low ceiling."
                     ).defaultValue(true)
               .visible(() -> (Boolean)this.bounce.get() && (Boolean)this.lockPitch.get())
               .build()
      );
   private final Setting<Double> pitch = this.sgGeneral
      .add(
         new meteordevelopment.meteorclient.settings.DoubleSetting.Builder()
                     .name("pitch")
                  .description("The pitch to set when bounce is enabled.")
               .defaultValue(90.0)
               .sliderRange(-90.0, 90.0)
               .visible(() -> (Boolean)this.bounce.get() && (Boolean)this.lockPitch.get() && !(Boolean)this.solvePitch.get())
               .build()
      );
   private final Setting<Boolean> pitchPerTick = this.sgGeneral
      .add(new Builder().name("pitch-per-tick")
         .description("Allow solve-pitch to use a different angle on each tick of a hop instead of one angle for the whole hop.")
         .defaultValue(true)
         .visible(() -> this.solvePitch.get() && this.lockPitch.get())
         .build());
   private final Setting<Integer> pauseAfterSetback = this.sgGeneral
      .add(
         new meteordevelopment.meteorclient.settings.IntSetting.Builder()
                     .name("pause-after-setback")
                  .description("How many ticks bouncing stays off once the server moves you back. With 1, a single tick is skipped and the jump and re-deploy come back on the following one. 0 turns the pause off; the client-side gliding reset happens regardless.")
               .defaultValue(1)
               .min(0)
               .sliderMax(40)
               .visible(this.bounce::get)
               .build()
      );
   private final Setting<Boolean> holdGlideClear = this.sgGeneral
      .add(
         new Builder().name("hold-glide-clear")
                     .description(
                        "Answers the server's ping packets itself and holds a glide clear until the first tick the re-deploy is free, instead of letting vanilla apply it (and answer its ping) the moment it arrives. The tick a clear lands on decides how much of the bounce it costs: full ground friction if it lands on the jump tick, air friction if it lands mid-hop, nothing if it lands exactly on the tick the next takeoff departs anyway. Off falls back to letting clears and pings through as they arrive, same as before this setting existed."
                     ).defaultValue(true)
               .visible(this.bounce::get)
               .build()
      );
   private final Setting<Integer> clearHoldCap = this.sgGeneral
      .add(
         new meteordevelopment.meteorclient.settings.IntSetting.Builder()
                     .name("clear-hold-cap")
                  .description("Ticks a held clear waits for a free re-deploy tick before being applied anyway, whether or not one has come up. Bounded so a clear held behind an obstacle pass, a pause, or getting stuck doesn't sit in a frozen transaction indefinitely.")
               .defaultValue(10)
               .min(2)
               .sliderMax(20)
               .visible(this.holdGlideClear::get)
               .build()
      );
   private final Setting<Boolean> lockYaw = this.sgGeneral
      .add(
         new Builder().name("lock-yaw").description("Whether to lock your yaw when bounce is enabled.")
                  .defaultValue(false)
               .visible(this.bounce::get)
            .build()
      );
   private final Setting<Boolean> freePitch = this.sgGeneral
      .add(
         new Builder().name("free-pitch")
                     .description(
                        "Allows you to freely move your camera pitch without affecting bounce. Server pitch stays locked for bouncing while camera pitch is independent, letting you look ahead."
                     ).defaultValue(true)
               .visible(() -> (Boolean)this.bounce.get() && (Boolean)this.lockPitch.get())
               .build()
      );
   private final Setting<Boolean> useCustomYaw = this.sgGeneral
      .add(
         new Builder().name("use-custom-yaw")
                     .description(
                        "Enable this if you want to use a yaw that isn't a factor of 45. WARNING: This effects the baritone goal for obstacle passer, use the default Rotations module if you only want a different yawlock."
                     ).defaultValue(false)
               .visible(this.bounce::get)
            .build()
      );
   private final Setting<Double> yaw = this.sgGeneral
      .add(
         new meteordevelopment.meteorclient.settings.DoubleSetting.Builder()
                     .name("yaw")
                  .description(
                     "The yaw to set when bounce is enabled. This is auto set to the closest 45 deg angle to you unless Use Custom Yaw is enabled. WARNING: This effects the baritone goal for obstacle passer, use the default Rotations module if you only want a different yawlock."
                  ).defaultValue(270.0)
               .sliderRange(0.0, 359.0)
               .visible(() -> (Boolean)this.bounce.get() && (Boolean)this.useCustomYaw.get())
               .build()
      );
   private final Setting<Boolean> highwayObstaclePasser = this.sgObstaclePasser
      .add(
         new Builder().name("highway-obstacle-passer").description("Uses baritone to pass obstacles.")
                  .defaultValue(true)
               .visible(this.bounce::get)
            .build()
      );
   private final Setting<Boolean> awayFromStartPos = this.sgObstaclePasser
      .add(
         new Builder().name("away-from-start-position")
                     .description(
                        "If true, will go away from the start position instead of towards it. The start position is automatically set to your position when the module is activated."
                     ).defaultValue(true)
               .visible(() -> (Boolean)this.bounce.get() && (Boolean)this.highwayObstaclePasser.get())
               .build()
      );
   private final Setting<Double> distance = this.sgObstaclePasser
      .add(
         new meteordevelopment.meteorclient.settings.DoubleSetting.Builder()
                     .name("distance")
                  .description("The distance to set the baritone goal for path realignment.")
               .defaultValue(10.0)
               .visible(() -> (Boolean)this.bounce.get() && (Boolean)this.highwayObstaclePasser.get())
               .build()
      );
   private final Setting<Boolean> avoidPortalTraps = this.sgObstaclePasser
      .add(
         new Builder().name("avoid-portal-traps")
                     .description("Will attempt to detect portal traps on chunk load and avoid them.")
                  .defaultValue(false)
               .visible(() -> (Boolean)this.bounce.get() && (Boolean)this.highwayObstaclePasser.get())
               .build()
      );
   private final Setting<Double> portalAvoidDistance = this.sgObstaclePasser
      .add(
         new meteordevelopment.meteorclient.settings.DoubleSetting.Builder()
                     .name("portal-avoid-distance")
                  .description("The distance to a portal trap where the obstacle passer will takeover and go around it.")
               .defaultValue(20.0)
               .min(0.0)
               .sliderMax(50.0)
               .visible(() -> (Boolean)this.bounce.get() && (Boolean)this.highwayObstaclePasser.get() && (Boolean)this.avoidPortalTraps.get())
               .build()
      );
   private final Setting<Integer> portalScanWidth = this.sgObstaclePasser
      .add(
         new meteordevelopment.meteorclient.settings.IntSetting.Builder()
                        .name("portal-scan-width")
                     .description("The width on the axis of the highway that will be scanned for portal traps.")
                  .defaultValue(5)
               .min(3)
               .sliderMax(10)
               .visible(() -> (Boolean)this.bounce.get() && (Boolean)this.highwayObstaclePasser.get() && (Boolean)this.avoidPortalTraps.get())
               .build()
      );
   private final Setting<Boolean> stopNearEntities = this.sgHazards
      .add(new Builder().name("stop-near-entities").description("Turns the module off when a hazard entity is near.").defaultValue(true).build());
   private final Setting<Set<EntityType<?>>> hazardEntities = this.sgHazards
      .add(
         new meteordevelopment.meteorclient.settings.EntityTypeListSetting.Builder()
            .name("hazard-entities")
            .description("The entities that stop the module when they are within range.")
            .defaultValue(EntityTypes.WARDEN, EntityTypes.TNT_MINECART, EntityTypes.TNT)
            .visible(() -> (Boolean)this.stopNearEntities.get())
            .build()
      );
   private final Setting<Double> hazardRange = this.sgHazards
      .add(
         new meteordevelopment.meteorclient.settings.DoubleSetting.Builder()
            .name("hazard-range")
            .description("The distance ahead at which a hazard entity stops the module. Limited by the server entity tracking distance, often 48 for monsters and 32 for minecarts and TNT.")
            .defaultValue(96.0)
            .min(4.0)
            .sliderMax(128.0)
            .visible(() -> (Boolean)this.stopNearEntities.get())
            .build()
      );
   private final Setting<Double> hazardWidth = this.sgHazards
      .add(
         new meteordevelopment.meteorclient.settings.DoubleSetting.Builder()
            .name("hazard-width")
            .description("The sideways distance from the bounce heading within which a hazard entity counts.")
            .defaultValue(16.0)
            .min(2.0)
            .sliderMax(48.0)
            .visible(() -> (Boolean)this.stopNearEntities.get())
            .build()
      );
   private final Setting<Double> hazardHeight = this.sgHazards
      .add(
         new meteordevelopment.meteorclient.settings.DoubleSetting.Builder()
            .name("hazard-height")
            .description("The vertical distance from you within which a hazard entity counts.")
            .defaultValue(12.0)
            .min(2.0)
            .sliderMax(48.0)
            .visible(() -> (Boolean)this.stopNearEntities.get())
            .build()
      );
   private final Setting<Boolean> logDurability = this.sgGeneral
      .add(
         new Builder().name("log-flight")
                  .description("Writes to the game log: one line every time the elytra's durability actually moves, and one every five seconds of gliding with the fastest speed reached against what the solver predicted. Nothing new to open, it goes into latest.log with the rest.")
               .defaultValue(true)
            .build()
      );
   private final Setting<Boolean> fakeFly = this.sgGeneral
      .add(
         new Builder().name("chestplate-fakefly")
                  .description("Bounces with a chest piece worn and the glider in a hand: each re-deploy swaps the glider in, sends the glide start and swaps the chest piece back inside one tick, so the glider is never worn across a landing and never loses durability. Needs the pair — a glider and a chest piece, one worn and the other in either hand; stops and says why once when it's missing, and resumes on its own once it's back.")
               .defaultValue(false)
            .build()
      );
   private final Setting<Boolean> toggleElytra = this.sgGeneral
      .add(
         new Builder().name("toggle-elytra")
                     .description("Equips an elytra on activate, and a chestplate on deactivate.")
                  .defaultValue(false)
               .visible(() -> !(Boolean)this.fakeFly.get())
               .build()
      );
   private int lastDurability = -1;
   private double peakSpeed = 0.0;
   private int speedWindowTicks = 0;
   private boolean startSprinting;
   private BlockPos portalTrap = null;
   private boolean paused = false;
   private volatile int rubberBandCooldown = 0;

   private int airTicks;
   private volatile HopPlanner.Route activeRoute;
   private final PlanSlot<RouteKey, HopPlanner.Route> routeSlot = new PlanSlot<>();
   private volatile RouteKey routeKey;

   private double measuredRoom = -1.0;

   private double expectedSpeed = 0.0;

   private int roomCheckDelay = 0;

   private final java.util.Queue<net.minecraft.network.protocol.common.ClientboundPingPacket> glideClearPingQueue = new java.util.concurrent.ConcurrentLinkedQueue<>();

   private final java.util.Queue<net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket> heldClears = new java.util.concurrent.ConcurrentLinkedQueue<>();

   private volatile long heldSince = 0L;

   private int jumpTick = 0;
   private boolean wasOnGroundLastTick = true;

   private boolean jumpHeldLastTick = false;

   private boolean forcePressThisTick = false;

   private InteractionHand fakeFlyBurstHand = null;
   private int fakeFlyPendingSequence = -1;
   private long fakeFlyAckedAt = -1L;
   private int fakeFlySentSequence = -1;
   private long fakeFlySentAge = Long.MIN_VALUE / 2;
   private int fakeFlyServerSequence = -1;
   private boolean fakeFlyDesynced = false;
   private boolean fakeFlyArmedForSend = false;
   private String fakeFlyBlockedReason = null;
   private boolean fakeFlyPairReady = true;
   private volatile boolean fakeFlyLastSentOnGround = true;
   private volatile boolean fakeFlyPrevSentOnGround = true;
   private volatile long fakeFlyLastStartAge = Long.MIN_VALUE / 2;
   private long mealPreparedAge = Long.MIN_VALUE / 2;
   private boolean mealPause;
   private net.minecraft.client.player.LocalPlayer timerPlayer;

   private volatile int tickCount;
   private final ArrayDeque<Integer> pendingPongs = new ArrayDeque<>();
   private SwapWindow pendingSwap;
   private final AtomicInteger teleports = new AtomicInteger();
   private final AtomicInteger grimSetbacks = new AtomicInteger();
   private final AtomicInteger clearsPlaced = new AtomicInteger();
   private final AtomicInteger clearsLetGo = new AtomicInteger();

   private boolean jumpHeld = false;

   private volatile boolean realGliding = false;

   private boolean elytraToggled = false;
   private Vec3 lastUnstuckPos;
   private int stuckTimer = 0;
   private int targetY = 120;
   private BlockPos startPos = new BlockPos(0, 0, 0);
   public float cameraPitch;
   private final double maxDistance = 80.0;
   private BlockPos tempPath = null;
   private final BaritoneStallReplan stallReplan = new BaritoneStallReplan("ElytraBounce");
   private boolean waitingForChunksToLoad;

   public ElytraBounce() {
      super(HunterBuddyAddon.HUNT_CATEGORY, "ElytraBounce", "Elytra fly with some more features.");
   }

   @EventHandler
   private void onReceivePacket(Receive event) {
      this.probeReceive(event.packet);
      if (event.packet instanceof ClientboundContainerSetContentPacket inventory && inventory.containerId() == 0) {
         this.fakeFlyPendingSequence = -1;
         this.fakeFlyAckedAt = -1L;
         this.fakeFlyDesynced = false;
      }
      if (this.fakeFlyPendingSequence >= 0
         && this.mc.player != null
         && event.packet instanceof ClientboundBlockChangedAckPacket ack
         && ack.sequence() >= this.fakeFlyPendingSequence) {
         this.fakeFlyAckedAt = this.mc.player.tickCount;
      }
      if (event.packet instanceof ClientboundBlockChangedAckPacket ack) {
         int sequence = ack.sequence();
         this.mc.execute(() -> this.fakeFlyServerSequence = sequence);
      }
      if (event.packet instanceof ClientboundPlayerPositionPacket) {
         this.teleports.incrementAndGet();
         if (this.enabled() && this.bounce.get() && this.realGliding) {
            this.grimSetbacks.incrementAndGet();
         }
         this.releaseHeldGlideState();
         this.rubberBandCooldown = this.pauseAfterSetback.get();
         this.realGliding = false;
         if (this.mc.player != null) this.mc.player.stopFallFlying();
      } else if (event.packet instanceof net.minecraft.network.protocol.game.ClientboundRespawnPacket
         || event.packet instanceof net.minecraft.network.protocol.common.ClientboundDisconnectPacket) {
         this.releaseHeldGlideState();
         this.routeSlot.invalidate();
         this.activeRoute = null;
         this.routeKey = null;
         this.realGliding = false;
      } else if (event.packet instanceof net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket velocity
         && this.mc.player != null && velocity.getId() == this.mc.player.getId()) {
         this.releaseHeldGlideState();
      } else if (event.packet instanceof net.minecraft.network.protocol.game.ClientboundExplodePacket explosion
         && explosion.playerKnockback().isPresent()) {
         this.releaseHeldGlideState();
      } else if (this.handleGlideClearPacket(event)) {
         return;
      } else if (event.packet instanceof ClientboundContainerClosePacket) {
         event.cancel();
      }
   }

   @EventHandler
   private void onSendPacket(meteordevelopment.meteorclient.events.packets.PacketEvent.Send event) {
      this.probeSend(event.packet);
      if (this.fakeFlyArmedForSend && event.packet instanceof ServerboundUseItemPacket interact) {
         this.fakeFlyPendingSequence = interact.getSequence();
         this.fakeFlyAckedAt = -1L;
         this.fakeFlySentSequence = interact.getSequence();
         this.fakeFlySentAge = this.mc.player.tickCount;
      }
      if (event.packet instanceof net.minecraft.network.protocol.game.ServerboundMovePlayerPacket move) {
         this.fakeFlyPrevSentOnGround = this.fakeFlyLastSentOnGround;
         this.fakeFlyLastSentOnGround = move.isOnGround();
      }
      if (this.mc.player != null
         && event.packet instanceof ServerboundPlayerCommandPacket command
         && command.getAction() == ServerboundPlayerCommandPacket.Action.START_FALL_FLYING) {
         this.fakeFlyLastStartAge = this.mc.player.tickCount;
      }
   }

   private void watchSpeed() {
      if (!(Boolean)this.logDurability.get() || this.mc.player == null) {
         return;
      }

      if (!this.mc.player.isFallFlying()) {
         return;
      }

      double speed = this.mc.player.getDeltaMovement().horizontalDistance() * 20.0;
      if (speed > this.peakSpeed) {
         this.peakSpeed = speed;
      }

      if (++this.speedWindowTicks >= 100) {
         this.speedWindowTicks = 0;
         HunterBuddyAddon.LOG
            .info(
               String.format(
                  java.util.Locale.ROOT,
                  "[ElytraBounce speed] peak=%.1f b/s (%.0f km/h) predicted=%.1f b/s headroom=%.2f pitch=%.1f",
                  this.peakSpeed,
                  this.peakSpeed * 3.6,
                  this.solvePitch.get() && this.activeRoute != null && !(this.measuredRoom >= 0.0 && this.measuredRoom < 1.2)
                     ? this.expectedSpeed : 0.0,
                  this.measuredRoom,
                  this.bouncePitch()
               )
            );
         this.peakSpeed = 0.0;
      }
   }

   private void logGliderWear() {
      if (!(Boolean)this.logDurability.get() || this.mc.player == null) {
         return;
      }

      ItemStack glider = ItemStack.EMPTY;
      if (isGlider(this.mc.player.getItemBySlot(EquipmentSlot.CHEST))) {
         glider = this.mc.player.getItemBySlot(EquipmentSlot.CHEST);
      } else if (isGlider(this.mc.player.getItemInHand(InteractionHand.MAIN_HAND))) {
         glider = this.mc.player.getItemInHand(InteractionHand.MAIN_HAND);
      } else if (isGlider(this.mc.player.getItemInHand(InteractionHand.OFF_HAND))) {
         glider = this.mc.player.getItemInHand(InteractionHand.OFF_HAND);
      }

      if (glider.isEmpty()) {
         return;
      }

      int left = glider.getMaxDamage() - glider.getDamageValue();
      if (left == this.lastDurability) {
         return;
      }

      int lost = this.lastDurability < 0 ? 0 : this.lastDurability - left;
      this.lastDurability = left;
      HunterBuddyAddon.LOG
         .info(
            String.format(
               java.util.Locale.ROOT,
               "[ElytraBounce durability] %d/%d lost=%d worn=%b fakefly=%b gliding=%b tick=%d",
               left,
               glider.getMaxDamage(),
               lost,
               isGlider(this.mc.player.getItemBySlot(EquipmentSlot.CHEST)),
               (Boolean)this.fakeFly.get(),
               this.mc.player.isFallFlying(),
               this.mc.player.tickCount
            )
         );
   }

   public void onActivate() {
      this.stallReplan.reset();
      this.lastDurability = -1;
      this.peakSpeed = 0.0;
      this.speedWindowTicks = 0;
      if (this.pendingSwap != null) this.pendingSwap.cancel();
      this.pendingSwap = null;
      this.routeSlot.invalidate();
      this.activeRoute = null;
      this.routeKey = null;
      this.airTicks = 0;
      this.tickCount = 0;
      synchronized (this.pendingPongs) {
         this.pendingPongs.clear();
      }
      this.teleports.set(0);
      this.grimSetbacks.set(0);
      this.clearsPlaced.set(0);
      this.clearsLetGo.set(0);
      if (this.mc.player != null && this.mc.level != null && !this.mc.player.getAbilities().mayfly) {
         this.startSprinting = this.mc.player.isSprinting();
         this.tempPath = null;
         this.portalTrap = null;
         this.paused = false;
         this.rubberBandCooldown = 0;
         this.measuredRoom = -1.0;
         this.expectedSpeed = 0.0;
         this.roomCheckDelay = 0;
         this.heldClears.clear();
         this.glideClearPingQueue.clear();
         this.heldSince = 0L;
         this.jumpTick = this.mc.player.tickCount;
         this.wasOnGroundLastTick = this.mc.player.onGround();
         this.jumpHeldLastTick = false;
         this.forcePressThisTick = false;
         this.fakeFlyBurstHand = null;
         this.fakeFlyPendingSequence = -1;
         this.fakeFlyAckedAt = -1L;
         this.fakeFlyDesynced = false;
         this.fakeFlyBlockedReason = null;
         this.fakeFlyPairReady = true;
         this.fakeFlyLastStartAge = Long.MIN_VALUE / 2;
         this.fakeFlyLastSentOnGround = true;
         this.fakeFlyPrevSentOnGround = true;
         this.realGliding = false;
         this.waitingForChunksToLoad = false;
         this.elytraToggled = false;
         this.lastUnstuckPos = this.mc.player.position();
         this.stuckTimer = 0;
         this.cameraPitch = this.mc.player.getXRot();
         if ((Boolean)this.bounce.get() && this.mc.player.position().multiply(1.0, 0.0, 1.0).length() >= 100.0) {
            if (!BaritoneHelper.hasElytraProcess() || BaritoneAPI.getProvider().getPrimaryBaritone().getElytraProcess().currentDestination() == null) {
               BaritoneAPI.getProvider().getPrimaryBaritone().getCustomGoalProcess().setGoal(null);
            }

            if ((Boolean)this.highwayObstaclePasser.get()) {
               this.startPos = this.mc.player.blockPosition();
               this.targetY = this.mc.player.getBlockY();
            } else {
               this.startPos = new BlockPos(0, 0, 0);
            }

            if (!(Boolean)this.useCustomYaw.get()) {
               if (!(this.mc.player.blockPosition().distSqr(this.startPos) < 10000.0) && (Boolean)this.highwayObstaclePasser.get()) {
                  BlockPos directionVec = this.mc.player.blockPosition().subtract(this.startPos);
                  double angle = Math.toDegrees(Math.atan2(-directionVec.getX(), directionVec.getZ()));
                  double angleNormalized = Utils.angleOnAxis(angle);
                  if (!(Boolean)this.awayFromStartPos.get()) {
                     angleNormalized += 180.0;
                  }

                  this.yaw.set(angleNormalized);
               } else {
                  double playerAngleNormalized = Utils.angleOnAxis(this.mc.player.getYRot());
                  this.yaw.set(playerAngleNormalized);
               }
            }
         }
      }
   }

   public void onDeactivate() {
      this.stallReplan.reset();
      BounceProbe.get().stop();
      if (this.pendingSwap != null) this.pendingSwap.cancel();
      this.pendingSwap = null;
      this.routeSlot.invalidate();
      this.activeRoute = null;
      this.routeKey = null;
      this.realGliding = false;
      this.jumpHeld = false;
      this.jumpHeldLastTick = false;
      this.releaseHeldGlideState();
      if (this.mc.player != null) {
         if (this.freePitch.get() && this.lockPitch.get() && this.bounce.get()) this.mc.player.setXRot(this.cameraPitch);
         if (this.bounce.get()
            && (!BaritoneHelper.hasElytraProcess() || BaritoneAPI.getProvider().getPrimaryBaritone().getElytraProcess().currentDestination() == null)) {
            BaritoneAPI.getProvider().getPrimaryBaritone().getCustomGoalProcess().setGoal(null);
         }
         this.mc.player.setSprinting(this.startSprinting);
         if (this.toggleElytra.get()
            && !(Boolean)this.fakeFly.get()
            && !this.mc.player.getItemBySlot(EquipmentSlot.CHEST).getItem().toString().contains("chestplate")) {
            this.deferSwap(() -> Modules.get().get(ChestSwap.class).swap());
         }
      }
   }

   @EventHandler
   private void onTick(Pre event) {
      this.tickCount++;
      if (this.mc.player == null || this.mc.level == null) {
         this.jumpHeld = false;
         this.routeSlot.invalidate();
         this.activeRoute = null;
         this.routeKey = null;
         this.releaseHeldGlideState();
         return;
      }
      if (this.mc.player != this.timerPlayer) {
         this.timerPlayer = this.mc.player;
         this.resetPlayerTimers();
      }
      if ((Boolean)this.stopNearEntities.get()) {
         float heading = (Boolean)this.lockYaw.get() ? ((Double)this.yaw.get()).floatValue() : this.mc.player.getYRot();
         Entity hazard = BounceHazards.nearest(
            this.mc.level,
            this.mc.player,
            Utils.yawToDirection(heading),
            this.hazardEntities.get(),
            this.hazardRange.get(),
            this.hazardWidth.get(),
            this.hazardHeight.get()
         );
         if (hazard != null) {
            this.info("Hazard near: %s at %d blocks, stopping.", hazard.getType().getDescription().getString(), Math.round(hazard.distanceTo(this.mc.player)));
            this.toggle();
            return;
         }
      }
      this.airTicks = this.mc.player.onGround() ? 0 : this.airTicks + 1;
      this.logGliderWear();
      this.watchSpeed();
      this.watchStats();
      if (SwapWindow.silent()) {
         this.mc.player.setSprinting(false);
         this.releaseHeldGlideState();
         return;
      }
      this.refreshRoute();
      this.serviceGlideClear();
      this.serviceFakeFlyBurst();
      this.decideJump();
      this.probeTick();
      if (this.rubberBandCooldown > 0) {
         this.rubberBandCooldown--;
         return;
      }
      if (this.mc.player != null && !this.mc.player.getAbilities().mayfly) {
         if ((Boolean)this.toggleElytra.get() && !(Boolean)this.fakeFly.get() && !this.elytraToggled) {
            if (!this.mc.player.getItemBySlot(EquipmentSlot.CHEST).getItem().equals(Items.ELYTRA)) {
               this.deferSwap(() -> Modules.get().get(ChestSwap.class).swap());
               return;
            } else {
               this.elytraToggled = true;
            }
         }

         if (this.enabled()) {

            this.mc.player.setSprinting(true);
         }

         if ((Boolean)this.bounce.get()) {
            if (this.tempPath != null && this.mc.player.blockPosition().distSqr(this.tempPath) < 500.0) {
               this.tempPath = null;
               BaritoneAPI.getProvider().getPrimaryBaritone().getCustomGoalProcess().setGoal(null);
            } else if (this.tempPath != null) {
               BaritoneAPI.getProvider().getPrimaryBaritone().getCustomGoalProcess().setGoalAndPath(new GoalBlock(this.tempPath));
               this.stallReplan.tick(this.mc);
               return;
            }

            if ((Boolean)this.highwayObstaclePasser.get() && BaritoneAPI.getProvider().getPrimaryBaritone().getCustomGoalProcess().getGoal() != null) {
               this.stallReplan.tick(this.mc);
               return;
            }

            if (this.mc.player.distanceToSqr(this.lastUnstuckPos) < 25.0) {
               this.stuckTimer++;
            } else {
               this.stuckTimer = 0;
               this.lastUnstuckPos = this.mc.player.position();
            }

            if ((Boolean)this.highwayObstaclePasser.get()
               && this.mc.player.position().length() > 100.0
               && (
                  this.mc.player.getY() < this.targetY
                     || this.mc.player.getY() > this.targetY + 2
                     || this.mc.player.horizontalCollision && !this.mc.player.minorHorizontalCollision
                     || this.portalTrap != null
                        && this.portalTrap.distSqr(this.mc.player.blockPosition())
                           < (Double)this.portalAvoidDistance.get() * (Double)this.portalAvoidDistance.get()
                     || this.waitingForChunksToLoad
                     || this.stuckTimer > 50
               )) {
               this.waitingForChunksToLoad = false;
               this.paused = true;
               BlockPos goal = this.mc.player.blockPosition();
               double currDistance = (Double)this.distance.get();
               if (this.portalTrap != null) {
                  currDistance += this.mc.player.position().distanceTo(Vec3.atCenterOf(this.portalTrap));
                  this.portalTrap = null;
                  this.info("Pathing around portal.", new Object[0]);
               }

               do {
                  if (currDistance > 80.0) {
                     this.tempPath = goal;
                     BaritoneAPI.getProvider().getPrimaryBaritone().getCustomGoalProcess().setGoalAndPath(new GoalBlock(goal));
                     return;
                  }

                  Vec3 unitYawVec = Utils.yawToDirection((Double)this.yaw.get());
                  Vec3 travelVec = this.mc.player.position().subtract(Vec3.atCenterOf(this.startPos));
                  double parallelCurrPosDot = travelVec.multiply(new Vec3(1.0, 0.0, 1.0)).dot(unitYawVec);
                  Vec3 parallelCurrPosComponent = unitYawVec.scale(parallelCurrPosDot);
                  Vec3 pos = Vec3.atCenterOf(this.startPos).add(parallelCurrPosComponent);
                  pos = Utils.positionInDirection(pos, (Double)this.yaw.get(), currDistance);
                  goal = new BlockPos((int)Math.floor(pos.x), this.targetY, (int)Math.floor(pos.z));
                  currDistance++;
                  if (this.mc.level.getBlockState(goal).getBlock() == Blocks.VOID_AIR) {
                     this.waitingForChunksToLoad = true;
                     return;
                  }
               } while (
                  !this.mc.level.getBlockState(goal.below()).isRedstoneConductor(this.mc.level, goal.below())
                     || this.mc.level.getBlockState(goal).getBlock() == Blocks.NETHER_PORTAL
                     || !this.mc.level.getBlockState(goal).isAir()
               );

               BaritoneAPI.getProvider().getPrimaryBaritone().getCustomGoalProcess().setGoalAndPath(new GoalBlock(goal));
            } else {
               this.paused = false;
               if (!this.enabled()) {
                  return;
               }

               if ((Boolean)this.lockYaw.get()) {
                  this.mc.player.setYRot(((Double)this.yaw.get()).floatValue());
               }

               if ((Boolean)this.lockPitch.get()) {
                  this.mc.player.setXRot(this.bouncePitch());
               }
            }
         }

         if (this.enabled()) {
            if (this.mc.player.onGround()) {

               this.realGliding = false;
            }

         }
      }
   }

   private void refreshRoute() {
      if (SwapWindow.silent()) return;
      var player = this.mc.player;
      var world = this.mc.level;
      boolean wanted = this.solvePitch.get() && this.bounce.get() && this.lockPitch.get();
      if (!wanted || player == null || world == null) {
         this.routeSlot.invalidate();
         this.activeRoute = null;
         this.routeKey = null;
         return;
      }
      if (this.roomCheckDelay == 0 && player.onGround()) {
         this.roomCheckDelay = 10;
         this.measuredRoom = HopPlanner.roomAbove(player, world);
         this.routeKey = new RouteKey(HopPlanner.Body.DEFAULT, this.measuredRoom, this.pitchPerTick.get());
      } else if (this.roomCheckDelay > 0) {
         this.roomCheckDelay--;
      }
      RouteKey previousKey = this.routeKey;
      if (previousKey == null) return;
      RouteKey key = new RouteKey(previousKey.body(), previousKey.room(), this.pitchPerTick.get());
      this.routeKey = key;
      this.routeSlot.update(player, world, key);
      HopPlanner.Route stored = this.routeSlot.plan(player, world, key);
      HopPlanner.Route current = this.activeRoute;
      if (stored != null) {
         this.activeRoute = stored;
      } else if (current != null && current.room < 1.2) {
         this.activeRoute = null;
      }
      if (this.activeRoute != null) this.expectedSpeed = this.activeRoute.speed;
      PlanSlot.Ticket<RouteKey> ticket = this.routeSlot.request();
      if (ticket == null) return;
      MeteorExecutor.execute(() -> {
         try {
            RouteKey wantedKey = ticket.key();
            HopPlanner.Route solved = HopPlanner.plan(wantedKey.room(), wantedKey.perTick(), wantedKey.body());
            this.mc.execute(() -> {
               boolean accepted = this.routeSlot.complete(ticket, solved);
               if (accepted && this.isActive() && this.mc.player == player && this.mc.level == world
                  && key.equals(this.routeKey) && !SwapWindow.silent()) {
                  this.activeRoute = solved;
                  this.expectedSpeed = solved.speed;
               }
            });
         } catch (RuntimeException e) {
            this.mc.execute(() -> {
               if (this.routeSlot.fail(ticket) && this.isActive()) this.warning("Could not solve bounce pitch: %s", e.getMessage());
            });
         }
      });
   }

   private boolean routeUsable() {
      boolean tightRoom = this.measuredRoom >= 0.0 && this.measuredRoom < 1.2;
      return this.solvePitch.get() && this.activeRoute != null && !tightRoom;
   }

   private float bouncePitch() {
      HopPlanner.Route route = this.activeRoute;
      if (route != null && this.routeUsable()) return route.angleAt(this.airTicks);
      return this.pitch.get().floatValue();
   }

   @Override
   public String getInfoString() {
      if (!this.bounce.get() || !this.lockPitch.get()) return null;
      HopPlanner.Route route = this.activeRoute;
      return route != null && this.routeUsable()
         ? String.format(java.util.Locale.ROOT, "%.0f b/s @ %.0f-%.0f°", route.speed, route.lowestPitch(), route.highestPitch())
         : String.format(java.util.Locale.ROOT, "%.0f° fixed", this.pitch.get());
   }

   private boolean isFreeTick() {
      if (this.mc.player == null) return false;
      return !this.mc.player.onGround()
         && this.mc.player.tickCount >= this.jumpTick + 1
         && !this.jumpHeldLastTick;
   }

   private void serviceGlideClear() {
      if (this.mc.player == null || !(Boolean)this.bounce.get() || !(Boolean)this.holdGlideClear.get() || !this.enabled()) {
         this.releaseHeldGlideState();
         return;
      }

      long age = this.mc.player.tickCount;
      boolean free = this.isFreeTick();

      if (!this.heldClears.isEmpty()) {
         if (free || age - this.heldSince >= (Integer)this.clearHoldCap.get()) {
            BounceProbe.get().line("RELEASE-CLEAR", "held=" + (age - this.heldSince) + " free=" + free);
            this.releaseHeldGlideState();

            this.realGliding = this.mc.player.isFallFlying();
            this.forcePressThisTick = true;
         } else {
            BounceProbe.get().line("HOLD-CLEAR", "since=" + (age - this.heldSince));
         }
      } else {

         net.minecraft.client.multiplayer.ClientPacketListener handler = this.mc.getConnection();
         if (handler != null) {
            net.minecraft.network.protocol.common.ClientboundPingPacket ping;
            while ((ping = this.glideClearPingQueue.poll()) != null) {
               this.applyPacket(handler, ping);
            }
         }
      }
   }

   private boolean handleGlideClearPacket(Receive event) {
      if (this.mc.player == null || !this.bounce.get() || !this.holdGlideClear.get()) return false;
      if (event.packet instanceof net.minecraft.network.protocol.common.ClientboundPingPacket ping) {
         synchronized (this.pendingPongs) {
            if (!this.heldClears.isEmpty()) {
               this.pendingPongs.addLast(ping.getId());
            } else {
               this.glideClearPingQueue.add(ping);
            }
         }
         event.cancel();
         return true;
      }
      if (event.packet instanceof net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket tracker
         && tracker.id() == this.mc.player.getId() && this.mc.player.isFallFlying()) {
         for (net.minecraft.network.syncher.SynchedEntityData.DataValue<?> entry : tracker.packedItems()) {
            if (entry.id() == 0 && entry.value() instanceof Byte flags && (flags & 0x80) == 0) {
               synchronized (this.pendingPongs) {
                  if (this.heldClears.isEmpty()) this.heldSince = this.mc.player.tickCount;
                  this.heldClears.add(tracker);
                  net.minecraft.network.protocol.common.ClientboundPingPacket queued;
                  while ((queued = this.glideClearPingQueue.poll()) != null) this.pendingPongs.addLast(queued.getId());
               }
               this.clearsPlaced.incrementAndGet();
               event.cancel();
               return true;
            }
         }
      }
      return false;
   }

   private void releaseHeldGlideState() {
      net.minecraft.client.multiplayer.ClientPacketListener handler = this.mc.getConnection();
      synchronized (this.pendingPongs) {
         if (handler == null) {
            this.pendingPongs.clear();
            this.heldClears.clear();
            this.glideClearPingQueue.clear();
            this.heldSince = 0L;
            return;
         }
         while (!this.pendingPongs.isEmpty()) {
            int id = this.pendingPongs.removeFirst();
            if (this.mc.isSameThread()) {
               handler.send(new net.minecraft.network.protocol.common.ServerboundPongPacket(id));
            } else {
               this.applyPacket(handler, new net.minecraft.network.protocol.common.ClientboundPingPacket(id));
            }
         }
         net.minecraft.network.protocol.common.ClientboundPingPacket ping;
         while ((ping = this.glideClearPingQueue.poll()) != null) this.applyPacket(handler, ping);
         net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket clear;
         while ((clear = this.heldClears.poll()) != null) {
            this.applyPacket(handler, clear);
            this.clearsLetGo.incrementAndGet();
         }
         this.heldSince = 0L;
      }
   }

   private <T extends net.minecraft.network.PacketListener> void applyPacket(T listener, net.minecraft.network.protocol.Packet<T> packet) {
      if (this.mc.isSameThread()) {
         packet.handle(listener);
      } else {
         this.mc.packetProcessor().scheduleIfPossible(listener, packet);
      }
   }

   private static boolean isGlider(ItemStack stack) {
      return !stack.isEmpty() && LivingEntity.canGlideUsing(stack, EquipmentSlot.CHEST);
   }

   private static boolean isChestPiece(ItemStack stack) {
      if (stack.isEmpty()) return false;
      Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
      return equippable != null && equippable.slot() == EquipmentSlot.CHEST && !isGlider(stack);
   }

   private InteractionHand fakeFlyReadyHand() {
      ItemStack worn = this.mc.player.getItemBySlot(EquipmentSlot.CHEST);
      ItemStack main = this.mc.player.getItemInHand(InteractionHand.MAIN_HAND);
      ItemStack off = this.mc.player.getItemInHand(InteractionHand.OFF_HAND);
      InteractionHand handGlider = isGlider(main) ? InteractionHand.MAIN_HAND : (isGlider(off) ? InteractionHand.OFF_HAND : null);

      if (!isChestPiece(worn) || handGlider == null) {
         this.reportFakeFlyBlocked("chestplate-fakefly needs a glider and a chest piece, one worn and the other in a hand");
         return null;
      }

      if (EnchantmentHelper.has(worn, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE) && !this.mc.player.isCreative()) {
         this.reportFakeFlyBlocked("chest piece has Curse of Binding");
         return null;
      }

      ItemStack glider = handGlider == InteractionHand.MAIN_HAND ? main : off;
      if (glider.nextDamageWillBreak()) {
         this.reportFakeFlyBlocked("elytra is spent");
         return null;
      }

      this.fakeFlyBlockedReason = null;
      return handGlider;
   }

   private void reportFakeFlyBlocked(String reason) {
      if (reason.equals(this.fakeFlyBlockedReason)) return;
      this.fakeFlyBlockedReason = reason;
      this.info(reason, new Object[0]);
   }

   private void serviceFakeFlyBurst() {
      if (this.mc.player == null || !(Boolean)this.bounce.get() || !(Boolean)this.fakeFly.get() || !this.enabled()) {
         this.fakeFlyPendingSequence = -1;
         this.fakeFlyAckedAt = -1L;
         this.fakeFlyDesynced = false;
         this.fakeFlyBurstHand = null;
         this.fakeFlyPairReady = true;
         return;
      }

      long age = this.mc.player.tickCount;

      boolean meal = this.mealInProgress() || age - this.mealPreparedAge <= 20L;
      if (meal != this.mealPause) {
         this.mealPause = meal;
         HunterBuddyAddon.LOG.info(meal ? "[ElytraBounce fakefly] paused for a meal" : "[ElytraBounce fakefly] resumed after the meal");
      }
      if (meal) {
         this.fakeFlyPairReady = true;
         return;
      }

      if (this.fakeFlyPendingSequence >= 0 && this.fakeFlyAckedAt >= 0 && age > this.fakeFlyAckedAt) {
         this.fakeFlyPendingSequence = -1;
         this.fakeFlyAckedAt = -1L;
         this.fakeFlyDesynced = true;
      }

      if (this.fakeFlyDesynced) {
         this.fakeFlyPairReady = false;
         this.reportFakeFlyBlocked("the server refused the chest swap, right-click the item in your hand to resync");
         return;
      }

      ItemStack worn = this.mc.player.getItemBySlot(EquipmentSlot.CHEST);

      if (isGlider(worn)) {
         this.fakeFlyPairReady = true;
         this.fakeFlyBlockedReason = null;

         if (this.fakeFlySentSequence > this.fakeFlyServerSequence && age - this.fakeFlySentAge < 10L) {
            BounceProbe.get().line("FAKEFLY-WAIT", "reason=ack");
            return;
         }

         if (age % 2L != 0L) return;

         ItemStack main = this.mc.player.getItemInHand(InteractionHand.MAIN_HAND);
         ItemStack off = this.mc.player.getItemInHand(InteractionHand.OFF_HAND);
         InteractionHand chestHand = isChestPiece(main) ? InteractionHand.MAIN_HAND : (isChestPiece(off) ? InteractionHand.OFF_HAND : null);

         if (chestHand != null) {
            this.swapFakeFlyHand(chestHand);
         } else if (this.mc.player.onGround()) {
            int slot = -1;
            for (int i = 0; i < 9; i++) {
               if (isChestPiece(this.mc.player.getInventory().getItem(i))) {
                  slot = i;
                  break;
               }
            }

            if (slot >= 0) {
               this.mc.player.getInventory().setSelectedSlot(slot);
               this.swapFakeFlyHand(InteractionHand.MAIN_HAND);
            } else {
               this.reportFakeFlyBlocked("chest piece must be in the hotbar");
            }
         }

         return;
      }

      if (isChestPiece(worn) && this.mc.player.onGround()
         && !isGlider(this.mc.player.getItemInHand(InteractionHand.MAIN_HAND)) && !isGlider(this.mc.player.getItemInHand(InteractionHand.OFF_HAND))) {
         for (int i = 0; i < 9; i++) {
            ItemStack candidate = this.mc.player.getInventory().getItem(i);
            if (isGlider(candidate) && !candidate.nextDamageWillBreak()) {
               this.mc.player.getInventory().setSelectedSlot(i);
               break;
            }
         }
      }

      InteractionHand gliderHand = this.fakeFlyReadyHand();
      this.fakeFlyPairReady = gliderHand != null;
      if (gliderHand == null) return;

      if (!this.isFreeTick() || this.mc.player.isFallFlying()) return;

      if (!this.fakeFlyPrevSentOnGround && !this.fakeFlyLastSentOnGround) {
         if (age - this.fakeFlyLastStartAge < 2L) {
            BounceProbe.get().line("FAKEFLY-WAIT", "reason=start");
            return;
         }

         this.swapFakeFlyHand(gliderHand);
         this.fakeFlyBurstHand = gliderHand;
         this.forcePressThisTick = true;
         BounceProbe.get().line("FAKEFLY-SWAP-IN", "hand=" + gliderHand);
      } else {
         BounceProbe.get().line("FAKEFLY-WAIT", "reason=ground");
      }
   }

   private void swapFakeFlyHand(InteractionHand hand) {
      this.fakeFlyArmedForSend = true;

      try {
         this.mc.gameMode.useItem(this.mc.player, hand);
      } finally {
         this.fakeFlyArmedForSend = false;
      }
   }

   private void deferSwap(Runnable action) {
      var player = this.mc.player;
      var world = this.mc.level;
      if (player == null || world == null) return;
      if (this.pendingSwap != null && !this.pendingSwap.done()) return;
      this.jumpHeld = false;
      this.jumpHeldLastTick = false;
      this.forcePressThisTick = false;
      this.pendingSwap = SwapWindow.after(2, true, () -> {
         if (this.mc.player == player && this.mc.level == world) action.run();
      });
   }

   private void watchStats() {
      if (!this.logDurability.get() || this.tickCount % 400 != 0) return;
      HunterBuddyAddon.LOG.info(String.format(java.util.Locale.ROOT,
         "[ElytraBounce stats] teleports=%d grimSetbacks=%d clearsPlaced=%d clearsLetGo=%d",
         this.teleports.get(), this.grimSetbacks.get(),
         this.clearsPlaced.get(), this.clearsLetGo.get()));
   }

   @EventHandler
   private void onBeforeSendPosition(SendMovementPacketsEvent.Pre event) {
      if (this.mc.player == null) return;
      if (this.fakeFlyBurstHand != null) {
         InteractionHand hand = this.fakeFlyBurstHand;
         this.fakeFlyBurstHand = null;
         this.swapFakeFlyHand(hand);
         BounceProbe.get().line("FAKEFLY-SWAP-OUT", "hand=" + hand);
      }
      if (SwapWindow.silent()) this.mc.player.setSprinting(false);
   }

   public boolean isBouncing() {
      return this.bounce.get() && this.enabled() && this.autoJumpAllowed();
   }

   public boolean prepareForEating() {
      if (!this.bounce.get() || !this.enabled() || !this.fakeFly.get()) return true;
      if (this.fakeFlyBurstHand != null) return false;
      if (isGlider(this.mc.player.getItemBySlot(EquipmentSlot.CHEST))) {
         this.mealPreparedAge = this.mc.player.tickCount;
         return true;
      }
      InteractionHand gliderHand = isGlider(this.mc.player.getMainHandItem()) ? InteractionHand.MAIN_HAND
         : isGlider(this.mc.player.getOffhandItem()) ? InteractionHand.OFF_HAND : null;
      if (gliderHand == null) return true;
      this.swapFakeFlyHand(gliderHand);
      this.mealPreparedAge = this.mc.player.tickCount;
      return false;
   }

   private boolean mealInProgress() {
      AutoEatSync eat = Modules.get().get(AutoEatSync.class);
      return eat != null && eat.isActive() && eat.isEating();
   }

   private void resetPlayerTimers() {
      this.jumpTick = this.mc.player.tickCount;
      this.heldSince = 0L;
      this.fakeFlyBurstHand = null;
      this.fakeFlyPendingSequence = -1;
      this.fakeFlyAckedAt = -1L;
      this.fakeFlySentSequence = -1;
      this.fakeFlySentAge = Long.MIN_VALUE / 2;
      this.fakeFlyServerSequence = -1;
      this.fakeFlyDesynced = false;
      this.fakeFlyPairReady = true;
      this.fakeFlyLastStartAge = Long.MIN_VALUE / 2;
      this.mealPreparedAge = Long.MIN_VALUE / 2;
      this.mealPause = false;
   }

   public boolean enabled() {
      return this.isActive() && !this.paused && !SwapWindow.silent() && this.rubberBandCooldown <= 0
         && this.mc.player != null && this.mc.level != null
         && (this.fakeFly.get() || this.mc.player.getItemBySlot(EquipmentSlot.CHEST).getItem().equals(Items.ELYTRA));
   }

   public boolean modifyIsGliding(boolean original) {
      this.realGliding = original;
      return original;
   }

   public boolean isFreePitchEnabled() {
      return this.enabled() && (Boolean)this.bounce.get() && (Boolean)this.lockPitch.get() && (Boolean)this.freePitch.get();
   }

   private void decideJump() {
      if (SwapWindow.silent()) return;
      var player = this.mc.player;
      boolean onGround = player != null && player.onGround();
      if (player != null && this.wasOnGroundLastTick && !onGround) this.jumpTick = player.tickCount;
      this.wasOnGroundLastTick = onGround;
      boolean flipped = !this.jumpHeld;
      boolean decision;
      if (!this.enabled() || !this.autoJumpAllowed()) {
         decision = false;
      } else if (onGround) {
         decision = true;
      } else if (this.forcePressThisTick) {
         decision = flipped;
      } else if (player.isFallFlying()) {
         decision = false;
      } else {
         decision = flipped;
      }
      this.forcePressThisTick = false;
      this.jumpHeld = decision;
      this.jumpHeldLastTick = decision;
   }

   private void probeTick() {
      BounceProbe probe = BounceProbe.get();
      if (!probe.isRecording() || this.mc.player == null) return;

      probe.nextTick();
      probe.line(
         "TICK",
         String.format(
            java.util.Locale.ROOT,
            "onGround=%b flag7=%b key=%b sprint=%b pos=%.2f,%.2f,%.2f vel=%.3f,%.3f,%.3f pitch=%.1f yaw=%.1f",
            this.mc.player.onGround(),
            this.mc.player.isFallFlying(),
            this.jumpHeld,
            this.mc.player.isSprinting(),
            this.mc.player.getX(),
            this.mc.player.getY(),
            this.mc.player.getZ(),
            this.mc.player.getDeltaMovement().x,
            this.mc.player.getDeltaMovement().y,
            this.mc.player.getDeltaMovement().z,
            this.mc.player.getXRot(),
            this.mc.player.getYRot()
         )
      );
   }

   private void probeSend(net.minecraft.network.protocol.Packet<?> packet) {
      BounceProbe probe = BounceProbe.get();
      if (!probe.isRecording()) return;

      if (packet instanceof ServerboundPlayerCommandPacket command) {
         probe.line("OUT-CMD", command.getAction().toString());
      } else if (packet instanceof net.minecraft.network.protocol.game.ServerboundMovePlayerPacket move) {
         probe.line(
            "OUT-MOVE",
            String.format(
               java.util.Locale.ROOT,
               "onGround=%b y=%.3f",
               move.isOnGround(),
               move.getY(this.mc.player == null ? 0.0 : this.mc.player.getY())
            )
         );
      } else if (packet instanceof net.minecraft.network.protocol.game.ServerboundPlayerInputPacket input) {
         probe.line("OUT-INPUT", "jump=" + input.input().jump());
      } else if (packet instanceof net.minecraft.network.protocol.common.ServerboundPongPacket pong) {
         probe.line("OUT-PONG", Integer.toString(pong.getId()));
      } else if (packet instanceof net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket slot) {
         probe.line("OUT-SLOT", Integer.toString(slot.getSlot()));
      } else if (packet instanceof ServerboundUseItemPacket use) {
         probe.line("OUT-USE", "hand=" + use.getHand() + " seq=" + use.getSequence());
      }
   }

   private void probeReceive(net.minecraft.network.protocol.Packet<?> packet) {
      BounceProbe probe = BounceProbe.get();
      if (!probe.isRecording()) return;

      if (packet instanceof net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket tracker) {
         if (this.mc.player == null || tracker.id() != this.mc.player.getId()) return;

         for (net.minecraft.network.syncher.SynchedEntityData.DataValue<?> entry : tracker.packedItems()) {
            if (entry.id() == 0 && entry.value() instanceof Byte flags) {
               probe.line("IN-META", "glide=" + ((flags & 0x80) != 0));
            }
         }
      } else if (packet instanceof ClientboundPlayerPositionPacket look) {
         probe.line(
            "IN-TP",
            String.format(
               java.util.Locale.ROOT,
               "x=%.2f y=%.2f z=%.2f",
               look.change().position().x,
               look.change().position().y,
               look.change().position().z
            )
         );
      } else if (packet instanceof net.minecraft.network.protocol.common.ClientboundPingPacket ping) {
         probe.line("IN-PING", Integer.toString(ping.getId()));
      } else if (packet instanceof ClientboundContainerSetContentPacket inventory && inventory.containerId() == 0) {
         probe.line("IN-INV", "rev=" + inventory.stateId());
      } else if (packet instanceof ClientboundBlockChangedAckPacket ack) {
         probe.line("IN-ACK", "seq=" + ack.sequence());
      } else if (packet instanceof net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket slot && slot.getContainerId() == 0) {
         probe.line("IN-SLOT", "slot=" + slot.getSlot() + " item=" + slot.getItem().getItem());
      } else if (packet instanceof net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket held) {
         probe.line("IN-HELD", Integer.toString(((com.hunterbuddy.modules.mixin.accessors.UpdateSelectedSlotS2CPacketAccessor) (Object) held).getSlot()));
      }
   }

   public Boolean keyOverride(String keyId) {
      if ("key.forward".equals(keyId)) return Boolean.TRUE;
      if ("key.jump".equals(keyId) && this.autoJumpAllowed()) return this.jumpHeld;
      return null;
   }

   public boolean autoJumpAllowed() {
      return this.bounce.get() && (!this.fakeFly.get() || this.fakeFlyPairReady);
   }

   @EventHandler
   private void onPlaySound(PlaySoundEvent event) {
      if (this.fakeFly.get() && event.sound != null && GliderSwap.isSwapSound(event.sound.getIdentifier())) {
         event.cancel();
      }
   }

   @EventHandler
   private void onChunkData(ChunkDataEvent event) {
      if ((Boolean)this.avoidPortalTraps.get() && (Boolean)this.highwayObstaclePasser.get()) {
         ChunkPos pos = event.chunk().getPos();
         BlockPos centerPos = pos.getMiddleBlockPosition(this.targetY);
         Vec3 moveDir = Utils.yawToDirection((Double)this.yaw.get());
         double distanceToHighway = Utils.distancePointToDirection(Vec3.atLowerCornerOf(centerPos), moveDir, this.mc.player.position());
         if (!(distanceToHighway > 21.0)) {
            for (int x = 0; x < 16; x++) {
               for (int z = 0; z < 16; z++) {
                  for (int y = this.targetY; y < this.targetY + 3; y++) {
                     BlockPos position = new BlockPos(pos.x() * 16 + x, y, pos.z() * 16 + z);
                     if (!(
                           Utils.distancePointToDirection(Vec3.atLowerCornerOf(position), moveDir, this.mc.player.position())
                              > ((Integer)this.portalScanWidth.get()).intValue()
                        )
                        && this.mc.level.getBlockState(position).getBlock().equals(Blocks.NETHER_PORTAL)) {
                        BlockPos posBehind = new BlockPos(
                           (int)Math.floor(position.getX() + moveDir.x),
                           position.getY(),
                           (int)Math.floor(position.getZ() + moveDir.z)
                        );
                        if ((
                              this.mc.level.getBlockState(posBehind).isRedstoneConductor(this.mc.level, posBehind)
                                 || this.mc.level.getBlockState(posBehind).getBlock() == Blocks.NETHER_PORTAL
                           )
                           && (
                              this.portalTrap == null
                                 || this.portalTrap.distSqr(posBehind) > 100.0
                                    && this.mc.player.blockPosition().distSqr(posBehind)
                                       < this.mc.player.blockPosition().distSqr(this.portalTrap)
                           )) {
                           this.portalTrap = posBehind;
                        }
                     }
                  }
               }
            }
         }
      }
   }

   public WWidget getWidget(GuiTheme theme) {
      WVerticalList list = theme.verticalList();

      BounceProbe probe = BounceProbe.get();
      list.add(theme.label(probe.isRecording() ? "Recording to bounce-probe.log." : "Probe idle."));

      WButton toggle = list.add(theme.button(probe.isRecording() ? "Stop the probe log" : "Start the probe log")).widget();
      toggle.action = () -> {
         if (probe.isRecording()) {
            probe.stop();
            toggle.set("Start the probe log");
         } else {
            probe.start();
            toggle.set(probe.isRecording() ? "Stop the probe log" : "Could not open the file");
         }
      };

      return list;
   }
   private record RouteKey(HopPlanner.Body body, double room, boolean perTick) {
   }
}
