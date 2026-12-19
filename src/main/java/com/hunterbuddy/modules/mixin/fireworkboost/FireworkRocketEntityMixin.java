package com.hunterbuddy.modules.mixin.fireworkboost;

import com.hunterbuddy.modules.FireworkDelay;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FireworkRocketEntity.class)
public abstract class FireworkRocketEntityMixin {
   @Shadow
   private @Nullable LivingEntity attachedToEntity;

   @Unique
   private @Nullable FireworkDelay rb;

   @Inject(method = "tick", at = @At("HEAD"))
   private void trackRocketForBoost(CallbackInfo ci) {
      if (this.attachedToEntity == null) return;
      if (MeteorClient.mc.player == null) return;
      if (!this.attachedToEntity.getUUID().equals(MeteorClient.mc.player.getUUID())) return;
      if (!MeteorClient.mc.player.isFallFlying()) return;

      // One of our rockets is boosting us right now; FireworkDelay reads this to know whether a
      // boost is actually under way rather than merely requested.
      com.hunterbuddy.modules.elytraboost.FireworkBoostTracker.mark();

      FireworkRocketEntity self = (FireworkRocketEntity)(Object) this;
      if (this.rb == null) this.rb = Modules.get().get(FireworkDelay.class);
      if (this.rb != null && this.rb.isActive()) {
         this.rb.setTrackedRocket(self.getId());
      }
   }

   @Inject(method = "explode", at = @At("HEAD"), cancellable = true)
   private void cancelExplode(CallbackInfo ci) {
      if (this.rb == null) this.rb = Modules.get().get(FireworkDelay.class);
      if (this.rb != null && this.rb.isActive() && this.rb.isBoosting()
         && this.rb.trackedRocketId == ((FireworkRocketEntity)(Object) this).getId()) {
         ci.cancel();
      }
   }
}
