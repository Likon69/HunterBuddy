package com.hunterbuddy.modules;

import com.hunterbuddy.HunterBuddyAddon;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.Vec3;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class FireworkDelay extends Module {
   private final SettingGroup sgGeneral = settings.getDefaultGroup();

   public final Setting<Integer> boostDuration = sgGeneral.add(new IntSetting.Builder()
      .name("boost-duration")
      .description("Maximum ms the boost can be extended. Test up to the server's Grim max-ping-firework-boost limit.")
      .defaultValue(800)
      .min(100)
      .max(10000)
      .sliderRange(100, 10000)
      .build()
   );

   public final Setting<Boolean> debug = sgGeneral.add(new BoolSetting.Builder()
      .name("debug")
      .description("Show boost state in the action bar.")
      .defaultValue(false)
      .build()
   );

   public final Setting<Integer> maxTrackTime = sgGeneral.add(new IntSetting.Builder()
      .name("max-track-time")
      .description("Max ms to wait for the destroy packet before giving up tracking. Safety net for out-of-range rockets.")
      .defaultValue(5000)
      .min(1000)
      .max(30000)
      .sliderRange(1000, 15000)
      .build()
   );

   public final Setting<Integer> cooldownAfterFlush = sgGeneral.add(new IntSetting.Builder()
      .name("cooldown-after-flush")
      .description("Ms to ignore new rockets after a flush. Prevents back-to-back boost extension. 0 = disabled.")
      .defaultValue(0)
      .min(0)
      .max(10000)
      .sliderRange(0, 5000)
      .build()
   );

   public final Setting<Boolean> setbackDetector = sgGeneral.add(new BoolSetting.Builder()
      .name("setback-detector")
      .description("Detect Grim setback (PlayerPositionLookS2CPacket) during boost. Increments setbackCount and flushes immediately. Default ON.")
      .defaultValue(true)
      .build()
   );

   private static final double VANILLA_SPEED = 1.5;

   private static final double SETBACK_MIN_DISTANCE_SQ = 0.25;

   public int setbackCount = 0;
   public long lastEventTime = Long.MAX_VALUE;

   public int trackedRocketId = -1;
   public long boostStartMs = -1;
   public long trackStartMs = -1;
   public long lastFlushMs = -1;
   public boolean boosting = false;
   public long lastGainedMs = -1;
   public final List<Packet<?>> pongQueue = new ArrayList<>();

   public FireworkDelay() {
      super(HunterBuddyAddon.UTILITY_CATEGORY, "firework-delay", "Cancel destroy + queue pongs (Grim-aware, 800ms default).");
   }

   @Override
   public void onDeactivate() {
      flushAndStop();
      lastGainedMs = -1;
   }

   /** Fork-only Baritone settings, and the last value pushed to each, so a push only happens on a change. */
   private final java.util.Map<String, Object> baritoneSettings = new java.util.HashMap<>();
   private final java.util.Map<String, Object> baritonePushed = new java.util.HashMap<>();
   private java.lang.reflect.Field baritoneSettingValue;
   private boolean baritoneUnavailable;

   /**
    * Puts the two Baritone settings back to vanilla on every join, unless this module is on and about to
    * set them itself.
    *
    * <p>They are ordinary, visible settings, so Baritone writes them to its settings file like any other.
    * That is what makes them readable when something looks wrong - but it also means a client that crashed
    * or was killed mid-flight leaves the last value behind, and the next session would plan for a boost
    * nothing is applying. Clearing them at the door costs nothing and closes that, while still letting the
    * value be set by hand afterwards for a deliberate test.
    */
   public static final class Hooks {
      @EventHandler
      private void onGameJoined(meteordevelopment.meteorclient.events.game.GameJoinedEvent event) {
         FireworkDelay rb = Modules.get().get(FireworkDelay.class);
         if (rb == null || rb.isActive()) return;
         rb.baritonePushed.clear();
         rb.restoreBaritoneBoost();
      }
   }

   /** Hands Baritone back a vanilla boost. */
   private void restoreBaritoneBoost() {
      pushBaritoneSetting("elytraFireworkBoostMultiplier", VANILLA_SPEED);
      pushBaritoneSetting("elytraFireworkExtraBoostTicks", 0);
   }

   /**
    * Writes one fork-only Baritone setting by reflection. The addon compiles against upstream Baritone,
    * which has neither of these, so a direct reference would not build and a player on an upstream jar
    * would fail on the field. Same arrangement as TrailFollower's corridor.
    */
   private void pushBaritoneSetting(String name, Object value) {
      if (this.baritoneUnavailable || value.equals(this.baritonePushed.get(name))) return;
      try {
         Object setting = this.baritoneSettings.get(name);
         if (setting == null) {
            Object settings = baritone.api.BaritoneAPI.getSettings();
            setting = settings.getClass().getField(name).get(settings);
            this.baritoneSettings.put(name, setting);
            if (this.baritoneSettingValue == null) {
               this.baritoneSettingValue = setting.getClass().getField("value");
            }
         }
         this.baritoneSettingValue.set(setting, value);
         this.baritonePushed.put(name, value);
      } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
         // Say so, once, and stop trying. Silence here means Baritone keeps raytracing a vanilla
         // trajectory while we fly a stronger one, which looks exactly like Baritone flying into walls
         // for no reason.
         this.baritoneUnavailable = true;
         info("baritone: fork setting " + name + " not found - it will plan for a vanilla boost while "
            + "this module makes yours stronger");
      }
   }

   public void setTrackedRocket(int entityId) {
      if (trackedRocketId == entityId) return;
      if (cooldownAfterFlush.get() > 0 && lastFlushMs != -1
         && System.currentTimeMillis() - lastFlushMs < cooldownAfterFlush.get()) {
         return;
      }
      if (trackedRocketId != -1) flushAndStop();
      trackedRocketId = entityId;
      boosting = true;
      trackStartMs = System.currentTimeMillis();
      lastEventTime = System.currentTimeMillis();
   }

   public boolean isBoosting() {
      return boosting;
   }

   @EventHandler
   private void onGameLeft(GameLeftEvent event) {
      pongQueue.clear();
      boosting = false;
      boostStartMs = -1;
      trackStartMs = -1;
      trackedRocketId = -1;
   }

   public void flushAndStop() {
      int idToRemove = trackedRocketId;
      if (boostStartMs != -1) {
         lastGainedMs = System.currentTimeMillis() - boostStartMs;
      }
      boosting = false;
      boostStartMs = -1;
      trackStartMs = -1;
      lastFlushMs = System.currentTimeMillis();
      trackedRocketId = -1;

      int pongsToFlush = pongQueue.size();
      if (mc.getConnection() != null) {
         for (Packet<?> p : pongQueue) mc.getConnection().send(p);
      }
      pongQueue.clear();

      // A setback reaches us as PacketEvent.Receive, which Meteor fires on the netty thread, so
      // this can run while the render thread is walking the entity list. That list is a live
      // fastutil map with no locking behind getEntities(), and removing from under the iterator
      // makes it hand back a null entity. Take the rocket out on the main thread instead.
      if (idToRemove != -1) {
         final int rocketId = idToRemove;
         mc.execute(() -> {
            if (mc.level != null) mc.level.removeEntity(rocketId, net.minecraft.world.entity.Entity.RemovalReason.KILLED);
         });
      }

      lastEventTime = System.currentTimeMillis();
   }

   /**
    * Whether a teleport actually moved us, rather than agreeing with where we already are.
    *
    * <p>The server sends this same packet for plain position resyncs, which agree with where you
    * already are, and each one used to cost sixty ticks back at vanilla speed plus a flushed
    * boost. Those are what this filters. A portal or a dimension change moves you far and still
    * reads as a setback - that is not fixed here, and a real setback in flight moves you further
    * than a tick of gliding, so it is never missed. Axes flagged relative carry a delta rather
    * than a destination, so they are read as one.
    */
   private boolean isSetbackTeleport(ClientboundPlayerPositionPacket packet) {
      if (mc.player == null) return true;

      PositionMoveRotation change = packet.change();
      Set<Relative> relatives = packet.relatives();
      Vec3 target = change.position();
      Vec3 current = mc.player.position();

      double dx = relatives.contains(Relative.X) ? target.x : target.x - current.x;
      double dy = relatives.contains(Relative.Y) ? target.y : target.y - current.y;
      double dz = relatives.contains(Relative.Z) ? target.z : target.z - current.z;

      return dx * dx + dy * dy + dz * dz > SETBACK_MIN_DISTANCE_SQ;
   }

   @EventHandler(priority = EventPriority.HIGHEST)
   private void onReceivePacket(PacketEvent.Receive event) {
      if (mc.getConnection() == null) return;
      if (mc.player == null) return;

      boolean setback = event.packet instanceof ClientboundPlayerPositionPacket teleport && isSetbackTeleport(teleport);

      if (!boosting) return;
      if (setbackDetector.get() && setback) {
         setbackCount++;
         flushAndStop();
         return;
      }
      if (!(event.packet instanceof ClientboundRemoveEntitiesPacket packet)) return;

      IntList remaining = new IntArrayList();
      boolean found = false;
      for (int id : packet.getEntityIds()) {
         if (id == trackedRocketId) {
            event.cancel();
            boostStartMs = System.currentTimeMillis();
            found = true;
         } else {
            remaining.add(id);
         }
      }
      if (found && !remaining.isEmpty()) {
         // Same thread, same list: onEntitiesDestroy takes entities straight out of it.
         ClientboundRemoveEntitiesPacket rest = new ClientboundRemoveEntitiesPacket(remaining);
         mc.execute(() -> {
            if (mc.getConnection() != null) mc.getConnection().handleRemoveEntities(rest);
         });
      }
   }

   /**
    * Gives up on a rocket whose destroy packet is never coming.
    *
    * <p>This test used to live inside the debug handler, behind the debug toggle and behind a five
    * second gate on the last event - and with max-track-time defaulting to five seconds too, it
    * could not fire. A rocket that leaves render distance is never destroyed for us, and without
    * this the boost stays held open with the pongs queued behind it.
    */
   @EventHandler
   private void onTickWatchdog(TickEvent.Post event) {
      if (mc.player == null) return;

      if (boosting && boostStartMs == -1 && trackStartMs != -1
         && System.currentTimeMillis() - trackStartMs >= maxTrackTime.get()) {
         flushAndStop();
      }
   }

   @EventHandler
   private void onSendPacket(PacketEvent.Send event) {
      if (mc.player == null || !mc.player.isFallFlying()) return;
      if (!boosting || boostStartMs == -1) return;
      if (!(event.packet instanceof ServerboundPongPacket packet)) return;

      long elapsed = System.currentTimeMillis() - boostStartMs;
      if (elapsed < boostDuration.get()) {
         event.cancel();
         pongQueue.add(event.packet);
      } else {
         flushAndStop();
      }
   }

   @EventHandler
   private void onTickDebug(meteordevelopment.meteorclient.events.world.TickEvent.Post event) {
      if (!debug.get() || mc.player == null) return;

      if (System.currentTimeMillis() - lastEventTime > 5000) {
         return;
      }

      String msg;
      if (!boosting) {
         if (lastGainedMs >= 0) {
            String cooldInfo;
            if (cooldownAfterFlush.get() > 0) {
               if (lastFlushMs == -1) {
                  cooldInfo = "coold 0s / " + (cooldownAfterFlush.get() / 1000) + "s";
               } else {
                  long elapsed = Math.min(System.currentTimeMillis() - lastFlushMs, cooldownAfterFlush.get());
                  cooldInfo = "coold " + (elapsed / 1000) + "s / " + (cooldownAfterFlush.get() / 1000) + "s"
                     + (elapsed >= cooldownAfterFlush.get() ? " §aREADY" : "");
               }
            } else {
               cooldInfo = "coold off";
            }
            msg = "§a§l[FD] §r§a+ " + lastGainedMs + "ms §7last gain"
               + "\n§7ready for next rocket | " + cooldInfo;
         } else {
            msg = "§7§l[FD] §r§7idle — fire a rocket to start"
               + "\n§7cooldown: " + (cooldownAfterFlush.get() > 0 ? (cooldownAfterFlush.get() / 1000) + "s" : "off");
         }
      } else if (boostStartMs == -1) {
         msg = "§e§l[FD] §r§etracking #" + trackedRocketId
               + "\n§7destroy packet pas encore arrive | pongs: " + pongQueue.size();
      } else {
         long elapsed = System.currentTimeMillis() - boostStartMs;
         long remaining = boostDuration.get() - elapsed;
         String col = remaining > 200 ? "§a" : "§c";
         String colBold = remaining > 200 ? "§a§l" : "§c§l";
         long percent = (elapsed * 100) / Math.max(1, boostDuration.get());
         String setbackTag = setbackCount > 0 ? " §4§lFLAGGED x" + setbackCount + "§r" : "";
         msg = colBold + "[FD] §r" + col + elapsed + "ms" + "§7/" + boostDuration.get() + "ms (" + percent + "%)"
            + "\n§7+" + remaining + "ms left | pongs: " + pongQueue.size() + setbackTag;
      }

      mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(msg), true);
   }
}
