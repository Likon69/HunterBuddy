package com.hunterbuddy.util;

import com.hunterbuddy.modules.mixin.accessors.LivingSwingAccessor;
import com.hunterbuddy.modules.mixin.accessors.SwingStateAccessor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.equipment.Equippable;

public final class GliderSwap {
   private GliderSwap() {
   }

   public static void swapSilently(InteractionHand hand) {
      net.minecraft.client.Minecraft mc = meteordevelopment.meteorclient.MeteorClient.mc;
      if (mc.player == null || mc.gameMode == null) {
         return;
      }

      mc.gameMode.useItem(mc.player, hand);
      SwingStateAccessor state = (SwingStateAccessor) ((LivingSwingAccessor) mc.player).hunterbuddy$getSwingState();
      state.hunterbuddy$setCurrentSwing(null);
      state.hunterbuddy$setTicks(0);
      state.hunterbuddy$setAnimation(0.0F);
      state.hunterbuddy$setOldAnimation(0.0F);
   }

   public static boolean isSwapSound(Identifier id) {
      if (id == null || !"minecraft".equals(id.getNamespace())) {
         return false;
      }

      String path = id.getPath();
      return path.startsWith("item.armor.equip_") || path.equals("item.elytra.flying");
   }

   public static boolean isGlider(ItemStack stack) {
      return !stack.isEmpty() && LivingEntity.canGlideUsing(stack, EquipmentSlot.CHEST);
   }

   public static boolean isChestPiece(ItemStack stack) {
      if (stack.isEmpty()) {
         return false;
      }

      Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
      return equippable != null && equippable.slot() == EquipmentSlot.CHEST && !isGlider(stack);
   }

   public static InteractionHand gliderHand(LocalPlayer player) {
      if (isGlider(player.getItemInHand(InteractionHand.MAIN_HAND))) {
         return InteractionHand.MAIN_HAND;
      }

      return isGlider(player.getItemInHand(InteractionHand.OFF_HAND)) ? InteractionHand.OFF_HAND : null;
   }

   public static InteractionHand chestPieceHand(LocalPlayer player) {
      if (isChestPiece(player.getItemInHand(InteractionHand.MAIN_HAND))) {
         return InteractionHand.MAIN_HAND;
      }

      return isChestPiece(player.getItemInHand(InteractionHand.OFF_HAND)) ? InteractionHand.OFF_HAND : null;
   }

   public static int gliderSlot(LocalPlayer player) {
      for (int i = 0; i < 36; i++) {
         ItemStack stack = player.getInventory().getItem(i);
         if (isGlider(stack) && !stack.nextDamageWillBreak()) {
            return i;
         }
      }

      return -1;
   }

   public static boolean hasGlider(LocalPlayer player) {
      return isGlider(player.getItemBySlot(EquipmentSlot.CHEST)) || gliderHand(player) != null || gliderSlot(player) != -1;
   }

   public static boolean wearGlider(LocalPlayer player) {
      if (isGlider(player.getItemBySlot(EquipmentSlot.CHEST))) {
         return true;
      }

      InteractionHand hand = gliderHand(player);
      if (hand != null && !player.getItemInHand(hand).nextDamageWillBreak()) {
         swapSilently(hand);
         return true;
      }

      int slot = gliderSlot(player);
      if (slot == -1) {
         return false;
      }

      if (slot < 9) {
         ((com.hunterbuddy.modules.mixin.accessors.PlayerInventoryAccessor)player.getInventory()).setSelectedSlot(slot);
         swapSilently(InteractionHand.MAIN_HAND);
         return true;
      }

      if (!QuietClicks.readyOrSettle()) {
         return false;
      }

      com.hunterbuddy.HunterBuddyAddon.LOG.info("[GliderSwap] inventory-wear slot=" + slot);
      meteordevelopment.meteorclient.utils.player.InvUtils.move().from(slot).toArmor(2);
      return true;
   }

   public static boolean rocketAttached(LocalPlayer player) {
      net.minecraft.client.Minecraft mc = meteordevelopment.meteorclient.MeteorClient.mc;
      if (mc.level == null) {
         return false;
      }

      for (net.minecraft.world.entity.Entity entity : mc.level.entitiesForRendering()) {
         if (entity instanceof net.minecraft.world.entity.projectile.FireworkRocketEntity firework
            && firework.isAlive()
            && ((com.hunterbuddy.modules.mixin.accessors.FireworkRocketEntityAccessor)firework).getShooter() == player) {
            return true;
         }
      }

      return false;
   }

   public static String pairProblem(LocalPlayer player) {
      ItemStack worn = player.getItemBySlot(EquipmentSlot.CHEST);
      InteractionHand hand = gliderHand(player);
      if (!isChestPiece(worn) || hand == null) {
         return "chest swap needs a glider and a chest piece, one worn and the other in a hand";
      }

      if (EnchantmentHelper.has(worn, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE) && !player.isCreative()) {
         return "chest piece has Curse of Binding";
      }

      return player.getItemInHand(hand).nextDamageWillBreak() ? "elytra is spent" : null;
   }
}
