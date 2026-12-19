package com.hunterbuddy.util;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Fireworks;

public final class Rockets {
   private Rockets() {
   }

   public static boolean isPlain(ItemStack stack) {
      if (stack == null || !stack.is(Items.FIREWORK_ROCKET)) {
         return false;
      }

      Fireworks component = stack.get(DataComponents.FIREWORKS);
      return component == null || component.explosions().isEmpty();
   }
}
