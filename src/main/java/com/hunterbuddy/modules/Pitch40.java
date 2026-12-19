package com.hunterbuddy.modules;

import com.hunterbuddy.modules.regear.util.ModuleToggles;
import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.modules.regear.util.RotationUtils;
import com.hunterbuddy.modules.regear.util.Utils;
import com.hunterbuddy.util.GlideClearHold;
import com.hunterbuddy.util.GliderSwap;
import com.hunterbuddy.util.QuietClicks;
import java.util.Locale;
import meteordevelopment.meteorclient.events.entity.player.SendMovementPacketsEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent.Receive;
import meteordevelopment.meteorclient.events.packets.PacketEvent.Send;
import meteordevelopment.meteorclient.events.world.TickEvent.Pre;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.settings.DoubleSetting.Builder;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.movement.elytrafly.ElytraFlightModes;
import meteordevelopment.meteorclient.systems.modules.movement.elytrafly.ElytraFly;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class Pitch40 extends Module {
   private final SettingGroup sgGeneral = this.settings.getDefaultGroup();
   private final SettingGroup sgFirework = this.settings.createGroup("Auto Firework");
   private final SettingGroup sgRecast = this.settings.createGroup("Auto Recast");
   private final SettingGroup sgChestSwap = this.settings.createGroup("Chest Swap");
   public final Setting<Double> pitch40LowerBounds = this.sgGeneral
      .add(
         new Builder().name("pitch40-lower-bounds")
                  .description(
                     "The bottom height boundary for pitch40. After descending below this boundary you will start pitching upwards. Synced with ElytraFly."
                  ).defaultValue(360.0)
               .min(-128.0)
               .sliderRange(-64.0, 500.0)
               .onChanged(this::syncLowerBoundsToElytraFly).build()
      );
   public final Setting<Double> pitch40UpperBounds = this.sgGeneral
      .add(
         new Builder().name("pitch40-upper-bounds")
                  .description(
                     "The upper height boundary for pitch40. When ascending above this boundary you will start pitching downwards. Synced with ElytraFly."
                  ).defaultValue(420.0)
               .min(-128.0)
               .sliderRange(-64.0, 500.0)
               .onChanged(this::syncUpperBoundsToElytraFly).build()
      );
   public final Setting<Boolean> autoFirework = this.sgFirework
      .add(
         new meteordevelopment.meteorclient.settings.BoolSetting.Builder()
                     .name("auto-firework")
                  .description("Uses a firework automatically when speed is too low or height drops below bounds.")
               .defaultValue(true)
            .build()
      );
   public final Setting<Double> minSpeed = this.sgFirework
      .add(
         new Builder().name("min-speed")
                  .description("Fire rocket when speed drops below this (blocks/sec). Normal Pitch40 maintains ~30-40 b/s.")
               .defaultValue(5.0)
               .sliderRange(10.0, 50.0)
               .visible(this.autoFirework::get)
            .build()
      );
   public final Setting<Integer> fireworkCooldownTicks = this.sgFirework
      .add(
         new meteordevelopment.meteorclient.settings.IntSetting.Builder()
                        .name("cooldown-ticks")
                     .description("Minimum ticks between firework uses.")
                  .defaultValue(100)
               .sliderRange(10, 100)
               .visible(this.autoFirework::get)
            .build()
      );
   public final Setting<RocketMode> rockets = this.sgFirework
      .add(
         new meteordevelopment.meteorclient.settings.EnumSetting.Builder<RocketMode>()
                     .name("rockets")
                  .description(
                     "What the rockets are for. Off flies the free glide alone. Keep spends one only when the corridor is losing: on the next climb whenever a cycle topped out short of the upper bounds by more than height-tolerance, and below the lower bounds when the glide has stalled. Boost is Keep plus one on every climb, or every Nth with climbs-per-rocket."
                  ).defaultValue(RocketMode.Keep)
            .build()
      );
   public final Setting<Double> heightTolerance = this.sgFirework
      .add(
         new Builder().name("height-tolerance")
                  .description("How far short of the upper bounds a cycle may top out before Keep calls it a losing corridor and spends a rocket on the next climb.")
               .defaultValue(10.0)
               .min(0.0)
               .sliderRange(0.0, 60.0)
               .visible(() -> this.rockets.get() != RocketMode.Off)
               .build()
      );
   public final Setting<Integer> climbsPerRocket = this.sgFirework
      .add(
         new meteordevelopment.meteorclient.settings.IntSetting.Builder()
                        .name("climbs-per-rocket")
                     .description("In Boost, one rocket every this many climbs. One means every climb.")
                  .defaultValue(1)
               .min(1)
               .sliderRange(1, 10)
               .visible(() -> this.rockets.get() == RocketMode.Boost)
               .build()
      );
   private final Setting<Boolean> useRocketBoost = this.sgFirework
      .add(
         new meteordevelopment.meteorclient.settings.BoolSetting.Builder()
                        .name("use-firework-delay")
                     .description("Turns FireworkDelay on when Pitch40 starts if it is off, and back off when Pitch40 stops if Pitch40 turned it on.")
                  .defaultValue(false)
               .visible(() -> this.rockets.get() != RocketMode.Off)
               .build()
      );
   public final Setting<Boolean> autoRecast = this.sgRecast
      .add(
         new meteordevelopment.meteorclient.settings.BoolSetting.Builder()
                     .name("auto-recast")
                  .description("Automatically enable ElytraRecast when Pitch40 activates. ElytraRecast will monitor your flight and recover if you fall.")
               .defaultValue(true)
            .build()
      );
   public final Setting<Double> rotationSpeedUp = this.sgRecast
      .add(
         new meteordevelopment.meteorclient.settings.DoubleSetting.Builder()
                        .name("rotation-speed-up")
                     .description(
                        "How fast the pitch rotates upward (deg/tick) when ascending. Synced to ElytraFly.pitch40rotationSpeedUp. "
                     + "Lower this if the server rolls you back when pitching up."
                     )
                  .defaultValue(5.45)
               .min(0.1)
            .sliderRange(0.1, 20.0)
            .onChanged(this::syncRotationSpeedUp).build()
      );
   public final Setting<Double> rotationSpeedDown = this.sgRecast
      .add(
         new meteordevelopment.meteorclient.settings.DoubleSetting.Builder()
                        .name("rotation-speed-down")
                     .description(
                        "How fast the pitch rotates downward (deg/tick) when descending. Synced to ElytraFly.pitch40rotationSpeedDown."
                     )
                  .defaultValue(0.90)
               .min(0.1)
            .sliderRange(0.1, 20.0)
            .onChanged(this::syncRotationSpeedDown).build()
      );
   public final Setting<Boolean> chestSwap = this.sgChestSwap
      .add(
         new meteordevelopment.meteorclient.settings.BoolSetting.Builder()
                     .name("chest-swap")
                  .description(
                     "Glides with a chest piece worn and the elytra in a hand: every swap-interval ticks one burst swaps the elytra in, restarts the glide and swaps the chest piece straight back inside one tick, so the elytra never takes durability. Needs the pair, a glider and a chest piece, one worn and the other in either hand."
                  ).defaultValue(false)
            .build()
      );
   public final Setting<Integer> swapInterval = this.sgChestSwap
      .add(
         new meteordevelopment.meteorclient.settings.IntSetting.Builder()
                        .name("swap-interval")
                     .description(
                        "Fewest ticks between two bursts. It is a floor, not an appointment: a burst only departs once the server's glide clear has actually arrived, otherwise the start would be refused. Durability never moves whatever the value, since the worn chest piece makes the server drop the glide counter back to zero on the burst tick itself."
                     ).defaultValue(8)
               .min(2)
               .sliderRange(2, 40)
               .visible(this.chestSwap::get)
               .build()
      );
   public final Setting<Integer> minAirBelow = this.sgChestSwap
      .add(
         new meteordevelopment.meteorclient.settings.IntSetting.Builder()
                        .name("min-air-below")
                     .description(
                        "Fewest blocks of clear air under all four corners of the feet before a burst may run. Between bursts the server falls a body of its own at terminal speed, about four blocks a tick, and the moment that fall touches ground it refuses the next start, so this is the margin that keeps it in the air. Two blocks of headroom are required as well, since the server carries a standing hitbox while the client glides."
                     )
                  .defaultValue(6)
               .min(3)
               .sliderRange(3, 32)
               .visible(this.chestSwap::get)
               .build()
      );
   public final Setting<Boolean> logSwaps = this.sgChestSwap
      .add(
         new meteordevelopment.meteorclient.settings.BoolSetting.Builder()
                     .name("log-swaps")
                  .description("Writes one line to the game log for every burst, hand-back and loss of clearance, with the vertical speed and the depth that was required. Off means no trace to measure a flight with.")
               .defaultValue(true)
               .visible(this.chestSwap::get)
            .build()
      );
   private Module elytraFly;
   private ElytraFlightModes oldValue;
   private Setting<ElytraFlightModes> elytraFlyMode;
   private int fireworkCooldown = 0;
   private boolean goingUp = false;
   private int elytraSwapSlot = -1;
   private double peakY = 0.0;
   private double troughY = 0.0;
   private ElytraRecast elytraRecast = null;
   private boolean rocketBoostEnabledByUs = false;
   private boolean oldElytraAutoFirework = false;
   private ResourceKey<Level> lastDimension = null;
   private boolean userDisabledElytraFly = false;
   private boolean wasElytraFlyActive = false;
   private int elytraFlyRetryDelay = 0;
   private static final int ELYTRA_FLY_RETRY_DELAY_TICKS = 20;
   private volatile InteractionHand chestSwapBurstHand = null;
   private volatile long chestSwapNextBurst = 0L;
   private String chestSwapBlockedReason = null;
   private int chestSwapMisses = 0;
   private boolean chestSwapJumpHeld = false;
   private boolean rocketArmed = false;
   private boolean rocketPending = false;
   private long rocketHoldUntil = 0L;
   private int climbsSinceRocket = 0;
   private float lastPitch = 0.0F;
   private int lastTickAge = -1;
   private int lastClearanceDepth = 0;
   private boolean clearanceWasOk = true;
   private volatile int lastStartAge = -1000;
   private volatile boolean lastMoveGround = false;
   private volatile boolean prevMoveGround = false;
   private String chestSwapWaitReason = null;

   public Pitch40() {
      super(HunterBuddyAddon.HUNT_CATEGORY, "Pitch40", "Utility for Pitch40 elytra flying. Syncs bounds with ElytraFly and auto-enables on reconnect.");
   }

   /** Which half of the cycle the flight is in right now. Read by the Pitch40Cycle HUD. */
   public boolean isClimbing() {
      return this.goingUp;
   }

   private Module getElytraFly() {
      if (this.elytraFly == null) {
         this.elytraFly = Modules.get().get(ElytraFly.class);
      }

      return this.elytraFly;
   }

   private Setting<ElytraFlightModes> getElytraFlyMode() {
      if (this.elytraFlyMode == null) {
         this.elytraFlyMode = (Setting<ElytraFlightModes>) this.getElytraFly().settings.get("mode");
      }

      return this.elytraFlyMode;
   }

   private void syncLowerBoundsToElytraFly(Double value) {
      if (value != null && this.getElytraFly() != null) {
         Setting<Double> elytraLower = (Setting<Double>) this.getElytraFly().settings.get("pitch40-lower-bounds");
         if (elytraLower != null && !((Double)elytraLower.get()).equals(value)) {
            elytraLower.set(value);
         }
      }
   }

   private void syncUpperBoundsToElytraFly(Double value) {
      if (value != null && this.getElytraFly() != null) {
         Setting<Double> elytraUpper = (Setting<Double>) this.getElytraFly().settings.get("pitch40-upper-bounds");
         if (elytraUpper != null && !((Double)elytraUpper.get()).equals(value)) {
            elytraUpper.set(value);
         }
      }
   }

   private void syncRotationSpeedUp(Double value) {
      if (value != null && this.getElytraFly() != null) {
         Setting<Double> elytraRotationUp = (Setting<Double>) this.getElytraFly().settings.get("pitch40-rotation-speed-up");
         if (elytraRotationUp != null && !((Double)elytraRotationUp.get()).equals(value)) {
            elytraRotationUp.set(value);
         }
      }
   }

   private void syncRotationSpeedDown(Double value) {
      if (value != null && this.getElytraFly() != null) {
         Setting<Double> elytraRotationDown = (Setting<Double>) this.getElytraFly().settings.get("pitch40-rotation-speed-down");
         if (elytraRotationDown != null && !((Double)elytraRotationDown.get()).equals(value)) {
            elytraRotationDown.set(value);
         }
      }
   }

   public void onActivate() {
      this.oldValue = (ElytraFlightModes)this.getElytraFlyMode().get();
      this.getElytraFlyMode().set(ElytraFlightModes.Pitch40);
      this.fireworkCooldown = 0;
      this.goingUp = false;
      this.elytraFlyRetryDelay = 0;
      this.peakY = this.mc.player != null ? this.mc.player.getY() : 0.0;
      this.troughY = this.peakY;
      this.elytraRecast = (ElytraRecast)Modules.get().get(ElytraRecast.class);
      this.lastDimension = this.mc.level != null ? this.mc.level.dimension() : null;
      this.chestSwapBurstHand = null;
      this.chestSwapNextBurst = 0L;
      this.chestSwapBlockedReason = null;
      this.rocketArmed = false;
      this.rocketPending = false;
      this.lastStartAge = -1000;
      this.lastMoveGround = false;
      this.prevMoveGround = false;
      this.chestSwapWaitReason = null;
      this.climbsSinceRocket = 0;
      this.userDisabledElytraFly = false;
      this.wasElytraFlyActive = this.getElytraFly().isActive();
      this.syncLowerBoundsToElytraFly((Double)this.pitch40LowerBounds.get());
      this.syncUpperBoundsToElytraFly((Double)this.pitch40UpperBounds.get());
      this.syncRotationSpeedUp((Double)this.rotationSpeedUp.get());
      this.syncRotationSpeedDown((Double)this.rotationSpeedDown.get());
      if ((Boolean)this.autoRecast.get() && this.elytraRecast != null && !this.elytraRecast.isActive()) {
         ModuleToggles.enableLater(this, this.elytraRecast, () -> { });
      }

      this.rocketBoostEnabledByUs = false;
      if (this.useRocketBoost.get()) {
         FireworkDelay rocketBoost = Modules.get().get(FireworkDelay.class);
         if (rocketBoost != null && !rocketBoost.isActive()) {
            ModuleToggles.enableLater(this, rocketBoost, () -> this.rocketBoostEnabledByUs = true);
         }
      }

      if ((Boolean)this.autoFirework.get() && this.getElytraFly().settings.get("auto-firework") instanceof BoolSetting boolSetting) {
         this.oldElytraAutoFirework = (Boolean)boolSetting.get();
         boolSetting.set(false);
      }
   }

   public void onDeactivate() {
      if (this.getElytraFly().isActive()) {
         this.getElytraFly().toggle();
      }

      this.getElytraFlyMode().set(this.oldValue);
      if ((Boolean)this.autoFirework.get() && this.getElytraFly().settings.get("auto-firework") instanceof BoolSetting boolSetting) {
         boolSetting.set(this.oldElytraAutoFirework);
      }

      if ((Boolean)this.autoRecast.get() && this.elytraRecast != null && this.elytraRecast.isActive()) {
         this.elytraRecast.toggle();
      }

      FireworkDelay rocketBoostToStop = Modules.get().get(FireworkDelay.class);
      if (this.rocketBoostEnabledByUs && rocketBoostToStop != null && rocketBoostToStop.isActive()) {
         rocketBoostToStop.toggle();
      }

      this.rocketBoostEnabledByUs = false;

      if ((Boolean)this.chestSwap.get() && this.mc.player != null && this.mc.player.isFallFlying()) {
         if (!this.handBackGlide()) {
            com.hunterbuddy.modules.mixin.accessors.PlayerInventoryAccessor offInv = (com.hunterbuddy.modules.mixin.accessors.PlayerInventoryAccessor) this.mc.player.getInventory();
            int offSlot = offInv.getSelectedSlot();
            GliderSwap.wearGlider(this.mc.player);
            offInv.setSelectedSlot(offSlot);
         }
      }
      GlideClearHold.release(this);
      this.releaseChestSwapJump();
      this.chestSwapBurstHand = null;

      RotationUtils.getInstance().clearRotations();
   }

   @EventHandler
   private void onTick(Pre event) {
      if (this.mc.player != null && this.mc.level != null) {
         if (this.lastTickAge == this.mc.player.tickCount) {
            return;
         }

         this.lastTickAge = this.mc.player.tickCount;
         this.serviceChestSwap();
         ResourceKey<Level> currentDimension = this.mc.level.dimension();
         if (this.lastDimension != null && !this.lastDimension.equals(currentDimension)) {
            this.info("Dimension changed! Syncing bounds to ElytraFly.", new Object[0]);
            this.lastDimension = currentDimension;
            this.userDisabledElytraFly = false;
            this.elytraFlyRetryDelay = 0;
            this.syncLowerBoundsToElytraFly((Double)this.pitch40LowerBounds.get());
            this.syncUpperBoundsToElytraFly((Double)this.pitch40UpperBounds.get());
            this.peakY = this.mc.player.getY();
            this.troughY = this.peakY;
            this.goingUp = false;
         } else {
            this.lastDimension = currentDimension;
            boolean elytraFlyActive = this.getElytraFly().isActive();
            boolean elytraRecastRecovering = this.elytraRecast != null && this.elytraRecast.isActive() && this.elytraRecast.isRecovering();
            if (this.wasElytraFlyActive && !elytraFlyActive && !elytraRecastRecovering) {
               this.userDisabledElytraFly = true;
            }

            this.wasElytraFlyActive = elytraFlyActive;
            if (!elytraFlyActive) {
               boolean isValidDimension = Level.OVERWORLD.equals(currentDimension) || Level.END.equals(currentDimension);
               if (this.elytraFlyRetryDelay > 0) {
                  this.elytraFlyRetryDelay--;
                  this.goingUp = false;
               } else {
                  if (!this.userDisabledElytraFly && isValidDimension) {
                     this.syncLowerBoundsToElytraFly((Double)this.pitch40LowerBounds.get());
                     this.syncUpperBoundsToElytraFly((Double)this.pitch40UpperBounds.get());
                     this.getElytraFly().toggle();
                     if (this.getElytraFly().isActive()) {
                        this.wasElytraFlyActive = true;
                        this.userDisabledElytraFly = false;
                        this.elytraFlyRetryDelay = 0;
                     } else {
                        this.elytraFlyRetryDelay = 20;
                     }
                  }

                  this.goingUp = false;
               }
            } else {
               if (this.fireworkCooldown > 0) {
                  this.fireworkCooldown--;
               }

               if (this.elytraSwapSlot != -1) {
                  InvUtils.swap(this.elytraSwapSlot, true);
                  this.mc.gameMode.useItem(this.mc.player, InteractionHand.MAIN_HAND);
                  InvUtils.swapBack();
                  this.elytraSwapSlot = -1;
               }

               double playerY = this.mc.player.getY();
               double velocityY = this.mc.player.getDeltaMovement().y;
               boolean wasGoingUp = this.goingUp;
               this.goingUp = velocityY > 0.0;
               if (wasGoingUp && !this.goingUp) {
                  this.peakY = playerY;
                  if (this.rockets.get() != RocketMode.Off
                     && this.peakY < (Double)this.pitch40UpperBounds.get() - (Double)this.heightTolerance.get()) {
                     this.rocketArmed = true;
                  }
               } else if (!wasGoingUp && this.goingUp) {
                  this.troughY = playerY;
                  if (this.rockets.get() == RocketMode.Boost && ++this.climbsSinceRocket >= (Integer)this.climbsPerRocket.get()) {
                     this.climbsSinceRocket = 0;
                     this.rocketArmed = true;
                  }
               }

               if (this.goingUp && playerY > this.peakY) {
                  this.peakY = playerY;
               } else if (!this.goingUp && playerY < this.troughY) {
                  this.troughY = playerY;
               }

               this.checkAndUseFirework();
            }
         }
      }
   }

   @Override
   public String getInfoString() {
      if (!(Boolean)this.chestSwap.get()) {
         return null;
      }

      if (this.chestSwapBlockedReason != null) {
         return "paired wrong";
      }

      return this.clearanceWasOk ? "ground clear" : "within reach, needs " + this.lastClearanceDepth;
   }

   private void serviceChestSwap() {
      this.releaseChestSwapJump();
      if (!(Boolean)this.chestSwap.get()) {
         GlideClearHold.release(this);
         this.chestSwapBurstHand = null;
         this.chestSwapBlockedReason = null;
         this.chestSwapMisses = 0;
         return;
      }

      if (this.elytraRecast != null && this.elytraRecast.isActive() && this.elytraRecast.isRecovering()) {
         if (this.handBackGlide()) {
            GlideClearHold.release(this);
         }

         return;
      }

      boolean gliderWorn = GliderSwap.isGlider(this.mc.player.getItemBySlot(EquipmentSlot.CHEST));
      if (!this.mc.player.isFallFlying()) {
         this.handBackGlide();
         GlideClearHold.release(this);
         return;
      }

      String problem = GliderSwap.pairProblem(this.mc.player);
      if (problem != null && !gliderWorn) {
         this.reportChestSwapBlocked(problem);
         if (this.handBackGlide()) {
            GlideClearHold.release(this);
         }

         return;
      }

      boolean clearance = this.clearanceOk();
      if (clearance != this.clearanceWasOk) {
         this.clearanceWasOk = clearance;
         this.logSwap(clearance ? "clearance-back" : "no-clearance", "held=" + GlideClearHold.holding());
      }

      if (!clearance) {
         if (this.handBackGlide()) {
            GlideClearHold.release(this);
         }

         return;
      }

      this.chestSwapBlockedReason = null;
      if (!GlideClearHold.claim(this)) {
         return;
      }

      long age = this.mc.player.tickCount;
      int interval = (Integer)this.swapInterval.get();
      if (gliderWorn) {
         if (!GlideClearHold.holding()) {
            GlideClearHold.answerPings();
         }

         if (age < this.rocketHoldUntil || GliderSwap.rocketAttached(this.mc.player)) {
            return;
         }

         InteractionHand chestHand = GliderSwap.chestPieceHand(this.mc.player);
         if (chestHand != null && age >= this.chestSwapNextBurst) {
            if (this.mc.gui.screen() instanceof AbstractContainerScreen) {
               this.holdBurst("wait-screen");
               return;
            }

            GliderSwap.swapSilently(chestHand);
            this.chestSwapNextBurst = age + 2L;
            if (++this.chestSwapMisses >= 6) {
               this.chestSwapMisses = 0;
               this.chestSwapNextBurst = age + 200L;
               this.reportChestSwapBlocked("the server keeps refusing the chest swap, gliding on the worn elytra for ten seconds");
            }
         }

         return;
      }

      if (!GlideClearHold.holding()) {
         GlideClearHold.answerPings();
         return;
      }

      if (age < this.chestSwapNextBurst && age - GlideClearHold.heldSince() <= 2L * interval) {
         return;
      }

      InteractionHand gliderHand = GliderSwap.gliderHand(this.mc.player);
      if (gliderHand == null) {
         return;
      }

      if (this.burst(gliderHand, true)) {
         this.chestSwapMisses = 0;
      }
   }

   private boolean burst(InteractionHand gliderHand, boolean swapBack) {
      long age = this.mc.player.tickCount;
      if (this.mc.gui.screen() instanceof AbstractContainerScreen) {
         return this.holdBurst("wait-screen");
      }

      int sinceStart = (int)age - this.lastStartAge;
      if (sinceStart >= 0 && sinceStart < 2) {
         return this.holdBurst("wait-start");
      }

      if (this.lastMoveGround || this.prevMoveGround) {
         return this.holdBurst("wait-ground");
      }

      if (gliderHand == null
         && !GliderSwap.isGlider(this.mc.player.getItemBySlot(EquipmentSlot.CHEST))
         && GliderSwap.gliderSlot(this.mc.player) >= 9
         && !QuietClicks.readyOrSettle()) {
         return this.holdBurst("wait-quiet");
      }

      this.chestSwapWaitReason = null;
      long waited = age - GlideClearHold.heldSince();
      GlideClearHold.flush();
      if (gliderHand != null) {
         GliderSwap.swapSilently(gliderHand);
      } else {
         GliderSwap.wearGlider(this.mc.player);
      }

      this.mc.getConnection().send(new ServerboundPlayerCommandPacket(this.mc.player, Action.START_FALL_FLYING));
      this.mc.player.startFallFlying();
      this.mc.options.keyJump.setDown(true);
      this.chestSwapJumpHeld = true;
      this.chestSwapBurstHand = swapBack ? gliderHand : null;
      this.chestSwapNextBurst = age + (Integer)this.swapInterval.get();
      if (this.rocketPending) {
         this.fireRocket();
         if (!this.rocketPending) {
            this.chestSwapBurstHand = null;
            this.rocketHoldUntil = age + 10L;
         }
      }

      this.logSwap(swapBack ? "burst" : "hand-back", "waited=" + waited);
      return true;
   }

   private boolean holdBurst(String reason) {
      if (!reason.equals(this.chestSwapWaitReason)) {
         this.chestSwapWaitReason = reason;
         this.logSwap(reason, "");
      }

      return false;
   }

   @EventHandler
   private void onSendPacket(Send event) {
      if (this.mc.player == null) {
         return;
      }

      if (event.packet instanceof ServerboundPlayerCommandPacket command && command.getAction() == Action.START_FALL_FLYING) {
         this.lastStartAge = this.mc.player.tickCount;
      } else if (event.packet instanceof ServerboundMovePlayerPacket move) {
         this.prevMoveGround = this.lastMoveGround;
         this.lastMoveGround = move.isOnGround();
      }
   }

   private void logSwap(String what, String fields) {
      if ((Boolean)this.logSwaps.get()) {
         HunterBuddyAddon.LOG
            .info(
               String.format(
                  Locale.ROOT,
                  "[Pitch40 chest-swap] %s vy=%.3f depth=%d y=%.1f %s",
                  what,
                  this.mc.player.getDeltaMovement().y,
                  this.lastClearanceDepth,
                  this.mc.player.getY(),
                  fields
               )
            );
      }
   }

   private void releaseChestSwapJump() {
      if (this.chestSwapJumpHeld) {
         this.chestSwapJumpHeld = false;
         this.mc.options.keyJump.setDown(false);
      }
   }

   private boolean handBackGlide() {
      if (this.mc.player == null) {
         return true;
      }

      this.chestSwapBurstHand = null;
      if (GliderSwap.isGlider(this.mc.player.getItemBySlot(EquipmentSlot.CHEST))) {
         return true;
      }

      InteractionHand gliderHand = GliderSwap.gliderHand(this.mc.player);
      if (!this.mc.player.isFallFlying()) {
         if (this.mc.gui.screen() instanceof AbstractContainerScreen) {
            return this.holdBurst("wait-screen");
         }

         if (!GliderSwap.wearGlider(this.mc.player) && GliderSwap.hasGlider(this.mc.player)) {
            return false;
         }

         return true;
      }

      if (gliderHand == null &&GliderSwap.gliderSlot(this.mc.player) == -1) {
         return true;
      }

      if (!GlideClearHold.owns(this) || !GlideClearHold.holding()) {
         return false;
      }

      return this.burst(gliderHand, false);
   }

   private void reportChestSwapBlocked(String reason) {
      if (reason.equals(this.chestSwapBlockedReason)) {
         return;
      }

      this.chestSwapBlockedReason = reason;
      this.info(reason, new Object[0]);
   }

   private boolean clearanceOk() {
      double x = this.mc.player.getX();
      double y = this.mc.player.getY();
      double z = this.mc.player.getZ();
      if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
         return false;
      }

      int feet = Mth.floor(y);
      BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

      for (int above = 1; above <= 2; above++) {
         pos.set(Mth.floor(x), feet + above, Mth.floor(z));
         if (!this.mc.level.getBlockState(pos).getCollisionShape(this.mc.level, pos).isEmpty()) {
            return false;
         }
      }

      double descent = Math.max(0.0, -this.mc.player.getDeltaMovement().y);
      int depth = Math.max((Integer)this.minAirBelow.get(), Mth.ceil(descent * 2.0 * (Integer)this.swapInterval.get()));
      this.lastClearanceDepth = depth;

      for (int cornerX = -1; cornerX <= 1; cornerX += 2) {
         for (int cornerZ = -1; cornerZ <= 1; cornerZ += 2) {
            if (!this.columnClear(x + cornerX * 0.3, z + cornerZ * 0.3, feet, depth)) {
               return false;
            }
         }
      }

      return true;
   }

   private boolean columnClear(double x, double z, int feet, int depth) {
      BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
      int blockX = Mth.floor(x);
      int blockZ = Mth.floor(z);

      for (int dy = 1; dy <= depth; dy++) {
         pos.set(blockX, feet - dy, blockZ);
         if (!this.mc.level.getBlockState(pos).getCollisionShape(this.mc.level, pos).isEmpty()) {
            return false;
         }
      }

      return true;
   }

   @EventHandler
   private void onPlaySound(meteordevelopment.meteorclient.events.world.PlaySoundEvent event) {
      if ((Boolean)this.chestSwap.get() && event.sound != null && GliderSwap.isSwapSound(event.sound.getIdentifier())) {
         event.cancel();
      }
   }

   @EventHandler
   private void onSendMovementPackets(SendMovementPacketsEvent.Pre event) {
      if (this.chestSwapBurstHand != null && this.mc.player != null) {
         InteractionHand hand = this.chestSwapBurstHand;
         this.chestSwapBurstHand = null;
         GliderSwap.swapSilently(hand);
      }
   }

   @EventHandler
   private void onReceivePacket(Receive event) {
      net.minecraft.client.player.LocalPlayer player = this.mc.player;
      if (!(Boolean)this.chestSwap.get() || player == null) {
         return;
      }

      if (event.packet instanceof ClientboundPlayerPositionPacket
         || event.packet instanceof net.minecraft.network.protocol.game.ClientboundRespawnPacket
         || event.packet instanceof net.minecraft.network.protocol.common.ClientboundDisconnectPacket
         || event.packet instanceof net.minecraft.network.protocol.game.ClientboundExplodePacket explosion && explosion.playerKnockback().isPresent()
         || event.packet instanceof net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket velocity
            && velocity.getId() == player.getId()) {
         GlideClearHold.flushAheadOfTeleport();
         this.chestSwapBurstHand = null;
         this.chestSwapNextBurst = player.tickCount + (Integer)this.swapInterval.get();
         return;
      }

      GlideClearHold.intake(this, event);
   }

   private double getSpeedBPS() {
      Vec3 velocity = this.mc.player.getDeltaMovement();
      double speedPerTick = Math.sqrt(
         velocity.x * velocity.x + velocity.y * velocity.y + velocity.z * velocity.z
      );
      return speedPerTick * 20.0;
   }

   private void checkAndUseFirework() {
      float pitch = this.mc.player == null ? 0.0F : this.mc.player.getXRot();
      boolean levellingOut = pitch > this.lastPitch;
      this.lastPitch = pitch;
      if (this.rockets.get() == RocketMode.Off || !(Boolean)this.autoFirework.get() || this.fireworkCooldown > 0) {
         return;
      }

      if (this.mc.player == null || !this.mc.player.isFallFlying()) {
         return;
      }

      if (this.elytraRecast != null && this.elytraRecast.isActive() && this.elytraRecast.isRecovering()) {
         return;
      }

      double playerY = this.mc.player.getY();
      if (playerY < (Double)this.pitch40LowerBounds.get() && this.getSpeedBPS() < (Double)this.minSpeed.get()) {
         this.rocketArmed = true;
      }

      // The one point of the cycle a rocket pays at. Fired at the foot of the
      // climb it brakes: the thrust is 0.85 x look - 0.5 x velocity, and with
      // the speed already past 1.7 blocks a tick along the look that term is
      // negative. On the slow way back down through level, near the top, the
      // speed is at its lowest and the push is almost all gain, along a look
      // flat enough to hold the height it just bought.
      if (!this.rocketArmed || !levellingOut || pitch < 0.0F || pitch > 10.0F) {
         return;
      }

      if ((Boolean)this.chestSwap.get()
         && !(GliderSwap.isGlider(this.mc.player.getItemBySlot(EquipmentSlot.CHEST)) && GliderSwap.chestPieceHand(this.mc.player) == null)) {
         this.rocketPending = true;
         return;
      }

      this.fireRocket();
   }

   private void fireRocket() {
      int launchStatus = Utils.firework(this.mc, false);
      if (launchStatus >= 0) {
         this.rocketArmed = false;
         this.rocketPending = false;
         this.fireworkCooldown = (Integer)this.fireworkCooldownTicks.get();
         if (launchStatus != 200) {
            this.elytraSwapSlot = launchStatus;
         }

         this.peakY = this.mc.player.getY();
         this.troughY = this.peakY;
      }
   }

   public static enum RocketMode {
      Off,
      Keep,
      Boost
   }
}
