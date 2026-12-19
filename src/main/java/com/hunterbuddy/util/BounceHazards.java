package com.hunterbuddy.util;

import java.util.Set;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

public final class BounceHazards {
   private BounceHazards() {
   }

   public static Entity nearest(
      ClientLevel world, LocalPlayer player, Vec3 heading, Set<EntityType<?>> types, double range, double width, double height
   ) {
      Vec3 origin = player.position();
      Entity nearest = null;
      double nearestAhead = range;
      for (Entity entity : world.entitiesForRendering()) {
         if (!types.contains(entity.getType())) continue;
         Vec3 offset = entity.position().subtract(origin);
         double ahead = offset.x * heading.x + offset.z * heading.z;
         double lateral = Math.abs(offset.x * heading.z - offset.z * heading.x);
         if (ahead <= 0.0 || ahead > nearestAhead) continue;
         if (lateral > width || Math.abs(offset.y) > height) continue;
         nearest = entity;
         nearestAhead = ahead;
      }
      return nearest;
   }
}
