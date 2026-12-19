package com.hunterbuddy.modules.mixin.accessors;

import net.minecraft.client.player.ClientInput;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientInput.class)
public interface InputMovementAccessor {
   @Accessor("moveVector")
   void hunterBuddy$setMovementVector(Vec2 vector);

   @Accessor("moveVector")
   Vec2 hunterBuddy$getMovementVector();
}
