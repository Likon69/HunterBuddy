package com.hunterbuddy.modules.mixin;

import com.hunterbuddy.modules.mixin.accessors.InputMovementAccessor;
import com.hunterbuddy.util.QuietClicks;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class QuietClicksMixin {
   @Inject(
      method = "aiStep",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/ClientInput;tick()V", shift = At.Shift.AFTER)
   )
   private void hunterBuddy$settle(CallbackInfo ci) {
      if (!QuietClicks.takeSettle()) return;

      LocalPlayer self = (LocalPlayer) (Object) this;
      self.input.keyPresses = Input.EMPTY;
      ((InputMovementAccessor) self.input).hunterBuddy$setMovementVector(Vec2.ZERO);
      self.setSprinting(false);
   }
}
