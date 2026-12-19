package com.hunterbuddy.util;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.packets.PacketEvent.Receive;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.SynchedEntityData;

public final class GlideClearHold {
   private static final Queue<ClientboundPingPacket> PINGS = new ConcurrentLinkedQueue<>();
   private static final Queue<ClientboundSetEntityDataPacket> CLEARS = new ConcurrentLinkedQueue<>();
   private static volatile Object owner = null;
   private static volatile long heldSince = 0L;

   private GlideClearHold() {
   }

   public static boolean claim(Object candidate) {
      if (owner == candidate) {
         return true;
      }

      if (owner == null || CLEARS.isEmpty()) {
         owner = candidate;
         heldSince = 0L;
         return true;
      }

      return false;
   }

   public static boolean owns(Object candidate) {
      return owner == candidate;
   }

   public static void release(Object candidate) {
      if (owner != candidate) {
         return;
      }

      flush();
      owner = null;
   }

   public static boolean holding() {
      return !CLEARS.isEmpty();
   }

   public static long heldSince() {
      return heldSince;
   }

   public static boolean intake(Object candidate, Receive event) {
      if (owner != candidate || MeteorClient.mc.player == null) {
         return false;
      }

      if (event.packet instanceof ClientboundPingPacket ping) {
         PINGS.add(ping);
         event.cancel();
         return true;
      }

      if (event.packet instanceof ClientboundSetEntityDataPacket tracker
         && tracker.id() == MeteorClient.mc.player.getId()
         && MeteorClient.mc.player.isFallFlying()) {
         for (SynchedEntityData.DataValue<?> entry : tracker.packedItems()) {
            if (entry.id() == 0 && entry.value() instanceof Byte flags && (flags & 0x80) == 0) {
               if (CLEARS.isEmpty()) {
                  heldSince = MeteorClient.mc.player.tickCount;
               }

               CLEARS.add(tracker);
               event.cancel();
               return true;
            }
         }
      }

      return false;
   }

   public static void answerPings() {
      ClientPacketListener handler = MeteorClient.mc.getConnection();
      if (handler == null) {
         PINGS.clear();
         return;
      }

      ClientboundPingPacket ping;
      while ((ping = PINGS.poll()) != null) {
         applyPacket(handler, ping);
      }
   }

   public static void flushAheadOfTeleport() {
      flush();
   }

   public static void flush() {
      ClientPacketListener handler = MeteorClient.mc.getConnection();
      if (handler == null) {
         CLEARS.clear();
         PINGS.clear();
         return;
      }

      ClientboundSetEntityDataPacket clear;
      while ((clear = CLEARS.poll()) != null) {
         applyPacket(handler, clear);
      }

      ClientboundPingPacket ping;
      while ((ping = PINGS.poll()) != null) {
         applyPacket(handler, ping);
      }
   }

   private static <T extends PacketListener> void applyPacket(T listener, Packet<T> packet) {
      if (MeteorClient.mc.isSameThread()) {
         packet.handle(listener);
      } else {
         MeteorClient.mc.packetProcessor().scheduleIfPossible(listener, packet);
      }
   }
}
